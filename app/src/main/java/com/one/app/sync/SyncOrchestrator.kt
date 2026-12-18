package com.one.app.sync

import com.one.app.domain.Character
import com.one.app.domain.CharacterRepository
import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.sync.RemoteSyncDataSource
import com.one.app.domain.sync.RemoteSyncException
import com.one.app.domain.sync.SyncErrorKind
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncOutcome {
    data object NotAuthenticated : SyncOutcome
    data object AuthExpired : SyncOutcome
    data class Success(val pushedCount: Int, val pulledCount: Int) : SyncOutcome
    data class RetryNeeded(val pushedCount: Int, val failedCount: Int) : SyncOutcome
    data class PartialPermanentFailure(val pushedCount: Int, val permanentFailureCount: Int) : SyncOutcome
}

data class SyncUiSummary(
    val isSyncing: Boolean = false,
    val lastSyncedAtMillis: Long? = null,
    val authExpired: Boolean = false,
    val lastErrorMessage: String? = null,
)

/**
 * Orquestra sincronização offline-first entre Room e Supabase (Push idempotente + Pull).
 * - Personagem remoto prevalece em caso de conflito ao vincular conta.
 * - Somente atividades COMPLETED são enviadas; sessões abertas nunca são sobrescritas.
 */
class SyncOrchestrator(
    private val authRepository: AuthRepository,
    private val characterRepository: CharacterRepository,
    private val activityRepository: ActivityRepository,
    private val remoteSyncDataSource: RemoteSyncDataSource,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val syncMutex = Mutex()
    private val _syncState = MutableStateFlow(SyncUiSummary())
    val syncState: StateFlow<SyncUiSummary> = _syncState.asStateFlow()

    suspend fun syncAll(forceRetryFailed: Boolean = false): SyncOutcome = syncMutex.withLock {
        val authSession = authRepository.currentSession.value
            ?: return@withLock SyncOutcome.NotAuthenticated

        val initialToken = authRepository.getValidAccessToken(forceRefresh = false)
            ?: return@withLock handleAuthExpired()

        _syncState.value = _syncState.value.copy(
            isSyncing = true,
            authExpired = false,
            lastErrorMessage = null,
        )

        val userId = authSession.userId
        var pushedCount = 0
        var pulledCount = 0
        var transientFailureCount = 0
        var permanentFailureCount = 0

        try {
            // 1. Sincronização de personagem (remoto prevalece em conflito)
            val characterSyncResult = syncCharacter(userId = userId, initialToken = initialToken)
            if (characterSyncResult == CharacterStepResult.AUTH_EXPIRED) {
                return@withLock handleAuthExpired()
            }
            if (characterSyncResult == CharacterStepResult.TRANSIENT_FAILURE) {
                return@withLock finishWithRetry(pushedCount = 0, failedCount = 1)
            }

            // 2. Vincular sessões locais sem userId à conta autenticada
            activityRepository.bindUnassignedSessionsToUser(userId = userId, nowMillis = clockMillis())

            // 3. Push de atividades concluídas pendentes
            val pendingSessions = activityRepository.getPendingCompletedSessions()
            for (session in pendingSessions) {
                if (session.status != ActivityStatus.COMPLETED) continue
                if (!forceRetryFailed && session.syncStatus == SyncStatus.FAILED && session.retryCount >= MAX_AUTO_RETRIES) {
                    continue
                }

                val attemptTime = clockMillis()
                activityRepository.updateSession(
                    session.copy(
                        userId = userId,
                        syncStatus = SyncStatus.SYNCING,
                        lastSyncAttemptMillis = attemptTime,
                        lastSyncError = null,
                    ),
                )

                val points = activityRepository.getTrackPoints(session.id)
                val pushOutcome = runWithAuthRefresh(initialToken) { token ->
                    remoteSyncDataSource.pushActivityWithPoints(
                        accessToken = token,
                        session = session.copy(userId = userId),
                        points = points,
                    )
                }

                when (pushOutcome) {
                    is RemoteCallResult.Ok -> {
                        pushedCount++
                        activityRepository.updateSession(
                            session.copy(
                                userId = userId,
                                syncStatus = SyncStatus.SYNCED,
                                lastSyncAttemptMillis = attemptTime,
                                lastSyncError = null,
                                updatedAtMillis = clockMillis(),
                            ),
                        )
                    }

                    RemoteCallResult.AuthExpired -> {
                        activityRepository.updateSession(
                            session.copy(
                                userId = userId,
                                syncStatus = SyncStatus.PENDING,
                                lastSyncAttemptMillis = attemptTime,
                            ),
                        )
                        return@withLock handleAuthExpired()
                    }

                    is RemoteCallResult.Error -> {
                        val nextRetries = session.retryCount + 1
                        when (pushOutcome.kind) {
                            SyncErrorKind.TRANSIENT -> {
                                transientFailureCount++
                                val status = if (nextRetries >= MAX_AUTO_RETRIES) {
                                    SyncStatus.FAILED
                                } else {
                                    SyncStatus.PENDING
                                }
                                activityRepository.updateSession(
                                    session.copy(
                                        userId = userId,
                                        syncStatus = status,
                                        retryCount = nextRetries,
                                        lastSyncAttemptMillis = attemptTime,
                                        lastSyncError = "Sem conexão ou serviço temporariamente indisponível",
                                    ),
                                )
                            }

                            SyncErrorKind.PERMANENT -> {
                                permanentFailureCount++
                                activityRepository.updateSession(
                                    session.copy(
                                        userId = userId,
                                        syncStatus = SyncStatus.FAILED,
                                        retryCount = MAX_AUTO_RETRIES,
                                        lastSyncAttemptMillis = attemptTime,
                                        lastSyncError = "Dados rejeitados pelo servidor",
                                    ),
                                )
                            }

                            SyncErrorKind.UNAUTHORIZED -> return@withLock handleAuthExpired()
                        }
                    }
                }
            }

            // 4. Pull de atividades remotas (idempotente por clientId, sem sobrescrever abertas)
            val pullOutcome = runWithAuthRefresh(initialToken) { token ->
                remoteSyncDataSource.fetchActivitiesWithPoints(token)
            }
            when (pullOutcome) {
                is RemoteCallResult.Ok -> {
                    for (bundle in pullOutcome.value) {
                        val existing = activityRepository.getSessionByClientId(bundle.session.clientId)
                        if (existing != null && (existing.status.isOpen || existing.syncStatus == SyncStatus.PENDING)) {
                            continue
                        }
                        activityRepository.upsertSyncedSessionWithPoints(
                            session = bundle.session,
                            points = bundle.points,
                        )
                        pulledCount++
                    }
                }

                RemoteCallResult.AuthExpired -> return@withLock handleAuthExpired()
                is RemoteCallResult.Error -> {
                    if (pullOutcome.kind == SyncErrorKind.TRANSIENT) {
                        transientFailureCount++
                    } else {
                        permanentFailureCount++
                    }
                }
            }

            return@withLock when {
                transientFailureCount > 0 -> finishWithRetry(pushedCount, transientFailureCount)
                permanentFailureCount > 0 -> {
                    _syncState.value = SyncUiSummary(
                        isSyncing = false,
                        lastSyncedAtMillis = _syncState.value.lastSyncedAtMillis,
                        authExpired = false,
                        lastErrorMessage = "Alguns registros falharam na sincronização.",
                    )
                    SyncOutcome.PartialPermanentFailure(pushedCount, permanentFailureCount)
                }

                else -> {
                    _syncState.value = SyncUiSummary(
                        isSyncing = false,
                        lastSyncedAtMillis = clockMillis(),
                        authExpired = false,
                        lastErrorMessage = null,
                    )
                    SyncOutcome.Success(pushedCount = pushedCount, pulledCount = pulledCount)
                }
            }
        } catch (_: Exception) {
            return@withLock finishWithRetry(pushedCount, transientFailureCount + 1)
        }
    }

    private suspend fun syncCharacter(userId: String, initialToken: String): CharacterStepResult {
        val fetchResult = runWithAuthRefresh(initialToken) { token ->
            remoteSyncDataSource.fetchCharacter(token)
        }

        val remoteCharacter = when (fetchResult) {
            is RemoteCallResult.Ok -> fetchResult.value
            RemoteCallResult.AuthExpired -> return CharacterStepResult.AUTH_EXPIRED
            is RemoteCallResult.Error -> {
                return if (fetchResult.kind == SyncErrorKind.TRANSIENT) {
                    CharacterStepResult.TRANSIENT_FAILURE
                } else {
                    CharacterStepResult.PERMANENT_FAILURE
                }
            }
        }

        if (remoteCharacter != null) {
            val race = runCatching { Race.fromStorageKey(remoteCharacter.raceKey) }.getOrNull()
                ?: return CharacterStepResult.PERMANENT_FAILURE
            characterRepository.upsertCharacterRecord(
                LocalCharacterRecord(
                    character = Character(name = remoteCharacter.name, race = race),
                    clientId = remoteCharacter.clientId,
                    userId = remoteCharacter.userId,
                    syncStatus = SyncStatus.SYNCED,
                    updatedAtMillis = remoteCharacter.updatedAtMillis,
                ),
            )
            return CharacterStepResult.OK
        }

        val localRecord = characterRepository.getCharacterRecord() ?: return CharacterStepResult.OK
        val now = clockMillis()
        if (localRecord.userId.isNullOrBlank()) {
            characterRepository.bindCharacterToUser(userId = userId, nowMillis = now)
        }
        val bound = characterRepository.getCharacterRecord() ?: localRecord.copy(userId = userId)
        val pushResult = runWithAuthRefresh(initialToken) { token ->
            remoteSyncDataSource.upsertCharacter(token, bound.copy(userId = userId))
        }
        return when (pushResult) {
            is RemoteCallResult.Ok -> {
                characterRepository.updateCharacterSyncStatus(SyncStatus.SYNCED, clockMillis())
                CharacterStepResult.OK
            }

            RemoteCallResult.AuthExpired -> CharacterStepResult.AUTH_EXPIRED
            is RemoteCallResult.Error -> {
                if (pushResult.kind == SyncErrorKind.TRANSIENT) {
                    CharacterStepResult.TRANSIENT_FAILURE
                } else {
                    characterRepository.updateCharacterSyncStatus(SyncStatus.FAILED, clockMillis())
                    CharacterStepResult.PERMANENT_FAILURE
                }
            }
        }
    }

    private suspend fun <T> runWithAuthRefresh(
        initialToken: String,
        block: suspend (String) -> T,
    ): RemoteCallResult<T> {
        return try {
            RemoteCallResult.Ok(block(initialToken))
        } catch (e: RemoteSyncException) {
            if (e.kind == SyncErrorKind.UNAUTHORIZED) {
                val refreshedToken = authRepository.getValidAccessToken(forceRefresh = true)
                    ?: return RemoteCallResult.AuthExpired
                try {
                    RemoteCallResult.Ok(block(refreshedToken))
                } catch (retryError: RemoteSyncException) {
                    if (retryError.kind == SyncErrorKind.UNAUTHORIZED) {
                        RemoteCallResult.AuthExpired
                    } else {
                        RemoteCallResult.Error(retryError.kind)
                    }
                }
            } else {
                RemoteCallResult.Error(e.kind)
            }
        }
    }

    private fun handleAuthExpired(): SyncOutcome.AuthExpired {
        _syncState.value = _syncState.value.copy(
            isSyncing = false,
            authExpired = true,
            lastErrorMessage = "Sessão expirada. Faça login novamente para sincronizar.",
        )
        return SyncOutcome.AuthExpired
    }

    private fun finishWithRetry(pushedCount: Int, failedCount: Int): SyncOutcome.RetryNeeded {
        _syncState.value = _syncState.value.copy(
            isSyncing = false,
            authExpired = false,
            lastErrorMessage = "Sincronização pendente — aguardando conexão.",
        )
        return SyncOutcome.RetryNeeded(pushedCount = pushedCount, failedCount = failedCount)
    }

    private enum class CharacterStepResult {
        OK,
        AUTH_EXPIRED,
        TRANSIENT_FAILURE,
        PERMANENT_FAILURE,
    }

    private sealed interface RemoteCallResult<out T> {
        data class Ok<T>(val value: T) : RemoteCallResult<T>
        data object AuthExpired : RemoteCallResult<Nothing>
        data class Error(val kind: SyncErrorKind) : RemoteCallResult<Nothing>
    }

    companion object {
        const val MAX_AUTO_RETRIES = 5
    }
}
