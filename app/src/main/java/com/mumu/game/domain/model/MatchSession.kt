package com.mumu.game.domain.model

data class MatchSession(
    val matchId: String,
    val roomId: String,
    val currentRound: Int = 1,
    val totalRounds: Int = 3,
    val rounds: List<RoundResult> = emptyList(),
    val status: RoomStatus = RoomStatus.WAITING,
    val finalResult: GameOutcome? = null,
)
