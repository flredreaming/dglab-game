package com.mumu.game.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSanityTest {
    @Test
    fun gameOutcome_hasThreeValues() {
        assertEquals(3, GameOutcome.entries.size)
    }

    @Test
    fun player_defaultsToNotReadyAndNotConfirmed() {
        val player = Player(
            id = "player-1",
            name = "Mumu",
            isHost = true,
        )

        assertFalse(player.isReady)
        assertFalse(player.continueConfirmed)
    }

    @Test
    fun room_defaultsSupportFutureMatchFlow() {
        val room = Room(
            id = "ROOM1",
            gameId = "random-high-card",
        )

        assertEquals(RoomStatus.WAITING, room.status)
        assertTrue(room.players.isEmpty())
        assertTrue(room.autoContinueEnabled)
        assertNull(room.currentMatch)
        assertNull(room.lastRoundResult)
        assertNull(room.lastMatchSummary)
    }
}
