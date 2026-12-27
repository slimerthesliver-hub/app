package com.one.app.sync

import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.CharacterRepository
import com.one.app.domain.LocalCharacterRecord
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.domain.sync.RemoteSyncDataSource
import com.one.app.domain.sync.RemoteSyncException
import com.one.app.domain.sync.SyncErrorKind
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone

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
    private val progressionRepository: ProgressionRepository? = null,
    private val avatarRepository: AvatarRepository? = null,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val timezoneOffsetMinutesProvider: () -> Int = {
        TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
    },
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
                        val progressionOutcome = runWithAuthRefresh(initialToken) { token ->
                            remoteSyncDataSource.processActivityProgression(
                                accessToken = token,
                                clientId = session.clientId,
                                timezoneOffsetMinutes = timezoneOffsetMinutesProvider(),
                            )
                        }
                        val award = (progressionOutcome as? RemoteCallResult.Ok)?.value
                        if (award != null) {
                            progressionRepository?.saveProgression(
                                CharacterProgression(
                                    totalXp = award.totalXp,
                                    level = award.newLevel,
                                    updatedAtMillis = clockMillis(),
                                ),
                            )
                        }
                        activityRepository.updateSession(
                            session.copy(
                                userId = userId,
                                syncStatus = SyncStatus.SYNCED,
                                lastSyncAttemptMillis = attemptTime,
                                lastSyncError = null,
                                updatedAtMillis = clockMillis(),
                                xpAwarded = award?.activityXp ?: session.xpAwarded,
                                bonusXpAwarded = award?.bonusXp ?: session.bonusXpAwarded,
                                xpStatus = if (award != null) {
                                    ActivityXpStatus.fromServerReasonCode(award.reasonCode)
                                } else {
                                    session.xpStatus
                                },
                                leveledUp = award?.leveledUp ?: session.leveledUp,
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
                        val mergedSession = if (
                            existing != null &&
                            bundle.session.xpAwarded == null &&
                            bundle.session.xpStatus == ActivityXpStatus.PENDING_VALIDATION &&
                            existing.xpStatus != ActivityXpStatus.PENDING_VALIDATION
                        ) {
                            bundle.session.copy(
                                xpAwarded = existing.xpAwarded,
                                bonusXpAwarded = existing.bonusXpAwarded,
                                xpStatus = existing.xpStatus,
                                leveledUp = existing.leveledUp,
                            )
                        } else {
                            bundle.session
                        }
                        activityRepository.upsertSyncedSessionWithPoints(
                            session = mergedSession,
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

            // 5. Pull de progressão (nível, XP total, missões semanais e conquistas)
            if (progressionRepository != null) {
                val progressionPull = runWithAuthRefresh(initialToken) { token ->
                    remoteSyncDataSource.fetchProgressionSnapshot(token)
                }
                if (progressionPull is RemoteCallResult.Ok) {
                    progressionPull.value?.let { snapshot ->
                        progressionRepository.saveProgressionSnapshot(snapshot)
                    }
                }
            }

            // 6. Sincronização do loadout do avatar (push pendente ou pull remoto)
            avatarRepository?.let { repo ->
                runCatching { repo.refreshFromRemote() }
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
            val gender = CharacterGender.fromStorageKey(remoteCharacter.genderKey)
            characterRepository.upsertCharacterRecord(
                LocalCharacterRecord(
                    character = Character(name = remoteCharacter.name, race = race, gender = gender),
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
