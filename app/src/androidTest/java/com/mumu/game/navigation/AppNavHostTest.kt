package com.mumu.game.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.rememberNavController
import com.mumu.game.ui.theme.GameTheme
import org.junit.Rule
import org.junit.Test

class AppNavHostTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startDestination_showsRandomGameCard() {
        composeRule.setContent {
            GameTheme {
                AppNavHost(navController = rememberNavController())
            }
        }

        composeRule.onNodeWithText("随机比大小").assertIsDisplayed()
    }
}
