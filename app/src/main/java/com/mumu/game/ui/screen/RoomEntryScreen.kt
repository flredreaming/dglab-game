package com.mumu.game.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(text = "返回")
        }

        Text(text = "进入房间", style = MaterialTheme.typography.headlineSmall)
        Text(text = "游戏 ID: ${uiState.gameId}", style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(
            value = uiState.playerName,
            onValueChange = onPlayerNameChange,
            label = { Text("玩家名称") },
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = uiState.roomIdInput,
            onValueChange = onRoomIdInputChange,
            label = { Text("房间 ID") },
            modifier = Modifier.fillMaxWidth(),
        )

        Button(onClick = onCreateRoomClick, modifier = Modifier.fillMaxWidth()) {
            Text(text = "创建房间")
        }

        Button(onClick = onJoinRoomClick, modifier = Modifier.fillMaxWidth()) {
            Text(text = "加入房间")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RoomEntryScreenPreview() {
    GameTheme {
        RoomEntryScreen(
            uiState = RoomEntryUiState(gameId = "dice", playerName = "Host", roomIdInput = "ABCD"),
            onBack = {},
            onPlayerNameChange = {},
            onRoomIdInputChange = {},
            onCreateRoomClick = {},
            onJoinRoomClick = {},
        )
    }
}
