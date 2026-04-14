package com.mumu.game.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mumu.game.domain.model.Room
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.ui.state.MatchConfigUiState
import com.mumu.game.ui.state.MatchProgressUiState
import com.mumu.game.ui.state.MatchUiState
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

class MatchViewModel(
    private val repository: GameRepository,
    private val scope: CoroutineScope? = null,
) : ViewModel() {
    sealed interface Event {
        data class ShowMessage(val message: String) : Event
    }

    private val coroutineScope: CoroutineScope
        get() = scope ?: viewModelScope

    private val _uiState = MutableStateFlow(MatchUiState())
    val uiState: StateFlow<MatchUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<Event>(replay = 0)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    private var roomId: String? = null
    private var roomObserverJob: Job? = null

    fun bindRoom(roomId: String) {
        if (this.roomId == roomId && roomObserverJob != null) {
            return
        }
        runAction {
            val room = repository.getRoom(roomId)
            val roomFlow = repository.observeRoom(roomId)
            this.roomId = roomId
            updateState(room)
            roomObserverJob?.cancel()
            roomObserverJob = coroutineScope.launch {
                roomFlow.collectLatest { observedRoom ->
                    updateState(observedRoom)
                }
            }
        }
    }

    fun playNextRound() {
        val currentRoomId = roomId ?: return
        runAction {
            updateState(repository.playNextRound(currentRoomId))
        }
    }

    fun resetForNextMatch() {
        val currentRoomId = roomId ?: return
        runAction {
            updateState(repository.resetRoomForNextMatch(currentRoomId))
        }
    }

    private fun updateState(room: Room) {
        val match = room.currentMatch ?: room.lastMatchSummary
        _uiState.update {
            MatchUiState(
                roomId = room.roomId,
                matchId = room.currentMatchId ?: room.lastMatchSummary?.matchId,
                status = room.status,
                progress = MatchProgressUiState(
                    currentRound = match?.currentRound ?: 0,
                    totalRounds = match?.totalRounds ?: 0,
                    rounds = match?.rounds.orEmpty(),
                    finalResult = room.lastMatchSummary?.finalResult,
                ),
                config = MatchConfigUiState(
                    autoContinueEnabled = room.config.autoContinueEnabled,
                ),
            )
        }
    }

    private fun runAction(action: suspend () -> Unit) {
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
        coroutineScope.launch {
            _events.emit(Event.ShowMessage(text))
        }
    }
}
