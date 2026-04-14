package com.mumu.game.data.remote

import com.mumu.game.domain.model.GameDefinition
import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.MatchSession
import com.mumu.game.domain.model.Player
import com.mumu.game.domain.model.Room
import com.mumu.game.domain.model.RoomConfig
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.model.RoundResult
import com.mumu.game.domain.repository.GameRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RemoteGameRepository(
    private val api: RemoteApi,
    private val socketClient: RemoteRoomSocketClient,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : GameRepository {
    private val lock = Any()
    private val games = listOf(
        GameDefinition(
            id = "dice",
            name = "Dice",
            description = "Remote room mode",
        )
    )
    private val roomFlows = mutableMapOf<String, MutableStateFlow<Room>>()
    private val playerIdsByRoom = mutableMapOf<String, String>()
    private val observationJobs = mutableMapOf<String, Job>()

    override fun getGameList(): List<GameDefinition> = games

    override suspend fun createRoom(gameId: String, playerName: String): Room {
        val response = requireSuccess(
            api.createRoom(CreateRoomRequest(gameId = gameId, playerName = playerName))
        )
        cachePlayerId(roomId = response.roomId, playerId = response.playerId)
        return cacheRoom(response.room.toDomain())
    }

    override suspend fun joinRoom(roomId: String, playerName: String): Room {
        val response = requireSuccess(
            api.joinRoom(roomId = roomId, request = JoinRoomRequest(playerName = playerName))
        )
        cachePlayerId(roomId = response.roomId, playerId = response.playerId)
        return cacheRoom(response.room.toDomain())
    }

    override suspend fun getRoom(roomId: String): Room {
        synchronized(lock) {
            roomFlows[roomId]?.let { return it.value }
        }

        val room = requireSuccess(api.getRoom(roomId = roomId)).toDomain()
        return cacheRoom(room)
    }

    override fun observeRoom(roomId: String): Flow<Room> {
        val playerId = currentPlayerId(roomId) ?: error("Player not found: $roomId")
        val flow = getOrCreateRoomFlow(roomId)
        val shouldStartObservation = synchronized(lock) {
            observationJobs[roomId]?.isActive != true
        }

        if (shouldStartObservation) {
            val job = scope.launch {
                try {
                    socketClient.connect(roomId = roomId, playerId = playerId).collect { envelope ->
                        val room = requireSuccess(envelope).room.toDomain()
                        cacheRoom(room)
                    }
                } finally {
                    synchronized(lock) {
                        observationJobs.remove(roomId)
                    }
                }
            }
            synchronized(lock) {
                if (observationJobs[roomId]?.isActive == true) {
                    job.cancel()
                } else {
                    observationJobs[roomId] = job
                }
            }
        }

        return flow.asStateFlow()
    }

    override suspend fun setReady(roomId: String, playerId: String, isReady: Boolean): Room {
        return sendAndReturn(roomId = roomId, action = RoomSocketAction(type = "set_ready", isReady = isReady))
    }

    override suspend fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean): Room {
        val room = requireSuccess(
            api.updateRoomConfig(
                roomId = roomId,
                request = UpdateRoomConfigRequest(
                    playerId = playerId,
                    config = RemoteRoomConfigRequest(autoContinueEnabled = enabled),
                ),
            )
        ).toDomain()
        return cacheRoom(room)
    }

    override suspend fun setTotalRounds(roomId: String, playerId: String, totalRounds: Int): Room {
        val room = requireSuccess(
            api.updateRoomConfig(
                roomId = roomId,
                request = UpdateRoomConfigRequest(
                    playerId = playerId,
                    config = RemoteRoomConfigRequest(totalRounds = totalRounds),
                ),
            )
        ).toDomain()
        return cacheRoom(room)
    }

    override suspend fun setPlayerRollEnabled(roomId: String, playerId: String, enabled: Boolean): Room {
        val room = requireSuccess(
            api.updateRoomConfig(
                roomId = roomId,
                request = UpdateRoomConfigRequest(
                    playerId = playerId,
                    config = RemoteRoomConfigRequest(playerRollEnabled = enabled),
                ),
            )
        ).toDomain()
        return cacheRoom(room)
    }

    override suspend fun startMatch(roomId: String, playerId: String): Room {
        return sendAndReturn(roomId = roomId, action = RoomSocketAction(type = "start_match"))
    }

    override suspend fun roll(roomId: String, playerId: String): Room {
        return sendAndReturn(roomId = roomId, action = RoomSocketAction(type = "roll"))
    }

    override suspend fun confirmNextRound(roomId: String, playerId: String): Room {
        return sendAndReturn(roomId = roomId, action = RoomSocketAction(type = "confirm_next_round"))
    }

    override suspend fun playNextRound(roomId: String): Room {
        return sendAndReturn(roomId = roomId, action = RoomSocketAction(type = "play_next_round"))
    }

    override suspend fun finishMatch(roomId: String): Room = getRoom(roomId)

    override suspend fun resetRoomForNextMatch(roomId: String): Room = getRoom(roomId)

    override fun currentPlayerId(roomId: String): String? = synchronized(lock) {
        playerIdsByRoom[roomId]
    }

    private suspend fun sendAndReturn(roomId: String, action: RoomSocketAction): Room {
        val room = getRoom(roomId)
        socketClient.send(action)
        return room
    }

    private fun getOrCreateRoomFlow(roomId: String): MutableStateFlow<Room> {
        synchronized(lock) {
            roomFlows[roomId]?.let { return it }
        }

        throw IllegalStateException("Room not cached: $roomId")
    }

    private fun cachePlayerId(roomId: String, playerId: String) {
        synchronized(lock) {
            playerIdsByRoom[roomId] = playerId
        }
    }

    private fun cacheRoom(room: Room): Room {
        synchronized(lock) {
            val flow = roomFlows[room.roomId]
            if (flow == null) {
                roomFlows[room.roomId] = MutableStateFlow(room)
            } else {
                flow.value = room
            }
        }
        return room
    }

    private fun <T> requireSuccess(envelope: Envelope<T>): T {
        check(envelope.code == 200) { envelope.message }
        return requireNotNull(envelope.data) { envelope.message }
    }

    private fun RemoteRoom.toDomain(): Room {
        return Room(
            roomId = roomId,
            gameId = gameId,
            status = RoomStatus.valueOf(status),
            players = players.map { player ->
                Player(
                    id = player.playerId,
                    name = player.name,
                    isHost = player.isHost,
                    isReady = player.isReady,
                    continueConfirmed = player.continueConfirmed,
                    currentRoll = player.currentRoll,
                )
            },
            config = RoomConfig(
                autoContinueEnabled = config.autoContinueEnabled,
                totalRounds = config.totalRounds,
                playerRollEnabled = config.playerRollEnabled,
            ),
            currentMatchId = currentMatchId,
            currentMatch = currentMatch?.toDomain(),
            lastMatchSummary = lastMatchSummary?.toDomain(),
        )
    }

    private fun RemoteMatchSession.toDomain(): MatchSession {
        return MatchSession(
            matchId = matchId,
            roomId = roomId,
            currentRound = currentRound,
            totalRounds = totalRounds,
            rounds = rounds.map { round ->
                RoundResult(
                    roundIndex = round.roundIndex,
                    playerOneValue = round.playerOneValue,
                    playerTwoValue = round.playerTwoValue,
                    playerOneResult = GameOutcome.valueOf(round.playerOneResult),
                    playerTwoResult = GameOutcome.valueOf(round.playerTwoResult),
                )
            },
            status = RoomStatus.valueOf(status),
            finalResult = finalResult?.let(GameOutcome::valueOf),
        )
    }
}
