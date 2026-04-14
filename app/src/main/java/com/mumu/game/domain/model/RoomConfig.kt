package com.mumu.game.domain.model

data class RoomConfig(
    val autoContinueEnabled: Boolean = true,
    val totalRounds: Int = 3,
    val playerRollEnabled: Boolean = false,
)
