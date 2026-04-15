package com.mumu.game.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.mumu.game.data.local.LocalGameRepository
import com.mumu.game.data.local.LocalQrActionController
import com.mumu.game.data.remote.RemoteRepositoryFactory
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
import kotlinx.coroutines.launch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState

@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    localRepositoryFactory: () -> GameRepository = { LocalGameRepository() },
    lanRepositoryFactory: (String) -> GameRepository = { serverAddress ->
        RemoteRepositoryFactory.create(serverAddress)
    },
    qrActionController: QrActionController? = null,
) {
    val localRepository = remember(localRepositoryFactory) { localRepositoryFactory() }
    val qrController = remember(qrActionController) { qrActionController ?: LocalQrActionController() }
    val gameSelectViewModel = remember(localRepository) { GameSelectViewModel(localRepository) }
    val roomEntryViewModel = remember { RoomEntryViewModel() }
    var activeRepository by remember(localRepository) { mutableStateOf<GameRepository>(localRepository) }
    var roomViewModel by remember(localRepository) { mutableStateOf(RoomViewModel(localRepository)) }
    var matchViewModel by remember(localRepository) { mutableStateOf(MatchViewModel(localRepository)) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val gameSelectState by gameSelectViewModel.uiState.collectAsStateWithLifecycle()
    val roomEntryState by roomEntryViewModel.uiState.collectAsStateWithLifecycle()
    val roomState by roomViewModel.uiState.collectAsStateWithLifecycle()
    val matchState by matchViewModel.uiState.collectAsStateWithLifecycle()
    var dispatchedMatchId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastNavigatedRoomId by rememberSaveable { mutableStateOf<String?>(null) }

    fun resetRepository(repository: GameRepository) {
        activeRepository = repository
        roomViewModel = RoomViewModel(repository)
        matchViewModel = MatchViewModel(repository)
        dispatchedMatchId = null
        lastNavigatedRoomId = null
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = modifier,
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = GameSelectDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable<GameSelectDestination> {
                GameSelectScreen(
                    uiState = gameSelectState,
                    onGameSelected = { gameId ->
                        roomEntryViewModel.setGame(gameId)
                        roomEntryViewModel.dismissDialogs()
                        navController.navigate(RoomEntryDestination(gameId = gameId))
                    },
                )
            }

            composable<RoomEntryDestination> { backStackEntry ->
                val destination = backStackEntry.toRoute<RoomEntryDestination>()

                LaunchedEffect(destination.gameId) {
                    roomEntryViewModel.setGame(destination.gameId)
                }

                LaunchedEffect(roomState.roomId) {
                    if (roomState.roomId.isNotBlank() && roomState.roomId != lastNavigatedRoomId) {
                        lastNavigatedRoomId = roomState.roomId
                        navController.navigate(RoomDestination(roomId = roomState.roomId))
                    }
                }

                RoomEntryScreen(
                    uiState = roomEntryState.copy(gameId = destination.gameId),
                    onBack = navController::popBackStack,
                    onPlayerNameChange = roomEntryViewModel::setPlayerName,
                    onRoomIdInputChange = roomEntryViewModel::setRoomIdInput,
                    onCreateRoomClick = {
                        resetRepository(localRepository)
                        roomViewModel.createRoom(
                            gameId = destination.gameId,
                            playerName = roomEntryState.playerName.ifBlank { DEFAULT_HOST_NAME },
                        )
                    },
                    onJoinRoomClick = {
                        resetRepository(localRepository)
                        roomViewModel.joinRoom(
                            roomId = roomEntryState.roomIdInput.trim().uppercase(),
                            playerName = roomEntryState.playerName.ifBlank { DEFAULT_GUEST_NAME },
                        )
                    },
                    onShowCreateModeDialog = roomEntryViewModel::showCreateModeDialog,
                    onShowJoinModeDialog = roomEntryViewModel::showJoinModeDialog,
                    onDismissDialogs = roomEntryViewModel::dismissDialogs,
                    onServerAddressChange = roomEntryViewModel::setServerAddressInput,
                    onRemoteCreateRoomClick = {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(REMOTE_PLACEHOLDER_MESSAGE)
                        }
                    },
                    onRemoteJoinRoomClick = {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(REMOTE_PLACEHOLDER_MESSAGE)
                        }
                    },
                    onLanJoinRoomClick = { serverAddress ->
                        resetRepository(lanRepositoryFactory(serverAddress))
                        roomViewModel.joinRoom(
                            roomId = roomEntryState.roomIdInput.trim().uppercase(),
                            playerName = roomEntryState.playerName.ifBlank { DEFAULT_GUEST_NAME },
                        )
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
                    onTotalRoundsChange = roomViewModel::setTotalRounds,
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
                            val summary = activeRepository.getRoom(destination.roomId).lastMatchSummary ?: return@LaunchedEffect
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
                            val summary = activeRepository.getRoom(destination.roomId).lastMatchSummary ?: return@LaunchedEffect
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
}

private const val DEFAULT_HOST_NAME = "Host"
private const val DEFAULT_GUEST_NAME = "Guest"
private const val REMOTE_PLACEHOLDER_MESSAGE = "\u8fdc\u7a0b\u623f\u95f4\u529f\u80fd\u6682\u672a\u5f00\u653e"
