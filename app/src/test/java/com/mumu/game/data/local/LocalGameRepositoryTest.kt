package com.mumu.game.data.local

import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.RoomStatus
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalGameRepositoryTest {
    private val repository = LocalGameRepository()

    @Test
    fun createRoom_marksCreatorAsHostAndNotReady() = runTest {
        val room = repository.createRoom(gameId = "dice", playerName = "Host")

        assertTrue(room.roomId.matches(Regex("[A-Z]{4,6}")))
        assertEquals("dice", room.gameId)
        assertEquals(RoomStatus.WAITING, room.status)
        assertEquals(1, room.players.size)
        assertTrue(room.players.single().isHost)
        assertFalse(room.players.single().isReady)
    }

    @Test
    fun joinRoom_addsSecondPlayerWhenRoomExists_andRejectsThirdPlayer() = runTest {
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")

        val joinedRoom = repository.joinRoom(createdRoom.roomId, "Guest")

        assertEquals(2, joinedRoom.players.size)
        assertEquals(RoomStatus.READY, joinedRoom.status)
        assertEquals(listOf("Host", "Guest"), joinedRoom.players.map { it.name })
        assertFalse(joinedRoom.players[1].isHost)
        assertTrue(joinedRoom.players.all { !it.isReady })

        expectIllegalState { repository.joinRoom(createdRoom.roomId, "Third") }
    }

    @Test
    fun observeRoom_emitsUpdatesFromRoomChanges() = runTest {
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val nextEmission = async(start = CoroutineStart.UNDISPATCHED) {
            repository.observeRoom(createdRoom.roomId).drop(1).first()
        }

        repository.joinRoom(createdRoom.roomId, "Guest")

        val observedRoom = nextEmission.await()
        assertEquals(2, observedRoom.players.size)
        assertEquals(repository.getRoom(createdRoom.roomId), observedRoom)
    }

    @Test
    fun startMatch_requiresBothPlayersReady() = runTest {
        val roomId = createReadyRoom(setGuestReady = false)
        val room = repository.getRoom(roomId)

        expectIllegalState { repository.startMatch(roomId, room.players[0].id) }

        val readyRoom = repository.setReady(roomId, repository.getRoom(roomId).players[1].id, true)
        val startedRoom = repository.startMatch(roomId, readyRoom.players.first { it.isHost }.id)

        assertEquals(RoomStatus.READY, readyRoom.status)
        assertEquals(RoomStatus.PLAYING, startedRoom.status)
        assertNotNull(startedRoom.currentMatchId)
        assertNull(startedRoom.lastMatchSummary)
    }

    @Test
    fun setAutoContinue_rejectsPlayingState() = runTest {
        val roomId = createStartedRoom()
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id

        expectIllegalState { repository.setAutoContinue(roomId, hostId, false) }
    }

    @Test
    fun hostCanUpdateTotalRoundsBeforeStart_andStartedMatchUsesConfiguredValue() = runTest {
        val roomId = createReadyRoom(setGuestReady = true)
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id

        val updatedRoom = repository.setTotalRounds(roomId = roomId, playerId = hostId, totalRounds = 7)
        val startedRoom = repository.startMatch(roomId = roomId, playerId = hostId)

        assertEquals(7, updatedRoom.config.totalRounds)
        assertEquals(7, startedRoom.config.totalRounds)
        assertEquals(7, startedRoom.currentMatch?.totalRounds)
    }

    @Test
    fun totalRoundsUpdate_requiresHostAndLobbyState() = runTest {
        val roomId = createReadyRoom(setGuestReady = true)
        val guestId = repository.getRoom(roomId).players.first { !it.isHost }.id
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id

        expectIllegalState { repository.setTotalRounds(roomId = roomId, playerId = guestId, totalRounds = 5) }

        repository.startMatch(roomId = roomId, playerId = hostId)

        expectIllegalState { repository.setTotalRounds(roomId = roomId, playerId = hostId, totalRounds = 5) }
    }

    @Test
    fun hostOnlyActions_requireHostPlayer() = runTest {
        val roomId = createReadyRoom(setGuestReady = true)
        val room = repository.getRoom(roomId)
        val guestId = room.players.first { !it.isHost }.id
        val hostId = room.players.first { it.isHost }.id

        expectIllegalState { repository.startMatch(roomId, guestId) }

        val lobbyRoom = repository.setAutoContinue(roomId, hostId, false)

        assertFalse(lobbyRoom.config.autoContinueEnabled)
        expectIllegalState { repository.setAutoContinue(roomId, guestId, true) }
    }

    @Test
    fun confirmNextRound_waitsForBothPlayersWhenAutoContinueDisabled() = runTest {
        val roomId = createReadyRoom(setGuestReady = true)
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id
        repository.setAutoContinue(roomId, hostId, false)
        repository.startMatch(roomId, hostId)

        val afterRound = repository.playNextRound(roomId)
        val afterFirstConfirmation = repository.confirmNextRound(roomId, afterRound.players[0].id)
        val afterSecondConfirmation = repository.confirmNextRound(roomId, afterRound.players[1].id)

        assertEquals(RoomStatus.ROUND_CONFIRMING, afterRound.status)
        assertTrue(afterFirstConfirmation.players.first { it.id == afterRound.players[0].id }.continueConfirmed)
        assertEquals(RoomStatus.ROUND_CONFIRMING, afterFirstConfirmation.status)
        assertTrue(afterSecondConfirmation.players.all { !it.continueConfirmed })
        assertEquals(RoomStatus.PLAYING, afterSecondConfirmation.status)
    }

    @Test
    fun playNextRound_entersRoundConfirmingEvenWhenAutoContinueIsEnabled() = runTest {
        val roomId = createStartedRoom()

        val afterRound = repository.playNextRound(roomId)

        assertTrue(afterRound.config.autoContinueEnabled)
        assertEquals(RoomStatus.ROUND_CONFIRMING, afterRound.status)
        assertNotNull(afterRound.currentMatch)
        assertEquals(1, afterRound.currentMatch?.currentRound)
        assertEquals(1, afterRound.currentMatch?.rounds?.size)
        assertNull(afterRound.currentMatch?.finalResult)
    }

    @Test
    fun playerRollMode_requiresBothPlayersToRollBeforePlayNextRound() = runTest {
        val roomId = createReadyRoom(setGuestReady = true)
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id
        val guestId = repository.getRoom(roomId).players.first { !it.isHost }.id
        repository.setPlayerRollEnabled(roomId, hostId, true)
        repository.startMatch(roomId, hostId)

        val afterHostRoll = repository.roll(roomId, hostId)
        val afterGuestRoll = repository.roll(roomId, guestId)
        val afterRound = repository.playNextRound(roomId)

        assertEquals(RoomStatus.PLAYING, afterHostRoll.status)
        assertEquals(RoomStatus.PLAYING, afterGuestRoll.status)
        expectIllegalState { repository.roll(roomId, hostId) }
        assertEquals(RoomStatus.ROUND_CONFIRMING, afterRound.status)
        assertEquals(1, afterRound.currentMatch?.currentRound)
    }

    @Test
    fun startMatch_andRoundProgress_exposeLiveMatchSessionOnRoom() = runTest {
        val roomId = createReadyRoom(setGuestReady = true)
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id

        val startedRoom = repository.startMatch(roomId, hostId)

        assertNotNull(startedRoom.currentMatch)
        assertEquals(startedRoom.currentMatchId, startedRoom.currentMatch?.matchId)
        assertEquals(RoomStatus.PLAYING, startedRoom.currentMatch?.status)
        assertEquals(0, startedRoom.currentMatch?.currentRound)
        assertTrue(startedRoom.currentMatch?.rounds?.isEmpty() == true)

        val afterRound = repository.playNextRound(roomId)

        assertEquals(RoomStatus.ROUND_CONFIRMING, afterRound.currentMatch?.status)
        assertEquals(1, afterRound.currentMatch?.currentRound)
        assertEquals(1, afterRound.currentMatch?.rounds?.single()?.roundIndex)
    }

    @Test
    fun setReady_rejectsChangesOutsideLobbyLifecycle() = runTest {
        val activeRoomId = createStartedRoom()

        expectIllegalState { repository.setReady(activeRoomId, repository.getRoom(activeRoomId).players[0].id, false) }

        val finishedRoom = playMatchToCompletion(activeRoomId)

        assertEquals(RoomStatus.FINISHED, finishedRoom.status)
        expectIllegalState { repository.setReady(activeRoomId, finishedRoom.players[0].id, true) }
    }

    @Test
    fun startMatch_requiresExplicitResetAfterFinishedMatch() = runTest {
        val roomId = createStartedRoom()
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id

        val finishedRoom = playMatchToCompletion(roomId)

        assertEquals(RoomStatus.FINISHED, finishedRoom.status)
        expectIllegalState { repository.startMatch(roomId, hostId) }
    }

    @Test
    fun playThreeRounds_producesFinalResult() = runTest {
        val roomId = createStartedRoom()

        val finishedRoom = playMatchToCompletion(roomId)

        assertEquals(RoomStatus.FINISHED, finishedRoom.status)
        assertNull(finishedRoom.currentMatchId)
        assertNotNull(finishedRoom.lastMatchSummary)
        assertEquals(3, finishedRoom.lastMatchSummary?.rounds?.size)
        assertEquals(3, finishedRoom.lastMatchSummary?.totalRounds)
        assertNotNull(finishedRoom.lastMatchSummary?.finalResult)
        assertTrue(finishedRoom.players.all { !it.continueConfirmed })
    }

    @Test
    fun thirdRound_requiresConfirmationBeforeMatchFinishes() = runTest {
        val roomId = createStartedRoom()

        repeat(2) {
            val afterRound = repository.playNextRound(roomId)
            repository.confirmNextRound(roomId, afterRound.players[0].id)
            repository.confirmNextRound(roomId, afterRound.players[1].id)
        }

        val thirdRound = repository.playNextRound(roomId)

        assertEquals(RoomStatus.ROUND_CONFIRMING, thirdRound.status)
        assertEquals(3, thirdRound.currentMatch?.currentRound)
        assertNull(thirdRound.lastMatchSummary)

        val afterHostConfirm = repository.confirmNextRound(roomId, thirdRound.players[0].id)
        assertEquals(RoomStatus.ROUND_CONFIRMING, afterHostConfirm.status)

        val finishedRoom = repository.confirmNextRound(roomId, thirdRound.players[1].id)
        assertEquals(RoomStatus.FINISHED, finishedRoom.status)
        assertNotNull(finishedRoom.lastMatchSummary)
        assertEquals(3, finishedRoom.lastMatchSummary?.rounds?.size)
    }

    @Test
    fun finishMatch_rejectsEarlyCompletionBeforeThreeRounds() = runTest {
        val roomId = createStartedRoom()
        val room = repository.getRoom(roomId)
        repository.playNextRound(roomId)
        repository.confirmNextRound(roomId, room.players[0].id)

        expectIllegalState { repository.finishMatch(roomId) }
    }

    @Test
    fun resetRoomForNextMatch_clearsTransientFlags_afterCompletedMatch() = runTest {
        val roomId = createStartedRoom()

        val finishedRoom = playMatchToCompletion(roomId)
        val resetRoom = repository.resetRoomForNextMatch(roomId)

        assertEquals(RoomStatus.FINISHED, finishedRoom.status)
        assertNull(finishedRoom.currentMatchId)
        assertTrue(finishedRoom.config.autoContinueEnabled)
        assertTrue(finishedRoom.players.all { !it.continueConfirmed })
        assertEquals(RoomStatus.READY, resetRoom.status)
        assertTrue(resetRoom.players.all { !it.isReady && !it.continueConfirmed })
        assertNull(resetRoom.currentMatchId)
        assertNull(resetRoom.currentMatch)
        assertEquals(finishedRoom.lastMatchSummary, resetRoom.lastMatchSummary)
        assertTrue(resetRoom.config.autoContinueEnabled)
    }

    @Test
    fun getGameList_returnsBuiltInCatalog() {
        val games = repository.getGameList()

        assertTrue(games.isNotEmpty())
        assertTrue(games.all { it.id.isNotBlank() && it.name.isNotBlank() })
        assertEquals("随机比大小", games.single().name)
    }

    @Test
    fun qrActionController_keepsLastDispatchInMemory() {
        val controller = LocalQrActionController()

        controller.dispatchMatchResult(roomId = "ROOM", result = GameOutcome.DRAW)

        assertEquals("ROOM" to GameOutcome.DRAW, controller.lastDispatch)
    }

    private suspend fun createStartedRoom(): String {
        val roomId = createReadyRoom(setGuestReady = true)
        val hostId = repository.getRoom(roomId).players.first { it.isHost }.id
        repository.startMatch(roomId, hostId)
        return roomId
    }

    private suspend fun playMatchToCompletion(roomId: String): com.mumu.game.domain.model.Room {
        repeat(2) {
            val afterRound = repository.playNextRound(roomId)
            repository.confirmNextRound(roomId, afterRound.players[0].id)
            repository.confirmNextRound(roomId, afterRound.players[1].id)
        }
        val finalRound = repository.playNextRound(roomId)
        repository.confirmNextRound(roomId, finalRound.players[0].id)
        return repository.confirmNextRound(roomId, finalRound.players[1].id)
    }

    private suspend fun createReadyRoom(setGuestReady: Boolean): String {
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val joinedRoom = repository.joinRoom(createdRoom.roomId, "Guest")
        repository.setReady(createdRoom.roomId, joinedRoom.players[0].id, true)
        if (setGuestReady) {
            repository.setReady(createdRoom.roomId, joinedRoom.players[1].id, true)
        }
        return createdRoom.roomId
    }

    private suspend fun expectIllegalState(block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("Expected IllegalStateException but was ${error?.javaClass?.simpleName}", error is IllegalStateException)
    }
}
