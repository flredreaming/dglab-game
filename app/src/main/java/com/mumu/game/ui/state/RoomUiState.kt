package com.mumu.game.ui.state

import com.mumu.game.domain.model.MatchSession
import com.mumu.game.domain.model.Player
import com.mumu.game.domain.model.RoomStatus

data class RoomUiState(
    val roomId: String = "",
    val gameId: String = "",
    val gameName: String = "",
    val status: RoomStatus = RoomStatus.WAITING,
    val players: List<Player> = emptyList(),
    val currentPlayer: CurrentPlayerUiState = CurrentPlayerUiState(),
    val config: RoomConfigUiState = RoomConfigUiState(),
    val currentMatchId: String? = null,
    val currentMatch: MatchSession? = null,
    val lastMatchSummary: MatchSession? = null,
    val autoContinueSecondsRemaining: Int? = null,
    val canStart: Boolean = false,
    val isCurrentUserHost: Boolean = false,
    val message: String? = null,
)
