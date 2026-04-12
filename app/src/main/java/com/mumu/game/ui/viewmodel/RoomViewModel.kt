package com.mumu.game.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mumu.game.domain.model.Room
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.ui.state.RoomUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RoomViewModel(
    private val repository: GameRepository,
    private val scope: CoroutineScope? = null,
) : ViewModel() {
    sealed interface Event {
        data class ShowMessage(val message: String) : Event
    }

    private val gamesById = repository.getGameList().associateBy { it.id }
    private val coroutineScope: CoroutineScope
        get() = scope ?: viewModelScope

    private val _uiState = MutableStateFlow(RoomUiState())
    val uiState: StateFlow<RoomUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<Event>(replay = 0)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    private var currentPlayerId: String? = null
    private var roomObserverJob: Job? = null

    fun createRoom(gameId: String, playerName: String) {
        runRoomAction {
            val room = repository.createRoom(gameId = gameId, playerName = playerName)
            bindRoom(roomId = room.roomId, playerId = room.players.first { it.isHost }.id)
        }
    }

    fun joinRoom(roomId: String, playerName: String) {
        runRoomAction {
            val room = repository.joinRoom(roomId = roomId, playerName = playerName)
            bindRoom(roomId = room.roomId, playerId = room.players.last().id)
        }
    }

    fun bindRoom(roomId: String, playerId: String) {
        runRoomAction {
            val room = repository.getRoom(roomId)
            check(room.players.any { it.id == playerId }) { "Player not found: $playerId" }
            currentPlayerId = playerId
            observeRoom(room)
        }
    }

    fun setReady(isReady: Boolean) {
        val roomId = uiState.value.roomId
        val playerId = currentPlayerId ?: return
        runRoomAction {
            updateState(repository.setReady(roomId = roomId, playerId = playerId, isReady = isReady))
        }
    }

    fun selectPlayer(playerId: String) {
        val roomId = uiState.value.roomId
        if (roomId.isBlank()) return
        runRoomAction {
            val room = repository.getRoom(roomId)
            check(room.players.any { it.id == playerId }) { "Player not found: $playerId" }
            currentPlayerId = playerId
            updateState(room)
        }
    }

    fun toggleAutoContinue(enabled: Boolean) {
        val roomId = uiState.value.roomId
        val playerId = currentPlayerId ?: return
        runRoomAction {
            updateState(repository.setAutoContinue(roomId = roomId, playerId = playerId, enabled = enabled))
        }
    }

    fun startMatch() {
        val roomId = uiState.value.roomId
        val playerId = currentPlayerId ?: return
        runRoomAction {
            updateState(repository.startMatch(roomId = roomId, playerId = playerId))
        }
    }

    fun confirmNextRound() {
        val roomId = uiState.value.roomId
        val playerId = currentPlayerId ?: return
        runRoomAction {
            updateState(repository.confirmNextRound(roomId = roomId, playerId = playerId))
        }
    }

    fun resetForNextMatch() {
        val roomId = uiState.value.roomId
        if (roomId.isBlank()) return
        runRoomAction {
            updateState(repository.resetRoomForNextMatch(roomId))
        }
    }

    private fun observeRoom(room: Room) {
        updateState(room)
        roomObserverJob?.cancel()
        roomObserverJob = coroutineScope.launch {
            repository.observeRoom(room.roomId).collectLatest { observedRoom ->
                updateState(observedRoom)
            }
        }
    }

    private fun updateState(room: Room) {
        val currentPlayer = room.players.firstOrNull { it.id == currentPlayerId }
        val isCurrentUserHost = currentPlayer?.isHost == true
        val canStart = isCurrentUserHost &&
            room.status == com.mumu.game.domain.model.RoomStatus.READY &&
            room.players.size == 2 &&
            room.players.all { it.isReady } &&
            room.currentMatchId == null

        _uiState.update {
            RoomUiState(
                roomId = room.roomId,
                gameId = room.gameId,
                gameName = gamesById[room.gameId]?.name.orEmpty(),
                status = room.status,
                players = room.players,
                currentPlayerId = currentPlayer?.id,
                currentPlayerName = currentPlayer?.name.orEmpty(),
                isCurrentPlayerReady = currentPlayer?.isReady == true,
                autoContinueEnabled = room.autoContinueEnabled,
                currentMatchId = room.currentMatchId,
                currentMatch = room.currentMatch,
                lastMatchSummary = room.lastMatchSummary,
                canStart = canStart,
                isCurrentUserHost = isCurrentUserHost,
                message = null,
            )
        }
    }

    private fun runRoomAction(action: () -> Unit) {
        try {
            action()
        } catch (error: IllegalArgumentException) {
            emitMessage(error.message)
        } catch (error: IllegalStateException) {
            emitMessage(error.message)
        }
    }

    private fun emitMessage(message: String?) {
        val text = message ?: return
        _uiState.update { it.copy(message = text) }
        coroutineScope.launch {
            _events.emit(Event.ShowMessage(text))
        }
    }
}
