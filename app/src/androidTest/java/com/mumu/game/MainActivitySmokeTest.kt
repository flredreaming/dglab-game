package com.mumu.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launcherFlow_showsHomeRoomAndRoundConfirmStates() {
        composeRule.onNodeWithText("随机比大小").assertIsDisplayed()

        composeRule.onNodeWithText("随机比大小").performClick()
        composeRule.onNodeWithText("玩家名称").performTextInput("Host")
        composeRule.onNodeWithText("创建房间").performClick()

        composeRule.onNodeWithText("房间 ID:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("开始游戏").assertIsDisplayed()
        val roomId = composeRule.onNodeWithText("房间 ID:", substring = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString(separator = "") { it.text }
            .substringAfter(":")
            .trim()

        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("玩家名称").performTextInput("Guest")
        composeRule.onNodeWithText("房间 ID").performTextInput(roomId)
        composeRule.onNodeWithText("加入房间").performClick()

        composeRule.onNodeWithText("准备").performClick()
        composeRule.onNodeWithText("Host").performClick()
        composeRule.onNodeWithText("准备").performClick()
        composeRule.onNodeWithText("开始游戏").performClick()
        composeRule.onNodeWithText("进行下一回合").performClick()

        composeRule.onNodeWithText("继续").assertIsDisplayed()
        composeRule.onNodeWithText("自动继续").assertIsDisplayed()
    }
}
