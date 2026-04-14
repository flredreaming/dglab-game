package com.mumu.game.domain.model

data class Player(
    val id: String,
    val name: String,
    val isHost: Boolean,
    val isReady: Boolean = false,
    val continueConfirmed: Boolean = false,
    val currentRoll: Int? = null,
)
