package com.mumu.game.domain.model

data class Room(
    val id: String,
    val gameId: String,
    val status: RoomStatus = RoomStatus.WAITING,
    val players: List<Player> = emptyList(),
    val autoContinueEnabled: Boolean = true,
    val currentMatch: MatchSession? = null,
    val lastRoundResult: RoundResult? = null,
    val lastMatchSummary: MatchSession? = null,
)
