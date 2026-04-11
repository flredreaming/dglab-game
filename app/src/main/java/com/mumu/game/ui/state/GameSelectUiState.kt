package com.mumu.game.ui.state

import com.mumu.game.domain.model.GameDefinition

data class GameSelectUiState(
    val games: List<GameDefinition> = emptyList(),
)
