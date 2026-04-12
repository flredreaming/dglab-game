package com.mumu.game.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mumu.game.domain.model.GameDefinition
import com.mumu.game.ui.state.GameSelectUiState
import com.mumu.game.ui.theme.GameTheme

@Composable
fun GameSelectScreen(
    uiState: GameSelectUiState,
    onGameSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "小游戏集合", style = MaterialTheme.typography.headlineSmall)

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(uiState.games, key = { it.id }) { game ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onGameSelected(game.id) }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(text = game.name, style = MaterialTheme.typography.titleMedium)
                        Text(text = game.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GameSelectScreenPreview() {
    GameTheme {
        GameSelectScreen(
            uiState = GameSelectUiState(
                games = listOf(
                    GameDefinition(
                        id = "dice",
                        name = "随机比大小",
                        description = "Three quick random rounds for two local players.",
                    )
                )
            ),
            onGameSelected = {},
        )
    }
}
