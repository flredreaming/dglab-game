package com.mumu.game.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mumu.game.domain.model.Room
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.ui.state.CurrentPlayerUiState
import com.mumu.game.ui.state.RoomConfigUiState
import com.mumu.game.ui.state.RoomUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    private val waitForNextCountdownSecond: suspend () -> Unit = { delay(1_000) },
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
    private var autoContinueCountdownJob: Job? = null
    private var countdownMatchId: String? = null
    private var countdownRound: Int? = null

    fun createRoom(gameId: String, playerName: String) {
        runRoomAction {
            val room = repository.createRoom(gameId = gameId, playerName = playerName)
            val playerId = repository.currentPlayerId(room.roomId) ?: room.players.first { it.isHost }.id
            bindRoom(roomId = room.roomId, playerId = playerId)
        }
    }

    fun joinRoom(roomId: String, playerName: String) {
        runRoomAction {
            val room = repository.joinRoom(roomId = roomId, playerName = playerName)
            val playerId = repository.currentPlayerId(room.roomId) ?: room.players.last().id
            bindRoom(roomId = room.roomId, playerId = playerId)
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

    fun setTotalRounds(totalRounds: Int) {
        val roomId = uiState.value.roomId
        val playerId = currentPlayerId ?: return
        runRoomAction {
            updateState(repository.setTotalRounds(roomId = roomId, playerId = playerId, totalRounds = totalRounds))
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
            room.status == RoomStatus.READY &&
            room.players.size == 2 &&
            room.players.all { it.isReady } &&
            room.currentMatchId == null
        val countdownSecondsRemaining = if (shouldRunAutoContinueCountdown(room)) {
            _uiState.value.autoContinueSecondsRemaining ?: AUTO_CONTINUE_SECONDS
        } else {
            null
        }

        _uiState.update {
            RoomUiState(
                roomId = room.roomId,
                gameId = room.gameId,
                gameName = gamesById[room.gameId]?.name.orEmpty(),
                status = room.status,
                players = room.players,
                currentPlayer = CurrentPlayerUiState(
                    id = currentPlayer?.id,
                    name = currentPlayer?.name.orEmpty(),
                    isReady = currentPlayer?.isReady == true,
                ),
                config = RoomConfigUiState(
                    autoContinueEnabled = room.config.autoContinueEnabled,
                    totalRounds = room.config.totalRounds,
                    playerRollEnabled = room.config.playerRollEnabled,
                    canEdit = isCurrentUserHost && room.status in setOf(RoomStatus.WAITING, RoomStatus.READY),
                ),
                currentMatchId = room.currentMatchId,
                currentMatch = room.currentMatch,
                lastMatchSummary = room.lastMatchSummary,
                autoContinueSecondsRemaining = countdownSecondsRemaining,
                canStart = canStart,
                isCurrentUserHost = isCurrentUserHost,
                message = null,
            )
        }

        syncAutoContinueCountdown(room)
    }

    private fun shouldRunAutoContinueCountdown(room: Room): Boolean {
        val currentRound = room.currentMatch?.currentRound ?: return false
        val totalRounds = room.currentMatch.totalRounds
        return room.status == RoomStatus.ROUND_CONFIRMING &&
            room.config.autoContinueEnabled &&
            currentRound in 1 until totalRounds
    }

    private fun syncAutoContinueCountdown(room: Room) {
        if (!shouldRunAutoContinueCountdown(room)) {
            cancelAutoContinueCountdown()
            return
        }

        val currentRound = room.currentMatch?.currentRound ?: return
        if (
            autoContinueCountdownJob?.isActive == true &&
            countdownMatchId == room.currentMatchId &&
            countdownRound == currentRound
        ) {
            return
        }

        cancelAutoContinueCountdown(clearState = false)
        countdownMatchId = room.currentMatchId
        countdownRound = currentRound
        _uiState.update { it.copy(autoContinueSecondsRemaining = AUTO_CONTINUE_SECONDS) }
        autoContinueCountdownJob = coroutineScope.launch {
            for (secondsRemaining in AUTO_CONTINUE_SECONDS - 1 downTo 0) {
                waitForNextCountdownSecond()
                _uiState.update { currentState ->
                    if (
                        currentState.status != RoomStatus.ROUND_CONFIRMING ||
                        !currentState.config.autoContinueEnabled ||
                        currentState.currentMatch?.currentRound != countdownRound
                    ) {
                        currentState
                    } else {
                        currentState.copy(autoContinueSecondsRemaining = secondsRemaining)
                    }
                }
                if (secondsRemaining == 0) {
                    autoAdvanceRoundAfterTimeout()
                }
            }
        }
    }

    private fun cancelAutoContinueCountdown(clearState: Boolean = true) {
        autoContinueCountdownJob?.cancel()
        autoContinueCountdownJob = null
        countdownMatchId = null
        countdownRound = null
        if (clearState) {
            _uiState.update { it.copy(autoContinueSecondsRemaining = null) }
        }
    }

    private fun autoAdvanceRoundAfterTimeout() {
        val roomId = uiState.value.roomId
        if (roomId.isBlank()) return

        runRoomAction {
            var room = repository.getRoom(roomId)
            if (!shouldRunAutoContinueCountdown(room)) return@runRoomAction

            room.players
                .filterNot { it.continueConfirmed }
                .forEach { player ->
                    room = repository.confirmNextRound(roomId = roomId, playerId = player.id)
                }
            updateState(room)
        }
    }

    private fun runRoomAction(action: suspend () -> Unit) {
        coroutineScope.launch {
            try {
                action()
            } catch (error: IllegalArgumentException) {
                emitMessage(error.message)
            } catch (error: IllegalStateException) {
                emitMessage(error.message)
            }
        }
    }

    private fun emitMessage(message: String?) {
        val text = message ?: return
        _uiState.update { it.copy(message = text) }
        coroutineScope.launch {
            _events.emit(Event.ShowMessage(text))
        }
    }

    private companion object {
        const val AUTO_CONTINUE_SECONDS = 15
    }
}
