package com.mumu.game.ui.viewmodel

import com.mumu.game.data.local.LocalGameRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomViewModelTest {
    private val repository = LocalGameRepository()

    @Test
    fun createRoom_updatesUiStateWithRoomId() = runBlocking {
        val scope = testScope()
        val viewModel = RoomViewModel(repository = repository, scope = scope)

        viewModel.createRoom(gameId = "dice", playerName = "Host")

        assertTrue(viewModel.uiState.value.roomId.isNotBlank())
        assertTrue(viewModel.uiState.value.isCurrentUserHost)
        scope.cancel()
    }

    @Test
    fun joinRoom_missingRoom_emitsMessage() = runBlocking {
        val scope = testScope()
        val viewModel = RoomViewModel(repository = repository, scope = scope)
        val message = async(start = CoroutineStart.UNDISPATCHED) {
            viewModel.events.first() as RoomViewModel.Event.ShowMessage
        }

        viewModel.joinRoom(roomId = "MISS", playerName = "Guest")

        assertTrue(message.await().message.contains("Room not found"))
        scope.cancel()
    }

    @Test
    fun toggleAutoContinue_updatesUiState() = runBlocking {
        val scope = testScope()
        val viewModel = RoomViewModel(repository = repository, scope = scope)
        viewModel.createRoom(gameId = "dice", playerName = "Host")

        viewModel.toggleAutoContinue(enabled = false)

        assertFalse(viewModel.uiState.value.config.autoContinueEnabled)
        scope.cancel()
    }

    @Test
    fun changeTotalRounds_updatesUiStateForHostBeforeStart() = runBlocking {
        val scope = testScope()
        val viewModel = RoomViewModel(repository = repository, scope = scope)
        viewModel.createRoom(gameId = "dice", playerName = "Host")

        viewModel.setTotalRounds(totalRounds = 7)

        assertEquals(7, viewModel.uiState.value.config.totalRounds)
        scope.cancel()
    }

    @Test
    fun startButton_onlyEnabledWhenBothReadyAndHost() = runBlocking {
        val hostScope = testScope()
        val hostViewModel = RoomViewModel(repository = repository, scope = hostScope)
        hostViewModel.createRoom(gameId = "dice", playerName = "Host")
        val roomId = hostViewModel.uiState.value.roomId

        val guestScope = testScope()
        val guestViewModel = RoomViewModel(repository = repository, scope = guestScope)
        guestViewModel.joinRoom(roomId = roomId, playerName = "Guest")

        assertFalse(hostViewModel.uiState.value.canStart)
        assertFalse(guestViewModel.uiState.value.canStart)

        val room = repository.getRoom(roomId)
        repository.setReady(roomId, room.players[0].id, true)
        repository.setReady(roomId, room.players[1].id, true)

        assertTrue(hostViewModel.uiState.value.canStart)
        assertFalse(guestViewModel.uiState.value.canStart)
        hostScope.cancel()
        guestScope.cancel()
    }

    @Test
    fun bindRoom_rehydratesExistingRoomForCurrentPlayer() = runBlocking {
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val joinedRoom = repository.joinRoom(roomId = createdRoom.roomId, playerName = "Guest")
        val hostId = joinedRoom.players.first { it.isHost }.id
        repository.setReady(createdRoom.roomId, joinedRoom.players[0].id, true)
        repository.setReady(createdRoom.roomId, joinedRoom.players[1].id, true)
        repository.startMatch(createdRoom.roomId, hostId)

        val scope = testScope()
        val viewModel = RoomViewModel(repository = repository, scope = scope)

        viewModel.bindRoom(roomId = createdRoom.roomId, playerId = hostId)

        assertEquals(createdRoom.roomId, viewModel.uiState.value.roomId)
        assertTrue(viewModel.uiState.value.isCurrentUserHost)
        assertFalse(viewModel.uiState.value.canStart)
        assertNotNull(viewModel.uiState.value.currentMatch)
        scope.cancel()
    }

    @Test
    fun confirmNextRound_returnsRoomToPlayingAfterBothPlayersConfirm() = runBlocking {
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val joinedRoom = repository.joinRoom(roomId = createdRoom.roomId, playerName = "Guest")
        val hostId = joinedRoom.players.first { it.isHost }.id
        val guestId = joinedRoom.players.first { !it.isHost }.id
        repository.setReady(createdRoom.roomId, hostId, true)
        repository.setReady(createdRoom.roomId, guestId, true)
        repository.setAutoContinue(createdRoom.roomId, hostId, false)
        repository.startMatch(createdRoom.roomId, hostId)
        repository.playNextRound(createdRoom.roomId)

        val hostScope = testScope()
        val hostViewModel = RoomViewModel(repository = repository, scope = hostScope)
        hostViewModel.bindRoom(createdRoom.roomId, hostId)

        val guestScope = testScope()
        val guestViewModel = RoomViewModel(repository = repository, scope = guestScope)
        guestViewModel.bindRoom(createdRoom.roomId, guestId)

        hostViewModel.confirmNextRound()
        guestViewModel.confirmNextRound()

        assertEquals("ROUND_CONFIRMING should clear after the second confirmation", true, hostViewModel.uiState.value.status != com.mumu.game.domain.model.RoomStatus.ROUND_CONFIRMING)
        assertEquals(com.mumu.game.domain.model.RoomStatus.PLAYING, hostViewModel.uiState.value.status)
        assertTrue(hostViewModel.uiState.value.players.all { !it.continueConfirmed })
        hostScope.cancel()
        guestScope.cancel()
    }

    @Test
    fun roundConfirming_withAutoContinue_countsDownAndAdvancesOnTimeout() = runBlocking {
        val delays = Channel<Unit>(capacity = Channel.UNLIMITED)
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val joinedRoom = repository.joinRoom(roomId = createdRoom.roomId, playerName = "Guest")
        val hostId = joinedRoom.players.first { it.isHost }.id
        val guestId = joinedRoom.players.first { !it.isHost }.id
        repository.setReady(createdRoom.roomId, hostId, true)
        repository.setReady(createdRoom.roomId, guestId, true)
        repository.setAutoContinue(createdRoom.roomId, hostId, true)
        repository.startMatch(createdRoom.roomId, hostId)
        repository.playNextRound(createdRoom.roomId)

        val scope = testScope()
        val viewModel = RoomViewModel(
            repository = repository,
            scope = scope,
            waitForNextCountdownSecond = { delays.receive() },
        )

        viewModel.bindRoom(createdRoom.roomId, hostId)

        assertEquals(15, viewModel.uiState.value.autoContinueSecondsRemaining)
        repeat(15) { delays.send(Unit) }

        assertEquals(com.mumu.game.domain.model.RoomStatus.PLAYING, viewModel.uiState.value.status)
        assertEquals(null, viewModel.uiState.value.autoContinueSecondsRemaining)
        assertTrue(viewModel.uiState.value.players.all { !it.continueConfirmed })
        scope.cancel()
    }

    @Test
    fun toggleAutoContinueDuringRoundConfirming_isRejected() = runBlocking {
        val delays = Channel<Unit>(capacity = Channel.UNLIMITED)
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val joinedRoom = repository.joinRoom(roomId = createdRoom.roomId, playerName = "Guest")
        val hostId = joinedRoom.players.first { it.isHost }.id
        val guestId = joinedRoom.players.first { !it.isHost }.id
        repository.setReady(createdRoom.roomId, hostId, true)
        repository.setReady(createdRoom.roomId, guestId, true)
        repository.setAutoContinue(createdRoom.roomId, hostId, true)
        repository.startMatch(createdRoom.roomId, hostId)
        repository.playNextRound(createdRoom.roomId)

        val scope = testScope()
        val viewModel = RoomViewModel(
            repository = repository,
            scope = scope,
            waitForNextCountdownSecond = { delays.receive() },
        )

        viewModel.bindRoom(createdRoom.roomId, hostId)
        viewModel.toggleAutoContinue(enabled = false)

        assertEquals(com.mumu.game.domain.model.RoomStatus.ROUND_CONFIRMING, viewModel.uiState.value.status)
        assertTrue(viewModel.uiState.value.config.autoContinueEnabled)
        assertEquals(15, viewModel.uiState.value.autoContinueSecondsRemaining)
        scope.cancel()
    }

    private fun testScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
}
