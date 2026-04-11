package com.mumu.game.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.ui.state.GameSelectUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class GameSelectViewModel(
    repository: GameRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GameSelectUiState())
    val uiState: StateFlow<GameSelectUiState> = _uiState.asStateFlow()

    init {
        _uiState.update { it.copy(games = repository.getGameList()) }
    }
}
