package com.one.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.auth.DeleteAccountResult
import com.one.app.domain.avatar.AvatarLoadout
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.ProgressionRepository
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
 * Expõe o estado do personagem salvo, nível/XP, atividades, sessão autenticada e sincronização.
 */
class HomeViewModel(
    characterRepository: CharacterRepository,
    activityRepository: ActivityRepository,
    private val authRepository: AuthRepository? = null,
    private val syncOrchestrator: SyncOrchestrator? = null,
    private val workScheduler: ActivityWorkScheduler? = null,
    progressionRepository: ProgressionRepository? = null,
    avatarRepository: AvatarRepository? = null,
) : ViewModel() {

    private val authFlow = authRepository?.currentSession ?: MutableStateFlow(null)
    private val syncFlow = syncOrchestrator?.syncState ?: MutableStateFlow(SyncUiSummary())
    private val accountActionFlow = MutableStateFlow(AccountActionState())
    private val avatarLoadoutFlow = avatarRepository?.observeLoadout() ?: MutableStateFlow(AvatarLoadout.DEFAULT)
    private val progressionSummaryFlow = if (progressionRepository != null) {
        combine(
            progressionRepository.observeProgression(),
            progressionRepository.observeQuests(),
            progressionRepository.observeAchievements(),
        ) { progression, quests, achievements ->
            ProgressionCounts(
                progression = progression,
                completedQuests = quests.count { it.isCompleted },
                totalQuests = quests.size,
                unlockedAchievements = achievements.count { it.isUnlocked },
                totalAchievements = achievements.size,
            )
        }
    } else {
        MutableStateFlow(ProgressionCounts())
    }

    private val baseFlow = combine(
        characterRepository.observeCharacterRecord(),
        activityRepository.observeActiveSession(),
        activityRepository.observeCompletedSessions(),
        authFlow,
        syncFlow,
    ) { characterRecord, activeSession, completedSessions, authSession, syncState ->
        BaseHomeData(
            characterRecord = characterRecord,
            activeSession = activeSession,
            completedSessions = completedSessions,
            signedInEmail = authSession?.email,
            syncState = syncState,
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        baseFlow,
        progressionSummaryFlow,
        accountActionFlow,
        avatarLoadoutFlow,
    ) { base, prog, accountAction, avatarLoadout ->
        val characterRecord = base.characterRecord
        if (characterRecord == null) {
            HomeUiState.Empty
        } else {
            val pendingActivities = base.completedSessions.count { it.syncStatus != SyncStatus.SYNCED }
            val pendingChar = if (characterRecord.syncStatus != SyncStatus.SYNCED) 1 else 0
            HomeUiState.Loaded(
                character = characterRecord.character,
                activeSession = base.activeSession,
                completedSessions = base.completedSessions,
                signedInEmail = base.signedInEmail,
                isSyncing = base.syncState.isSyncing,
                isDeletingAccount = accountAction.isDeletingAccount,
                pendingSyncCount = pendingActivities + pendingChar,
                syncErrorMessage = base.syncState.lastErrorMessage,
                accountActionError = accountAction.errorMessage,
                progression = prog.progression,
                avatarLoadout = avatarLoadout,
                completedQuestsCount = prog.completedQuests,
                totalQuestsCount = prog.totalQuests,
                unlockedAchievementsCount = prog.unlockedAchievements,
                totalAchievementsCount = prog.totalAchievements,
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
            accountActionFlow.value = AccountActionState()
            authRepository?.signOut()
            onSignedOut()
        }
    }

    fun onDeleteAccountConfirmed(onAccountDeleted: () -> Unit) {
        val repo = authRepository ?: return
        if (accountActionFlow.value.isDeletingAccount) return
        viewModelScope.launch {
            accountActionFlow.value = AccountActionState(isDeletingAccount = true)
            when (val result = repo.deleteAccount()) {
                DeleteAccountResult.Deleted -> {
                    accountActionFlow.value = AccountActionState()
                    onAccountDeleted()
                }

                DeleteAccountResult.NetworkError -> {
                    accountActionFlow.value = AccountActionState(
                        errorMessage = "Sem conexão no momento. Tente excluir a conta quando estiver online.",
                    )
                }

                DeleteAccountResult.Unauthorized -> {
                    accountActionFlow.value = AccountActionState(
                        errorMessage = "Sessão expirada. Faça login novamente antes de excluir a conta.",
                    )
                }

                DeleteAccountResult.NotConfigured -> {
                    accountActionFlow.value = AccountActionState(
                        errorMessage = "Endereço do servidor não configurado neste build.",
                    )
                }

                is DeleteAccountResult.Error -> {
                    accountActionFlow.value = AccountActionState(errorMessage = result.message)
                }
            }
        }
    }

    private data class AccountActionState(
        val isDeletingAccount: Boolean = false,
        val errorMessage: String? = null,
    )

    private data class BaseHomeData(
        val characterRecord: com.one.app.domain.LocalCharacterRecord?,
        val activeSession: com.one.app.domain.activity.ActivitySession?,
        val completedSessions: List<com.one.app.domain.activity.ActivitySession>,
        val signedInEmail: String?,
        val syncState: SyncUiSummary,
    )

    private data class ProgressionCounts(
        val progression: CharacterProgression = CharacterProgression(),
        val completedQuests: Int = 0,
        val totalQuests: Int = 0,
        val unlockedAchievements: Int = 0,
        val totalAchievements: Int = 0,
    )

    companion object {
        fun factory(
            characterRepository: CharacterRepository,
            activityRepository: ActivityRepository,
            authRepository: AuthRepository? = null,
            syncOrchestrator: SyncOrchestrator? = null,
            workScheduler: ActivityWorkScheduler? = null,
            progressionRepository: ProgressionRepository? = null,
            avatarRepository: AvatarRepository? = null,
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
                        progressionRepository = progressionRepository,
                        avatarRepository = avatarRepository,
                    ) as T
            }
    }
}
