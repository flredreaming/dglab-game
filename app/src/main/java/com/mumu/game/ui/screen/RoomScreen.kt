package com.mumu.game.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mumu.game.domain.model.Player
import com.mumu.game.ui.state.RoomUiState
import com.mumu.game.ui.theme.GameTheme

@Composable
fun RoomScreen(
    uiState: RoomUiState,
    onBack: () -> Unit,
    onPlayerSelected: (String) -> Unit,
    onReadyChange: (Boolean) -> Unit,
    onStartMatchClick: () -> Unit,
    onBindQrClick: () -> Unit,
    onAutoContinueChange: (Boolean) -> Unit,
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

        Text(text = "房间", style = MaterialTheme.typography.headlineSmall)
        Text(text = "房间 ID: ${uiState.roomId}")
        Text(text = "游戏: ${uiState.gameName.ifBlank { uiState.gameId }}")
        Text(text = "当前操作玩家: ${uiState.currentPlayerName.ifBlank { "未选择" }}")

        uiState.players.forEach { player ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onPlayerSelected(player.id) }) {
                    Text(text = player.name)
                }
                Text(
                    text = buildString {
                        if (player.isHost) append("房主 ")
                        append(if (player.isReady) "已准备" else "未准备")
                        if (uiState.currentPlayerId == player.id) append(" 当前")
                    }
                )
            }
        }

        Button(
            onClick = { onReadyChange(!uiState.isCurrentPlayerReady) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (uiState.isCurrentPlayerReady) "取消准备" else "准备")
        }

        Button(
            onClick = onStartMatchClick,
            enabled = uiState.canStart,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "开始游戏")
        }

        Button(onClick = onBindQrClick, modifier = Modifier.fillMaxWidth()) {
            Text(text = "绑定二维码")
        }

        uiState.lastMatchSummary?.let { summary ->
            Text(text = "上局结果: ${summary.finalResult?.name ?: "-"}")
            summary.rounds.forEach { round ->
                Text(text = "第 ${round.roundIndex} 回合: ${round.playerOneResult.name} / ${round.playerTwoResult.name}")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "自动继续")
            Switch(
                checked = uiState.autoContinueEnabled,
                onCheckedChange = onAutoContinueChange,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RoomScreenPreview() {
    GameTheme {
        RoomScreen(
            uiState = RoomUiState(
                roomId = "ABCD",
                gameId = "dice",
                gameName = "随机比大小",
                players = listOf(
                    Player(id = "1", name = "Host", isHost = true, isReady = true),
                    Player(id = "2", name = "Guest", isHost = false, isReady = true),
                ),
                currentPlayerId = "1",
                currentPlayerName = "Host",
                isCurrentPlayerReady = true,
                autoContinueEnabled = true,
                canStart = true,
                isCurrentUserHost = true,
            ),
            onBack = {},
            onPlayerSelected = {},
            onReadyChange = {},
            onStartMatchClick = {},
            onBindQrClick = {},
            onAutoContinueChange = {},
        )
    }
}
