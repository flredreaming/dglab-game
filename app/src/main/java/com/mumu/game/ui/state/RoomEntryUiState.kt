package com.mumu.game.ui.state

data class RoomEntryUiState(
    val gameId: String = "",
    val playerName: String = "",
    val roomIdInput: String = "",
    val serverAddressInput: String = "",
    val isCreateModeDialogVisible: Boolean = false,
    val isJoinModeDialogVisible: Boolean = false,
    val discoveredLanServers: List<String> = emptyList(),
)
