package com.mumu.game.ui.viewmodel

import com.mumu.game.data.local.LocalGameRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchViewModelTest {
    private val repository = LocalGameRepository()

    @Test
    fun bindRoom_missingRoom_emitsMessage() = runBlocking {
        val scope = testScope()
        val viewModel = MatchViewModel(repository = repository, scope = scope)
        val message = async(start = CoroutineStart.UNDISPATCHED) {
            viewModel.events.first() as MatchViewModel.Event.ShowMessage
        }

        viewModel.bindRoom("MISS")

        assertTrue(message.await().message.contains("Room not found"))
        scope.cancel()
    }

    @Test
    fun bindRoom_mapsNestedProgressAndConfigState() = runBlocking {
        val createdRoom = repository.createRoom(gameId = "dice", playerName = "Host")
        val joinedRoom = repository.joinRoom(roomId = createdRoom.roomId, playerName = "Guest")
        val hostId = joinedRoom.players.first { it.isHost }.id
        val guestId = joinedRoom.players.first { !it.isHost }.id
        repository.setReady(createdRoom.roomId, hostId, true)
        repository.setReady(createdRoom.roomId, guestId, true)
        repository.setAutoContinue(createdRoom.roomId, hostId, false)
        repository.setTotalRounds(createdRoom.roomId, hostId, 5)
        repository.startMatch(createdRoom.roomId, hostId)
        repository.playNextRound(createdRoom.roomId)

        val scope = testScope()
        val viewModel = MatchViewModel(repository = repository, scope = scope)

        viewModel.bindRoom(createdRoom.roomId)

        assertEquals(createdRoom.roomId, viewModel.uiState.value.roomId)
        assertEquals(1, viewModel.uiState.value.progress.currentRound)
        assertEquals(5, viewModel.uiState.value.progress.totalRounds)
        assertEquals(1, viewModel.uiState.value.progress.rounds.size)
        assertEquals(false, viewModel.uiState.value.config.autoContinueEnabled)
        scope.cancel()
    }

    private fun testScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
}
