package com.mumu.game.ui.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mumu.game.ui.state.RoomEntryUiState
import com.mumu.game.ui.theme.GameTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RoomEntryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun createButton_showsCreateModeDialog() {
        setScreen()

        composeRule.onNodeWithText(CREATE_ROOM).performClick()

        composeRule.onNodeWithText(CREATE_DIALOG_TITLE).assertIsDisplayed()
        composeRule.onNodeWithText(LOCAL_ROOM).assertIsDisplayed()
        composeRule.onNodeWithText(REMOTE_CREATE_PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun createDialog_actionsInvokeCallbacksAndDismissDialog() {
        var localCreateClicks = 0
        var remoteCreateClicks = 0
        setScreen(
            initialUiState = RoomEntryUiState(gameId = "dice"),
            onCreateRoomClick = { localCreateClicks += 1 },
            onRemoteCreateRoomClick = { remoteCreateClicks += 1 },
        )

        composeRule.onNodeWithText(CREATE_ROOM).performClick()
        composeRule.onNodeWithText(LOCAL_ROOM).performClick()

        composeRule.onAllNodesWithText(CREATE_DIALOG_TITLE).assertCountEquals(0)
        composeRule.runOnIdle {
            assertEquals(1, localCreateClicks)
            assertEquals(0, remoteCreateClicks)
        }

        composeRule.onNodeWithText(CREATE_ROOM).performClick()
        composeRule.onNodeWithText(REMOTE_CREATE_PLACEHOLDER).performClick()

        composeRule.onAllNodesWithText(CREATE_DIALOG_TITLE).assertCountEquals(0)
        composeRule.runOnIdle {
            assertEquals(1, localCreateClicks)
            assertEquals(1, remoteCreateClicks)
        }
    }

    @Test
    fun joinButton_showsJoinModeDialogWithLanAddressInput() {
        setScreen(initialUiState = RoomEntryUiState(gameId = "dice", roomIdInput = "ABCD"))

        composeRule.onNodeWithText(JOIN_ROOM).performClick()

        composeRule.onNodeWithText(JOIN_DIALOG_TITLE).assertIsDisplayed()
        composeRule.onNodeWithText(LOCAL_ROOM).assertIsDisplayed()
        composeRule.onNodeWithText(REMOTE_JOIN_PLACEHOLDER).assertIsDisplayed()
        composeRule.onNodeWithText(LAN_JOIN).assertIsDisplayed()
        composeRule.onNodeWithTag(SERVER_ADDRESS_TAG).assertIsDisplayed()
    }

    @Test
    fun joinDialog_actionsInvokeCallbacksAndLanJoinUsesTypedAddress() {
        var localJoinClicks = 0
        var remoteJoinClicks = 0
        var lastServerAddress = ""
        var lanJoinAddress = ""
        setScreen(
            initialUiState = RoomEntryUiState(gameId = "dice", roomIdInput = "ABCD"),
            onJoinRoomClick = { localJoinClicks += 1 },
            onRemoteJoinRoomClick = { remoteJoinClicks += 1 },
            onServerAddressChange = { lastServerAddress = it },
            onLanJoinRoomClick = { lanJoinAddress = it },
        )

        composeRule.onNodeWithText(JOIN_ROOM).performClick()
        composeRule.onNodeWithTag(SERVER_ADDRESS_TAG).performTextInput("192.168.0.8:8000")
        composeRule.onNodeWithText(LAN_JOIN).performClick()

        composeRule.onAllNodesWithText(JOIN_DIALOG_TITLE).assertCountEquals(0)
        composeRule.runOnIdle {
            assertEquals("192.168.0.8:8000", lastServerAddress)
            assertEquals("192.168.0.8:8000", lanJoinAddress)
            assertEquals(0, localJoinClicks)
            assertEquals(0, remoteJoinClicks)
        }

        composeRule.onNodeWithText(JOIN_ROOM).performClick()
        composeRule.onNodeWithText(LOCAL_ROOM).performClick()

        composeRule.onNodeWithText(JOIN_ROOM).performClick()
        composeRule.onNodeWithText(REMOTE_JOIN_PLACEHOLDER).performClick()

        composeRule.runOnIdle {
            assertEquals(1, localJoinClicks)
            assertEquals(1, remoteJoinClicks)
        }
    }

    private fun setScreen(
        initialUiState: RoomEntryUiState = RoomEntryUiState(gameId = "dice"),
        onCreateRoomClick: () -> Unit = {},
        onJoinRoomClick: () -> Unit = {},
        onRemoteCreateRoomClick: () -> Unit = {},
        onRemoteJoinRoomClick: () -> Unit = {},
        onServerAddressChange: (String) -> Unit = {},
        onLanJoinRoomClick: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            var uiState by mutableStateOf(initialUiState)

            GameTheme {
                RoomEntryScreen(
                    uiState = uiState,
                    onBack = {},
                    onPlayerNameChange = { uiState = uiState.copy(playerName = it) },
                    onRoomIdInputChange = { uiState = uiState.copy(roomIdInput = it) },
                    onCreateRoomClick = onCreateRoomClick,
                    onJoinRoomClick = onJoinRoomClick,
                    onShowCreateModeDialog = {
                        uiState = uiState.copy(
                            isCreateModeDialogVisible = true,
                            isJoinModeDialogVisible = false,
                        )
                    },
                    onShowJoinModeDialog = {
                        uiState = uiState.copy(
                            isCreateModeDialogVisible = false,
                            isJoinModeDialogVisible = true,
                        )
                    },
                    onDismissDialogs = {
                        uiState = uiState.copy(
                            isCreateModeDialogVisible = false,
                            isJoinModeDialogVisible = false,
                        )
                    },
                    onServerAddressChange = {
                        uiState = uiState.copy(serverAddressInput = it)
                        onServerAddressChange(it)
                    },
                    onRemoteCreateRoomClick = onRemoteCreateRoomClick,
                    onRemoteJoinRoomClick = onRemoteJoinRoomClick,
                    onLanJoinRoomClick = onLanJoinRoomClick,
                )
            }
        }
    }

    private companion object {
        const val CREATE_ROOM = "\u521b\u5efa\u623f\u95f4"
        const val JOIN_ROOM = "\u52a0\u5165\u623f\u95f4"
        const val CREATE_DIALOG_TITLE = "\u9009\u62e9\u521b\u5efa\u65b9\u5f0f"
        const val JOIN_DIALOG_TITLE = "\u9009\u62e9\u52a0\u5165\u65b9\u5f0f"
        const val LOCAL_ROOM = "\u672c\u673a\u623f\u95f4"
        const val REMOTE_CREATE_PLACEHOLDER = "\u8fdc\u7a0b\u8054\u673a"
        const val REMOTE_JOIN_PLACEHOLDER = "\u8fdc\u7a0b\u623f\u95f4"
        const val LAN_JOIN = "\u5c40\u57df\u7f51 IP \u627e\u623f\u95f4"
        const val SERVER_ADDRESS_TAG = "room_entry_server_address"
    }
}
