package com.one.app.ui.kingdom

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.one.app.domain.kingdom.KingdomDetail
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.domain.kingdom.KingdomResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class KingdomDetailUiState(
    val isLoading: Boolean = true,
    val detail: KingdomDetail? = null,
    val errorMessage: String? = null,
    val isDeleting: Boolean = false,
)

class KingdomDetailViewModel(
    private val kingdomId: String,
    private val kingdomRepository: KingdomRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(KingdomDetailUiState())
    val uiState: StateFlow<KingdomDetailUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = kingdomRepository.fetchDetail(kingdomId)) {
                is KingdomResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, detail = result.data, errorMessage = null) }
                }

                KingdomResult.NotAuthenticated -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = "Sessão expirada. Entre novamente.") }
                }

                KingdomResult.NetworkError -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = "Sem conexão com o servidor.") }
                }

                is KingdomResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun deleteKingdom(onDeleted: () -> Unit) {
        if (_uiState.value.isDeleting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeleting = true, errorMessage = null) }
            when (val result = kingdomRepository.deleteKingdom(kingdomId)) {
                is KingdomResult.Success -> {
                    _uiState.update { it.copy(isDeleting = false) }
                    onDeleted()
                }

                KingdomResult.NotAuthenticated -> {
                    _uiState.update { it.copy(isDeleting = false, errorMessage = "Sessão expirada.") }
                }

                KingdomResult.NetworkError -> {
                    _uiState.update { it.copy(isDeleting = false, errorMessage = "Sem conexão para excluir o reino.") }
                }

                is KingdomResult.Error -> {
                    _uiState.update { it.copy(isDeleting = false, errorMessage = result.message) }
                }
            }
        }
    }

    companion object {
        fun factory(
            kingdomId: String,
            kingdomRepository: KingdomRepository,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    KingdomDetailViewModel(
                        kingdomId = kingdomId,
                        kingdomRepository = kingdomRepository,
                    ) as T
            }
    }
}
