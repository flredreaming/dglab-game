package com.mumu.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.mumu.game.ui.theme.GameTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GameTheme {
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot() {
    Text(text = "Mini game collection")
}

@Preview(showBackground = true)
@Composable
fun AppRootPreview() {
    GameTheme {
        AppRoot()
    }
}
