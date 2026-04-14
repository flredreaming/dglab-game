package com.mumu.game.ui.state

import com.mumu.game.domain.model.RoomStatus

data class MatchUiState(
    val roomId: String = "",
    val matchId: String? = null,
    val status: RoomStatus = RoomStatus.WAITING,
    val progress: MatchProgressUiState = MatchProgressUiState(),
    val config: MatchConfigUiState = MatchConfigUiState(),
)
