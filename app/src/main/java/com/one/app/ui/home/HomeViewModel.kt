package com.one.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.sync.SyncStatus
import com.one.app.sync.SyncOrchestrator
import com.one.app.sync.SyncUiSummary
import com.one.app.tracking.ActivityWorkScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Expõe o estado do personagem salvo, atividades, sessão autenticada e status de sincronização.
 */
class HomeViewModel(
    characterRepository: CharacterRepository,
    activityRepository: ActivityRepository,
    private val authRepository: AuthRepository? = null,
    private val syncOrchestrator: SyncOrchestrator? = null,
    private val workScheduler: ActivityWorkScheduler? = null,
) : ViewModel() {

    private val authFlow = authRepository?.currentSession ?: MutableStateFlow(null)
    private val syncFlow = syncOrchestrator?.syncState ?: MutableStateFlow(SyncUiSummary())

    val uiState: StateFlow<HomeUiState> = combine(
        characterRepository.observeCharacterRecord(),
        activityRepository.observeActiveSession(),
        activityRepository.observeCompletedSessions(),
        authFlow,
        syncFlow,
    ) { characterRecord, activeSession, completedSessions, authSession, syncState ->
        if (characterRecord == null) {
            HomeUiState.Empty
        } else {
            val pendingActivities = completedSessions.count { it.syncStatus != SyncStatus.SYNCED }
            val pendingChar = if (characterRecord.syncStatus != SyncStatus.SYNCED) 1 else 0
            HomeUiState.Loaded(
                character = characterRecord.character,
                activeSession = activeSession,
                completedSessions = completedSessions,
                signedInEmail = authSession?.email,
                isSyncing = syncState.isSyncing,
                pendingSyncCount = pendingActivities + pendingChar,
                syncErrorMessage = syncState.lastErrorMessage,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading,
    )

    fun onSyncNowClick() {
        workScheduler?.scheduleSync(forceRetryFailed = true)
        viewModelScope.launch {
            syncOrchestrator?.syncAll(forceRetryFailed = true)
        }
    }

    fun onSignOutConfirmed(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository?.signOut()
            onSignedOut()
        }
    }

    companion object {
        fun factory(
            characterRepository: CharacterRepository,
            activityRepository: ActivityRepository,
            authRepository: AuthRepository? = null,
            syncOrchestrator: SyncOrchestrator? = null,
            workScheduler: ActivityWorkScheduler? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(
                        characterRepository = characterRepository,
                        activityRepository = activityRepository,
                        authRepository = authRepository,
                        syncOrchestrator = syncOrchestrator,
                        workScheduler = workScheduler,
                    ) as T
            }
    }
}
