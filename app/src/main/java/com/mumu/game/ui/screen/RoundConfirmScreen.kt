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
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.ui.state.CurrentPlayerUiState
import com.mumu.game.ui.state.RoomConfigUiState
import com.mumu.game.ui.state.RoomUiState
import com.mumu.game.ui.theme.GameTheme

@Composable
fun RoundConfirmScreen(
    uiState: RoomUiState,
    onBack: () -> Unit,
    onPlayerSelected: (String) -> Unit,
    onContinueClick: () -> Unit,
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

        Text(text = "回合确认", style = MaterialTheme.typography.headlineSmall)
        Text(text = "房间 ID: ${uiState.roomId}")
        Text(text = "状态: ${uiState.status.name}")
        Text(text = "当前操作玩家: ${uiState.currentPlayer.name.ifBlank { "未选择" }}")

        uiState.currentMatch?.rounds?.lastOrNull()?.let { round ->
            Text(text = "第 ${round.roundIndex} 回合结果")
            Text(text = "玩家 1: ${round.playerOneValue} (${round.playerOneResult.name})")
            Text(text = "玩家 2: ${round.playerTwoValue} (${round.playerTwoResult.name})")
        }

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
                        append(if (player.continueConfirmed) "已确认" else "等待确认")
                        if (uiState.currentPlayer.id == player.id) append(" 当前")
                    }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "自动继续")
            Switch(
                checked = uiState.config.autoContinueEnabled,
                enabled = uiState.config.canEdit,
                onCheckedChange = onAutoContinueChange,
            )
        }

        uiState.autoContinueSecondsRemaining?.let { secondsRemaining ->
            Text(text = "自动继续倒计时: $secondsRemaining 秒")
        }

        Button(onClick = onContinueClick, modifier = Modifier.fillMaxWidth()) {
            val isFinalRound = uiState.currentMatch?.let { it.currentRound >= it.totalRounds } == true
            Text(text = if (isFinalRound) "确认结果" else "继续")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RoundConfirmScreenPreview() {
    GameTheme {
        RoundConfirmScreen(
            uiState = RoomUiState(
                roomId = "ABCD",
                status = RoomStatus.ROUND_CONFIRMING,
                players = listOf(
                    Player(id = "1", name = "Host", isHost = true, continueConfirmed = true),
                    Player(id = "2", name = "Guest", isHost = false, continueConfirmed = false),
                ),
                currentPlayer = CurrentPlayerUiState(
                    id = "1",
                    name = "Host",
                ),
                config = RoomConfigUiState(
                    autoContinueEnabled = true,
                    totalRounds = 3,
                ),
            ),
            onBack = {},
            onPlayerSelected = {},
            onContinueClick = {},
            onAutoContinueChange = {},
        )
    }
}
