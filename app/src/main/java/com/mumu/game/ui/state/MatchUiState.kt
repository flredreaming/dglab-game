package com.mumu.game.ui.state

import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.model.RoundResult

data class MatchUiState(
    val roomId: String = "",
    val matchId: String? = null,
    val status: RoomStatus = RoomStatus.WAITING,
    val currentRound: Int = 0,
    val totalRounds: Int = 0,
    val rounds: List<RoundResult> = emptyList(),
    val finalResult: GameOutcome? = null,
    val autoContinueEnabled: Boolean = true,
)
