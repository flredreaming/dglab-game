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
import com.mumu.game.ui.state.CurrentPlayerUiState
import com.mumu.game.ui.state.RoomConfigUiState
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
    onTotalRoundsChange: (Int) -> Unit,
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
        Text(text = "当前操作玩家: ${uiState.currentPlayer.name.ifBlank { "未选择" }}")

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
                        if (uiState.currentPlayer.id == player.id) append(" 当前")
                    }
                )
            }
        }

        Button(
            onClick = { onReadyChange(!uiState.currentPlayer.isReady) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (uiState.currentPlayer.isReady) "取消准备" else "准备")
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

        RoomConfigSection(
            config = uiState.config,
            onAutoContinueChange = onAutoContinueChange,
            onTotalRoundsChange = onTotalRoundsChange,
        )

        uiState.lastMatchSummary?.let { summary ->
            Text(text = "上局结果: ${summary.finalResult?.name ?: "-"}")
            summary.rounds.forEach { round ->
                Text(text = "第 ${round.roundIndex} 回合: ${round.playerOneResult.name} / ${round.playerTwoResult.name}")
            }
        }
    }
}

@Composable
private fun RoomConfigSection(
    config: RoomConfigUiState,
    onAutoContinueChange: (Boolean) -> Unit,
    onTotalRoundsChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = "自动继续")
        Switch(
            checked = config.autoContinueEnabled,
            enabled = config.canEdit,
            onCheckedChange = onAutoContinueChange,
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = "局数: ${config.totalRounds}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = { onTotalRoundsChange((config.totalRounds - 1).coerceAtLeast(1)) },
                enabled = config.canEdit && config.totalRounds > 1,
            ) {
                Text(text = "-")
            }
            TextButton(
                onClick = { onTotalRoundsChange((config.totalRounds + 1).coerceAtMost(20)) },
                enabled = config.canEdit && config.totalRounds < 20,
            ) {
                Text(text = "+")
            }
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
                currentPlayer = CurrentPlayerUiState(
                    id = "1",
                    name = "Host",
                    isReady = true,
                ),
                config = RoomConfigUiState(
                    autoContinueEnabled = true,
                    totalRounds = 3,
                    canEdit = true,
                ),
                canStart = true,
                isCurrentUserHost = true,
            ),
            onBack = {},
            onPlayerSelected = {},
            onReadyChange = {},
            onStartMatchClick = {},
            onBindQrClick = {},
            onAutoContinueChange = {},
            onTotalRoundsChange = {},
        )
    }
}
