package com.mumu.game.domain.model

data class RoundResult(
    val roundNumber: Int,
    val hostValue: Int,
    val guestValue: Int,
    val hostOutcome: GameOutcome,
)
