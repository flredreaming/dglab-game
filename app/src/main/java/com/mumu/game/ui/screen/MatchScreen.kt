package com.mumu.game.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.ui.state.MatchConfigUiState
import com.mumu.game.ui.state.MatchProgressUiState
import com.mumu.game.ui.state.MatchUiState
import com.mumu.game.ui.theme.GameTheme

@Composable
fun MatchScreen(
    uiState: MatchUiState,
    onBack: () -> Unit,
    onPlayRoundClick: () -> Unit,
    onResetMatchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = uiState.progress

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(text = "返回")
        }

        Text(text = "对局", style = MaterialTheme.typography.headlineSmall)
        Text(text = "房间 ID: ${uiState.roomId}")
        Text(text = "第 ${progress.currentRound} / ${progress.totalRounds} 回合")
        Text(text = "状态: ${uiState.status.name}")

        if (progress.rounds.isEmpty()) {
            Text(text = "等待回合开始")
        } else {
            progress.rounds.forEach { round ->
                Text(text = "第 ${round.roundIndex} 回合: ${round.playerOneResult.name} / ${round.playerTwoResult.name}")
            }
        }

        Button(
            onClick = onPlayRoundClick,
            enabled = uiState.status == RoomStatus.PLAYING && progress.currentRound < progress.totalRounds,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "进行下一回合")
        }

        if (uiState.status == RoomStatus.FINISHED) {
            Button(onClick = onResetMatchClick, modifier = Modifier.fillMaxWidth()) {
                Text(text = "再来一局")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MatchScreenPreview() {
    GameTheme {
        MatchScreen(
            uiState = MatchUiState(
                roomId = "ABCD",
                matchId = "MATCH",
                status = RoomStatus.PLAYING,
                progress = MatchProgressUiState(
                    currentRound = 1,
                    totalRounds = 3,
                ),
                config = MatchConfigUiState(
                    autoContinueEnabled = true,
                ),
            ),
            onBack = {},
            onPlayRoundClick = {},
            onResetMatchClick = {},
        )
    }
}
