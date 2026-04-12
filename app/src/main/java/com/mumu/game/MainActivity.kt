package com.mumu.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.compose.rememberNavController
import com.mumu.game.navigation.AppNavHost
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
    val navController = rememberNavController()
    AppNavHost(navController = navController)
}

@Preview(showBackground = true)
@Composable
fun AppRootPreview() {
    GameTheme {
        AppRoot()
    }
}
