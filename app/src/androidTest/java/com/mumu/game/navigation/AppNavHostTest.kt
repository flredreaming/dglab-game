package com.mumu.game.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import com.mumu.game.data.local.LocalGameRepository
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.ui.theme.GameTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppNavHostTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startDestination_showsRandomGameCard() {
        setContent(
            localRepositoryFactory = { LocalGameRepository() },
            lanRepositoryFactory = { error("LAN repository should not be created") },
        )

        composeRule.onNodeWithText(GAME_DESCRIPTION).assertIsDisplayed()
    }

    @Test
    fun localCreate_usesLocalRepositoryAndNavigatesToRoom() {
        val localRepository = LocalGameRepository()
        setContent(
            localRepositoryFactory = { localRepository },
            lanRepositoryFactory = { error("LAN repository should not be created") },
        )

        openRoomEntry()
        composeRule.onNodeWithText(PLAYER_NAME_LABEL).performTextInput("Host")
        composeRule.onNodeWithText(CREATE_ROOM_LABEL).performClick()
        composeRule.onNodeWithText(LOCAL_ROOM_LABEL).performClick()

        composeRule.onNodeWithText(ROOM_ID_PREFIX, substring = true).assertIsDisplayed()
    }

    @Test
    fun localJoin_usesLocalRepositoryAndNavigatesToRoom() {
        runBlocking {
            val localRepository = LocalGameRepository()
            val createdRoom = localRepository.createRoom(gameId = "dice", playerName = "Host")
            setContent(
                localRepositoryFactory = { localRepository },
                lanRepositoryFactory = { error("LAN repository should not be created") },
            )

            openRoomEntry()
            composeRule.onNodeWithText(PLAYER_NAME_LABEL).performTextInput("Guest")
            composeRule.onNodeWithText(ROOM_ID_LABEL).performTextInput(createdRoom.roomId)
            composeRule.onNodeWithText(JOIN_ROOM_LABEL).performClick()
            composeRule.onNodeWithText(LOCAL_ROOM_LABEL).performClick()

            composeRule.onNodeWithText(createdRoom.roomId, substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun lanJoin_usesManualAddressFactoryAndNavigatesToRoom() {
        runBlocking {
            val localRepository = LocalGameRepository()
            val lanRepository = LocalGameRepository()
            val createdRoom = lanRepository.createRoom(gameId = "dice", playerName = "Host")
            var requestedAddress = ""
            setContent(
                localRepositoryFactory = { localRepository },
                lanRepositoryFactory = { address ->
                    requestedAddress = address
                    lanRepository
                },
            )

            openRoomEntry()
            composeRule.onNodeWithText(PLAYER_NAME_LABEL).performTextInput("Guest")
            composeRule.onNodeWithText(ROOM_ID_LABEL).performTextInput(createdRoom.roomId)
            composeRule.onNodeWithText(JOIN_ROOM_LABEL).performClick()
            composeRule.onNodeWithTag(SERVER_ADDRESS_TAG).performTextInput("192.168.0.8:8000")
            composeRule.onNodeWithText(LAN_JOIN_LABEL).performClick()

            composeRule.runOnIdle {
                assertEquals("192.168.0.8:8000", requestedAddress)
            }
            composeRule.onNodeWithText(createdRoom.roomId, substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun remotePlaceholderActions_showMessageAndKeepUserOnEntryScreen() {
        setContent(
            localRepositoryFactory = { LocalGameRepository() },
            lanRepositoryFactory = { error("LAN repository should not be created") },
        )

        openRoomEntry()
        composeRule.onNodeWithText(CREATE_ROOM_LABEL).performClick()
        composeRule.onNodeWithText(REMOTE_CREATE_LABEL).performClick()

        composeRule.onNodeWithText(REMOTE_PLACEHOLDER_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText(ENTRY_TITLE).assertIsDisplayed()

        composeRule.onNodeWithText(JOIN_ROOM_LABEL).performClick()
        composeRule.onNodeWithText(REMOTE_JOIN_LABEL).performClick()

        composeRule.onNodeWithText(REMOTE_PLACEHOLDER_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText(ENTRY_TITLE).assertIsDisplayed()
    }

    private fun setContent(
        localRepositoryFactory: () -> GameRepository,
        lanRepositoryFactory: (String) -> GameRepository,
    ) {
        composeRule.setContent {
            GameTheme {
                AppNavHost(
                    navController = rememberNavController(),
                    localRepositoryFactory = localRepositoryFactory,
                    lanRepositoryFactory = lanRepositoryFactory,
                )
            }
        }
    }

    private fun openRoomEntry() {
        composeRule.onNodeWithText(GAME_DESCRIPTION).performClick()
    }

    private companion object {
        const val GAME_DESCRIPTION = "Three quick random rounds for two local players."
        const val ENTRY_TITLE = "\u8fdb\u5165\u623f\u95f4"
        const val PLAYER_NAME_LABEL = "\u73a9\u5bb6\u540d\u79f0"
        const val ROOM_ID_LABEL = "\u623f\u95f4 ID"
        const val ROOM_ID_PREFIX = "\u623f\u95f4 ID:"
        const val CREATE_ROOM_LABEL = "\u521b\u5efa\u623f\u95f4"
        const val JOIN_ROOM_LABEL = "\u52a0\u5165\u623f\u95f4"
        const val LOCAL_ROOM_LABEL = "\u672c\u673a\u623f\u95f4"
        const val REMOTE_CREATE_LABEL = "\u8fdc\u7a0b\u8054\u673a"
        const val REMOTE_JOIN_LABEL = "\u8fdc\u7a0b\u623f\u95f4"
        const val LAN_JOIN_LABEL = "\u5c40\u57df\u7f51 IP \u627e\u623f\u95f4"
        const val SERVER_ADDRESS_TAG = "room_entry_server_address"
        const val REMOTE_PLACEHOLDER_MESSAGE = "\u8fdc\u7a0b\u623f\u95f4\u529f\u80fd\u6682\u672a\u5f00\u653e"
    }
}
