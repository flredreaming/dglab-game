package com.mumu.game.domain.model

import com.mumu.game.domain.repository.GameRepository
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
            roomId = "ROOM1",
            gameId = "random-high-card",
        )

        assertEquals("ROOM1", room.roomId)
        assertEquals(RoomStatus.WAITING, room.status)
        assertTrue(room.players.isEmpty())
        assertTrue(room.autoContinueEnabled)
        assertNull(room.currentMatchId)
        assertNull(room.lastMatchSummary)
    }

    @Test
    fun roundResult_usesNeutralPlayerShape() {
        val roundResult = RoundResult(
            roundIndex = 1,
            playerOneValue = 8,
            playerTwoValue = 3,
            playerOneResult = GameOutcome.WIN,
            playerTwoResult = GameOutcome.LOSE,
        )

        assertEquals(1, roundResult.roundIndex)
        assertEquals(GameOutcome.WIN, roundResult.playerOneResult)
        assertEquals(GameOutcome.LOSE, roundResult.playerTwoResult)
    }

    @Test
    fun matchSession_usesNeutralApprovedFields() {
        val session = MatchSession(
            matchId = "match-1",
            roomId = "ROOM1",
            currentRound = 1,
            totalRounds = 3,
            rounds = emptyList(),
            status = RoomStatus.PLAYING,
            finalResult = null,
        )

        assertEquals("match-1", session.matchId)
        assertEquals(3, session.totalRounds)
        assertEquals(RoomStatus.PLAYING, session.status)
        assertNull(session.finalResult)
    }

    @Test
    fun gameRepository_exposesApprovedRoomAndMatchContract() {
        val observeRoom = GameRepository::class.java.getMethod("observeRoom", String::class.java)
        val finishMatch = GameRepository::class.java.getMethod("finishMatch", String::class.java)

        assertEquals("Flow", observeRoom.returnType.simpleName)
        assertEquals(Room::class.java, finishMatch.returnType)
    }
}
