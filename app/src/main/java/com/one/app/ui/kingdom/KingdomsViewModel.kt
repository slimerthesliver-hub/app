package com.one.app.ui.kingdom

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.kingdom.KingdomOverview
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.domain.kingdom.KingdomResult
import com.one.app.domain.sync.SyncStatus
import com.one.app.sync.SyncOrchestrator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class KingdomsUiState(
    val isLoading: Boolean = true,
    val selectedFilter: ActivityType? = null,
    val overview: KingdomOverview? = null,
    val eligibleActivities: List<ActivitySession> = emptyList(),
    val isNotAuthenticated: Boolean = false,
    val errorMessage: String? = null,
    val isCreating: Boolean = false,
    val createErrorMessage: String? = null,
)

class KingdomsViewModel(
    private val kingdomRepository: KingdomRepository,
    private val activityRepository: ActivityRepository,
    private val syncOrchestrator: SyncOrchestrator? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(KingdomsUiState())
    val uiState: StateFlow<KingdomsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            activityRepository.observeCompletedSessions().collect { sessions ->
                val eligible = sessions.filter {
                    it.syncStatus == SyncStatus.SYNCED &&
                        it.totalDistanceMeters >= MIN_ELIGIBLE_DISTANCE_METERS &&
                        it.validPointCount >= MIN_ELIGIBLE_POINTS
                }
                _uiState.update { it.copy(eligibleActivities = eligible) }
            }
        }
        refresh()
    }

    fun onFilterSelected(filter: ActivityType?) {
        _uiState.update { it.copy(selectedFilter = filter) }
        refresh()
    }

    fun refresh() {
        val filter = _uiState.value.selectedFilter
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isNotAuthenticated = false) }
            when (val result = kingdomRepository.fetchOverview(filter)) {
                is KingdomResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            overview = result.data,
                            errorMessage = null,
                            isNotAuthenticated = false,
                        )
                    }
                    if (result.data.newlyAwardedTributeXp > 0) {
                        syncOrchestrator?.syncAll(forceRetryFailed = false)
                    }
                }

                KingdomResult.NotAuthenticated -> {
                    _uiState.update { it.copy(isLoading = false, isNotAuthenticated = true) }
                }

                KingdomResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Sem conexão com o servidor no momento. Tente novamente quando estiver online.",
                        )
                    }
                }

                is KingdomResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun clearCreateError() {
        _uiState.update { it.copy(createErrorMessage = null) }
    }

    fun createKingdom(
        sourceActivityClientId: String,
        name: String,
        description: String,
        onCreated: (String) -> Unit,
    ) {
        if (_uiState.value.isCreating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCreating = true, createErrorMessage = null) }
            when (val result = kingdomRepository.createKingdom(sourceActivityClientId, name, description)) {
                is KingdomResult.Success -> {
                    _uiState.update { it.copy(isCreating = false, createErrorMessage = null) }
                    refresh()
                    onCreated(result.data.kingdom.id)
                }

                KingdomResult.NotAuthenticated -> {
                    _uiState.update {
                        it.copy(
                            isCreating = false,
                            createErrorMessage = "Faça login na sua conta antes de criar um reino.",
                        )
                    }
                }

                KingdomResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isCreating = false,
                            createErrorMessage = "Sem conexão com o servidor. Tente novamente online.",
                        )
                    }
                }

                is KingdomResult.Error -> {
                    _uiState.update { it.copy(isCreating = false, createErrorMessage = result.message) }
                }
            }
        }
    }

    companion object {
        const val MIN_ELIGIBLE_DISTANCE_METERS = 300.0
        const val MIN_ELIGIBLE_POINTS = 5

        fun factory(
            kingdomRepository: KingdomRepository,
            activityRepository: ActivityRepository,
            syncOrchestrator: SyncOrchestrator? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    KingdomsViewModel(
                        kingdomRepository = kingdomRepository,
                        activityRepository = activityRepository,
                        syncOrchestrator = syncOrchestrator,
                    ) as T
            }
    }
}
