package com.mumu.game.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.mumu.game.data.local.LocalGameRepository
import com.mumu.game.data.local.LocalQrActionController
import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.repository.GameRepository
import com.mumu.game.domain.repository.QrActionController
import com.mumu.game.ui.screen.BindQrScreen
import com.mumu.game.ui.screen.GameSelectScreen
import com.mumu.game.ui.screen.MatchScreen
import com.mumu.game.ui.screen.RoomEntryScreen
import com.mumu.game.ui.screen.RoomScreen
import com.mumu.game.ui.screen.RoundConfirmScreen
import com.mumu.game.ui.viewmodel.GameSelectViewModel
import com.mumu.game.ui.viewmodel.MatchViewModel
import com.mumu.game.ui.viewmodel.RoomEntryViewModel
import com.mumu.game.ui.viewmodel.RoomViewModel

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
    val roomViewModel = remember(gameRepository) { RoomViewModel(gameRepository) }
    val matchViewModel = remember(gameRepository) { MatchViewModel(gameRepository) }
    val gameSelectState by gameSelectViewModel.uiState.collectAsStateWithLifecycle()
    val roomEntryState by roomEntryViewModel.uiState.collectAsStateWithLifecycle()
    val roomState by roomViewModel.uiState.collectAsStateWithLifecycle()
    val matchState by matchViewModel.uiState.collectAsStateWithLifecycle()
    var dispatchedMatchId by rememberSaveable { mutableStateOf<String?>(null) }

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
                    val previousRoomId = roomViewModel.uiState.value.roomId
                    roomViewModel.createRoom(
                        gameId = destination.gameId,
                        playerName = roomEntryState.playerName.ifBlank { "Host" },
                    )
                    val roomId = roomViewModel.uiState.value.roomId
                    if (roomId.isNotBlank() && roomId != previousRoomId) {
                        navController.navigate(RoomDestination(roomId = roomId))
                    }
                },
                onJoinRoomClick = {
                    val requestedRoomId = roomEntryState.roomIdInput.trim().uppercase()
                    roomViewModel.joinRoom(
                        roomId = requestedRoomId,
                        playerName = roomEntryState.playerName.ifBlank { "Guest" },
                    )
                    val roomId = roomViewModel.uiState.value.roomId
                    if (roomId.isNotBlank() && roomId == requestedRoomId) {
                        navController.navigate(RoomDestination(roomId = roomId))
                    }
                },
            )
        }

        composable<RoomDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<RoomDestination>()

            LaunchedEffect(destination.roomId, roomState.status, roomState.currentMatchId) {
                if (roomState.roomId == destination.roomId && roomState.status == RoomStatus.PLAYING && roomState.currentMatchId != null) {
                    matchViewModel.bindRoom(destination.roomId)
                    navController.navigate(MatchDestination(roomId = destination.roomId)) {
                        launchSingleTop = true
                    }
                }
            }

            RoomScreen(
                uiState = roomState,
                onBack = navController::popBackStack,
                onPlayerSelected = roomViewModel::selectPlayer,
                onReadyChange = roomViewModel::setReady,
                onStartMatchClick = roomViewModel::startMatch,
                onBindQrClick = {
                    navController.navigate(BindQrDestination(roomId = destination.roomId))
                },
                onAutoContinueChange = roomViewModel::toggleAutoContinue,
            )
        }

        composable<MatchDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<MatchDestination>()

            LaunchedEffect(destination.roomId) {
                matchViewModel.bindRoom(destination.roomId)
            }

            LaunchedEffect(destination.roomId, matchState.status, roomState.lastMatchSummary?.matchId) {
                if (matchState.roomId != destination.roomId) {
                    return@LaunchedEffect
                }
                when (matchState.status) {
                    RoomStatus.ROUND_CONFIRMING -> {
                        navController.navigate(RoundConfirmDestination(roomId = destination.roomId)) {
                            launchSingleTop = true
                        }
                    }
                    RoomStatus.FINISHED -> {
                        val summary = gameRepository.getRoom(destination.roomId).lastMatchSummary ?: return@LaunchedEffect
                        val finalResult = summary.finalResult ?: return@LaunchedEffect
                        if (dispatchedMatchId != summary.matchId) {
                            qrController.dispatchMatchResult(destination.roomId, finalResult)
                            dispatchedMatchId = summary.matchId
                        }
                        roomViewModel.resetForNextMatch()
                        navController.navigate(RoomDestination(roomId = destination.roomId)) {
                            popUpTo<RoomDestination> { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                    else -> Unit
                }
            }

            MatchScreen(
                uiState = matchState,
                onBack = navController::popBackStack,
                onPlayRoundClick = matchViewModel::playNextRound,
                onResetMatchClick = roomViewModel::resetForNextMatch,
            )
        }

        composable<RoundConfirmDestination> { backStackEntry ->
            val destination = backStackEntry.toRoute<RoundConfirmDestination>()

            LaunchedEffect(destination.roomId, roomState.status, roomState.lastMatchSummary?.matchId) {
                if (roomState.roomId != destination.roomId) {
                    return@LaunchedEffect
                }
                when (roomState.status) {
                    RoomStatus.PLAYING -> {
                        matchViewModel.bindRoom(destination.roomId)
                        navController.navigate(MatchDestination(roomId = destination.roomId)) {
                            popUpTo<RoundConfirmDestination> {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                    RoomStatus.FINISHED -> {
                        val summary = gameRepository.getRoom(destination.roomId).lastMatchSummary ?: return@LaunchedEffect
                        val finalResult = summary.finalResult ?: return@LaunchedEffect
                        if (dispatchedMatchId != summary.matchId) {
                            qrController.dispatchMatchResult(destination.roomId, finalResult)
                            dispatchedMatchId = summary.matchId
                        }
                        roomViewModel.resetForNextMatch()
                        navController.navigate(RoomDestination(roomId = destination.roomId)) {
                            popUpTo<RoundConfirmDestination> {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                    RoomStatus.READY, RoomStatus.WAITING -> {
                        navController.navigate(RoomDestination(roomId = destination.roomId)) {
                            popUpTo<RoundConfirmDestination> {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                    else -> Unit
                }
            }

            RoundConfirmScreen(
                uiState = roomState,
                onBack = navController::popBackStack,
                onPlayerSelected = roomViewModel::selectPlayer,
                onContinueClick = roomViewModel::confirmNextRound,
                onAutoContinueChange = roomViewModel::toggleAutoContinue,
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
