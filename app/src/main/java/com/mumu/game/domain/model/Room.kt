package com.mumu.game.domain.model

data class Room(
    val roomId: String,
    val gameId: String,
    val status: RoomStatus = RoomStatus.WAITING,
    val players: List<Player> = emptyList(),
    val autoContinueEnabled: Boolean = true,
    val currentMatchId: String? = null,
    val currentMatch: MatchSession? = null,
    val lastMatchSummary: MatchSession? = null,
)
