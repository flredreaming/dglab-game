package com.mumu.game.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.mumu.game.data.local.LocalGameRepository
import com.mumu.game.data.local.LocalQrActionController
import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.Player
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.domain.repository.QrActionController
import com.mumu.game.ui.screen.BindQrScreen
import com.mumu.game.ui.screen.GameSelectScreen
import com.mumu.game.ui.screen.MatchScreen
import com.mumu.game.ui.screen.RoomEntryScreen
import com.mumu.game.ui.screen.RoomScreen
import com.mumu.game.ui.screen.RoundConfirmScreen
import com.mumu.game.ui.state.MatchUiState
import com.mumu.game.ui.state.RoomUiState
import com.mumu.game.ui.viewmodel.GameSelectViewModel
import com.mumu.game.ui.viewmodel.RoomEntryViewModel

@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    repository: GameRepository? = null,
    qrActionController: QrActionController? = null,
) {
    val gameRepository = remember(repository) { repository ?: LocalGameRepository() }
    val qrController = remember(qrActionController) { qrActionController ?: LocalQrActionController() }
    val gameSelectViewModel = remember(gameRepository) { GameSelectViewModel(gameRepository) }
    val roomEntryViewModel = remember { RoomEntryViewModel() }
    val gameSelectState by gameSelectViewModel.uiState.collectAsStateWithLifecycle()
    val roomEntryState by roomEntryViewModel.uiState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = GameSelectDestination,
        modifier = modifier,
    ) {
        composable<GameSelectDestination> {
            GameSelectScreen(
                uiState = gameSelectState,
                onGameSelected = { gameId ->
                    roomEntryViewModel.setGame(gameId)
                    navController.navigate(RoomEntryDestination(gameId = gameId))
                },
            )
        }

        composable<RoomEntryDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<RoomEntryDestination>()

            LaunchedEffect(destination.gameId) {
                roomEntryViewModel.setGame(destination.gameId)
            }

            RoomEntryScreen(
                uiState = roomEntryState.copy(gameId = destination.gameId),
                onBack = navController::popBackStack,
                onPlayerNameChange = roomEntryViewModel::setPlayerName,
                onRoomIdInputChange = roomEntryViewModel::setRoomIdInput,
                onCreateRoomClick = {
                    navController.navigate(RoomDestination(roomId = DEFAULT_ROOM_ID))
                },
                onJoinRoomClick = {
                    navController.navigate(
                        RoomDestination(roomId = roomEntryState.roomIdInput.ifBlank { DEFAULT_ROOM_ID })
                    )
                },
            )
        }

        composable<RoomDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<RoomDestination>()
            val gameName = gameSelectState.games
                .firstOrNull { it.id == roomEntryState.gameId }
                ?.name
                .orEmpty()

            RoomScreen(
                uiState = RoomUiState(
                    roomId = destination.roomId,
                    gameId = roomEntryState.gameId,
                    gameName = gameName,
                    status = RoomStatus.READY,
                    players = previewPlayers(),
                    autoContinueEnabled = true,
                    canStart = true,
                    isCurrentUserHost = true,
                ),
                onBack = navController::popBackStack,
                onReadyChange = {},
                onStartMatchClick = {
                    navController.navigate(MatchDestination(roomId = destination.roomId))
                },
                onBindQrClick = {
                    navController.navigate(BindQrDestination(roomId = destination.roomId))
                },
                onAutoContinueChange = {},
            )
        }

        composable<MatchDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<MatchDestination>()

            MatchScreen(
                uiState = MatchUiState(
                    roomId = destination.roomId,
                    matchId = DEFAULT_MATCH_ID,
                    status = RoomStatus.PLAYING,
                    currentRound = 1,
                    totalRounds = 3,
                    autoContinueEnabled = true,
                ),
                onBack = navController::popBackStack,
                onPlayRoundClick = {
                    navController.navigate(RoundConfirmDestination(roomId = destination.roomId))
                },
                onResetMatchClick = {
                    navController.popBackStack(RoomDestination(destination.roomId), inclusive = false)
                },
            )
        }

        composable<RoundConfirmDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<RoundConfirmDestination>()

            RoundConfirmScreen(
                uiState = RoomUiState(
                    roomId = destination.roomId,
                    status = RoomStatus.ROUND_CONFIRMING,
                    players = previewPlayers(),
                    autoContinueEnabled = true,
                ),
                onBack = navController::popBackStack,
                onContinueClick = {
                    navController.navigate(MatchDestination(roomId = destination.roomId)) {
                        popUpTo<RoundConfirmDestination> {
                            inclusive = true
                        }
                    }
                },
                onAutoContinueChange = {},
            )
        }

        composable<BindQrDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<BindQrDestination>()

            BindQrScreen(
                roomId = destination.roomId,
                onBack = navController::popBackStack,
                onBindClick = {
                    qrController.dispatchMatchResult(destination.roomId, GameOutcome.WIN)
                },
            )
        }
    }
}

private const val DEFAULT_ROOM_ID = "ROOM"
private const val DEFAULT_MATCH_ID = "MATCH"

private fun previewPlayers(): List<Player> {
    return listOf(
        Player(id = "P1", name = "Host", isHost = true, isReady = true),
        Player(id = "P2", name = "Guest", isHost = false, isReady = true),
    )
}
