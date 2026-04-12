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
import com.mumu.game.ui.theme.GameTheme

@Composable
fun BindQrScreen(
    roomId: String,
    onBack: () -> Unit,
    onBindClick: () -> Unit,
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

        Text(text = "绑定二维码", style = MaterialTheme.typography.headlineSmall)
        Text(text = "房间 ID: $roomId")

        Button(onClick = onBindClick, modifier = Modifier.fillMaxWidth()) {
            Text(text = "发送测试结果")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BindQrScreenPreview() {
    GameTheme {
        BindQrScreen(
            roomId = "ABCD",
            onBack = {},
            onBindClick = {},
        )
    }
}
