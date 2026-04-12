package com.mumu.game.domain.model

data class RoundResult(
    val roundIndex: Int,
    val playerOneValue: Int,
    val playerTwoValue: Int,
    val playerOneResult: GameOutcome,
    val playerTwoResult: GameOutcome,
)
