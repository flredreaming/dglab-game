package com.mumu.game.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mumu.game.ui.state.RoomEntryUiState
import com.mumu.game.ui.theme.GameTheme

@Composable
fun RoomEntryScreen(
    uiState: RoomEntryUiState,
    onBack: () -> Unit,
    onPlayerNameChange: (String) -> Unit,
    onRoomIdInputChange: (String) -> Unit,
    onCreateRoomClick: () -> Unit,
    onJoinRoomClick: () -> Unit,
    modifier: Modifier = Modifier,
    onShowCreateModeDialog: () -> Unit = {},
    onShowJoinModeDialog: () -> Unit = {},
    onDismissDialogs: () -> Unit = {},
    onServerAddressChange: (String) -> Unit = {},
    onRemoteCreateRoomClick: () -> Unit = {},
    onRemoteJoinRoomClick: () -> Unit = {},
    onLanJoinRoomClick: (String) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(text = BACK_LABEL)
        }

        Text(text = SCREEN_TITLE, style = MaterialTheme.typography.headlineSmall)
        Text(text = "$GAME_ID_LABEL: ${uiState.gameId}", style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(
            value = uiState.playerName,
            onValueChange = onPlayerNameChange,
            label = { Text(PLAYER_NAME_LABEL) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        OutlinedTextField(
            value = uiState.roomIdInput,
            onValueChange = onRoomIdInputChange,
            label = { Text(ROOM_ID_LABEL) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Button(
            onClick = onShowCreateModeDialog,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = CREATE_ROOM_LABEL)
        }

        Button(
            onClick = onShowJoinModeDialog,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = JOIN_ROOM_LABEL)
        }
    }

    if (uiState.isCreateModeDialogVisible) {
        ConnectionModeDialog(
            title = CREATE_DIALOG_TITLE,
            onDismissRequest = onDismissDialogs,
        ) {
            DialogActionButton(
                label = LOCAL_ROOM_LABEL,
                onClick = {
                    onDismissDialogs()
                    onCreateRoomClick()
                },
            )
            DialogActionButton(
                label = REMOTE_CREATE_LABEL,
                onClick = {
                    onDismissDialogs()
                    onRemoteCreateRoomClick()
                },
            )
        }
    }

    if (uiState.isJoinModeDialogVisible) {
        ConnectionModeDialog(
            title = JOIN_DIALOG_TITLE,
            onDismissRequest = onDismissDialogs,
        ) {
            DialogActionButton(
                label = LOCAL_ROOM_LABEL,
                onClick = {
                    onDismissDialogs()
                    onJoinRoomClick()
                },
            )
            DialogActionButton(
                label = REMOTE_JOIN_LABEL,
                onClick = {
                    onDismissDialogs()
                    onRemoteJoinRoomClick()
                },
            )
            OutlinedTextField(
                value = uiState.serverAddressInput,
                onValueChange = onServerAddressChange,
                label = { Text(SERVER_ADDRESS_LABEL) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(SERVER_ADDRESS_TAG),
                singleLine = true,
            )
            DialogActionButton(
                label = LAN_JOIN_LABEL,
                enabled = uiState.serverAddressInput.isNotBlank(),
                onClick = {
                    onDismissDialogs()
                    onLanJoinRoomClick(uiState.serverAddressInput.trim())
                },
            )
        }
    }
}

@Composable
private fun ConnectionModeDialog(
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                content()
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = CANCEL_LABEL)
            }
        },
    )
}

@Composable
private fun DialogActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = label)
    }
}

@Preview(showBackground = true)
@Composable
private fun RoomEntryScreenPreview() {
    GameTheme {
        RoomEntryScreen(
            uiState = RoomEntryUiState(
                gameId = "dice",
                playerName = "Host",
                roomIdInput = "ABCD",
                serverAddressInput = "192.168.0.8:8000",
                isJoinModeDialogVisible = true,
            ),
            onBack = {},
            onPlayerNameChange = {},
            onRoomIdInputChange = {},
            onCreateRoomClick = {},
            onJoinRoomClick = {},
        )
    }
}

private const val BACK_LABEL = "\u8fd4\u56de"
private const val SCREEN_TITLE = "\u8fdb\u5165\u623f\u95f4"
private const val GAME_ID_LABEL = "\u6e38\u620f ID"
private const val PLAYER_NAME_LABEL = "\u73a9\u5bb6\u540d\u79f0"
private const val ROOM_ID_LABEL = "\u623f\u95f4 ID"
private const val CREATE_ROOM_LABEL = "\u521b\u5efa\u623f\u95f4"
private const val JOIN_ROOM_LABEL = "\u52a0\u5165\u623f\u95f4"
private const val CREATE_DIALOG_TITLE = "\u9009\u62e9\u521b\u5efa\u65b9\u5f0f"
private const val JOIN_DIALOG_TITLE = "\u9009\u62e9\u52a0\u5165\u65b9\u5f0f"
private const val LOCAL_ROOM_LABEL = "\u672c\u673a\u623f\u95f4"
private const val REMOTE_CREATE_LABEL = "\u8fdc\u7a0b\u8054\u673a"
private const val REMOTE_JOIN_LABEL = "\u8fdc\u7a0b\u623f\u95f4"
private const val SERVER_ADDRESS_LABEL = "\u670d\u52a1\u5668\u5730\u5740 (IP:\u7aef\u53e3)"
private const val LAN_JOIN_LABEL = "\u5c40\u57df\u7f51 IP \u627e\u623f\u95f4"
private const val CANCEL_LABEL = "\u53d6\u6d88"
private const val SERVER_ADDRESS_TAG = "room_entry_server_address"
