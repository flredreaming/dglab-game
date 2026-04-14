package com.mumu.game.ui.state

data class RoomConfigUiState(
    val autoContinueEnabled: Boolean = true,
    val totalRounds: Int = 3,
    val playerRollEnabled: Boolean = false,
    val canEdit: Boolean = false,
)
