package com.mumu.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launcherFlow_showsRoomEntryConnectionDialogs() {
        composeRule.onNodeWithText(GAME_DESCRIPTION).assertIsDisplayed()

        composeRule.onNodeWithText(GAME_DESCRIPTION).performClick()
        composeRule.onNodeWithText(ENTRY_TITLE).assertIsDisplayed()
        composeRule.onNodeWithText(CREATE_ROOM_LABEL).performClick()
        composeRule.onNodeWithText(LOCAL_ROOM_LABEL).assertIsDisplayed()
        composeRule.onNodeWithText(REMOTE_CREATE_LABEL).assertIsDisplayed()
        composeRule.onNodeWithText(CANCEL_LABEL).performClick()

        composeRule.onNodeWithText(PLAYER_NAME_LABEL).performTextInput("Guest")
        composeRule.onNodeWithText(ROOM_ID_LABEL).performTextInput("ABCD")
        composeRule.onNodeWithText(JOIN_ROOM_LABEL).performClick()
        composeRule.onNodeWithText(LOCAL_ROOM_LABEL).assertIsDisplayed()
        composeRule.onNodeWithText(REMOTE_JOIN_LABEL).assertIsDisplayed()
        composeRule.onNodeWithText(LAN_JOIN_LABEL).assertIsDisplayed()
        composeRule.onNodeWithTag(SERVER_ADDRESS_TAG).assertIsDisplayed()
    }

    private companion object {
        const val GAME_DESCRIPTION = "Three quick random rounds for two local players."
        const val ENTRY_TITLE = "\u8fdb\u5165\u623f\u95f4"
        const val PLAYER_NAME_LABEL = "\u73a9\u5bb6\u540d\u79f0"
        const val ROOM_ID_LABEL = "\u623f\u95f4 ID"
        const val CREATE_ROOM_LABEL = "\u521b\u5efa\u623f\u95f4"
        const val JOIN_ROOM_LABEL = "\u52a0\u5165\u623f\u95f4"
        const val LOCAL_ROOM_LABEL = "\u672c\u673a\u623f\u95f4"
        const val REMOTE_CREATE_LABEL = "\u8fdc\u7a0b\u8054\u673a"
        const val REMOTE_JOIN_LABEL = "\u8fdc\u7a0b\u623f\u95f4"
        const val LAN_JOIN_LABEL = "\u5c40\u57df\u7f51 IP \u627e\u623f\u95f4"
        const val CANCEL_LABEL = "\u53d6\u6d88"
        const val SERVER_ADDRESS_TAG = "room_entry_server_address"
    }
}
