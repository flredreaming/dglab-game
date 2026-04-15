package com.mumu.game.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.mumu.game.ui.state.RoomEntryUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RoomEntryViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(RoomEntryUiState())
    val uiState: StateFlow<RoomEntryUiState> = _uiState.asStateFlow()

    fun setGame(gameId: String) {
        _uiState.update { it.copy(gameId = gameId) }
    }

    fun setPlayerName(playerName: String) {
        _uiState.update { it.copy(playerName = playerName) }
    }

    fun setRoomIdInput(roomId: String) {
        _uiState.update { it.copy(roomIdInput = roomId) }
    }

    fun setServerAddressInput(serverAddress: String) {
        _uiState.update { it.copy(serverAddressInput = serverAddress) }
    }

    fun showCreateModeDialog() {
        _uiState.update {
            it.copy(
                isCreateModeDialogVisible = true,
                isJoinModeDialogVisible = false,
            )
        }
    }

    fun showJoinModeDialog() {
        _uiState.update {
            it.copy(
                isCreateModeDialogVisible = false,
                isJoinModeDialogVisible = true,
            )
        }
    }

    fun dismissDialogs() {
        _uiState.update {
            it.copy(
                isCreateModeDialogVisible = false,
                isJoinModeDialogVisible = false,
            )
        }
    }
}
