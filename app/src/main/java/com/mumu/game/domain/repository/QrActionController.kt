package com.mumu.game.domain.repository

import com.mumu.game.domain.model.GameOutcome

interface QrActionController {
    fun dispatchMatchResult(roomId: String, result: GameOutcome)
}
