package com.mumu.game.data.local

import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.repository.QrActionController

class LocalQrActionController : QrActionController {
    var lastDispatch: Pair<String, GameOutcome>? = null
        private set

    override fun dispatchMatchResult(roomId: String, result: GameOutcome) {
        lastDispatch = roomId to result
    }
}
