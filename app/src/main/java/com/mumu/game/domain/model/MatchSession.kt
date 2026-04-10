package com.mumu.game.domain.model

data class MatchSession(
    val roomId: String,
    val gameId: String,
    val rounds: List<RoundResult> = emptyList(),
    val currentRound: Int = 1,
    val result: GameOutcome? = null,
    val winnerPlayerId: String? = null,
)
