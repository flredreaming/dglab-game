package com.mumu.game.data.local

import com.mumu.game.domain.model.GameDefinition
import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.MatchSession
import com.mumu.game.domain.model.Player
import com.mumu.game.domain.model.Room
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.model.RoundResult
import com.mumu.game.domain.repository.GameRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

class LocalGameRepository(
    private val random: Random = Random.Default,
) : GameRepository {
    private val lock = Any()
    private val rooms = mutableMapOf<String, Room>()
    private val roomFlows = mutableMapOf<String, MutableStateFlow<Room>>()
    private val matches = mutableMapOf<String, MatchState>()
    private val games = listOf(
        GameDefinition(
            id = "dice",
            name = "随机比大小",
            description = "Three quick random rounds for two local players.",
        )
    )

    override fun getGameList(): List<GameDefinition> = games

    override fun createRoom(gameId: String, playerName: String): Room = synchronized(lock) {
        require(games.any { it.id == gameId }) { "Unknown game: $gameId" }

        var roomId: String
        do {
            roomId = buildToken(length = 4)
        } while (rooms.containsKey(roomId))

        val room = Room(
            roomId = roomId,
            gameId = gameId,
            players = listOf(
                Player(
                    id = "${roomId}-P1",
                    name = playerName,
                    isHost = true,
                )
            ),
        )

        rooms[roomId] = room
        roomFlows[roomId] = MutableStateFlow(room)
        room
    }

    override fun joinRoom(roomId: String, playerName: String): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        check(room.players.size < 2) { "Room is full" }

        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = RoomStatus.READY,
                players = room.players + Player(
                    id = "${roomId}-P2",
                    name = playerName,
                    isHost = false,
                )
            )
        )
    }

    override fun getRoom(roomId: String): Room = synchronized(lock) {
        requireRoom(roomId)
    }

    override fun observeRoom(roomId: String): Flow<Room> = synchronized(lock) {
        requireFlow(roomId).asStateFlow()
    }

    override fun setReady(roomId: String, playerId: String, isReady: Boolean): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        check(room.status == RoomStatus.WAITING || room.status == RoomStatus.READY) {
            "Ready state can only change while waiting in the lobby"
        }
        val updatedPlayers = room.players.updatePlayer(playerId) { copy(isReady = isReady) }
        val nextStatus = if (updatedPlayers.size == 2) {
            RoomStatus.READY
        } else {
            RoomStatus.WAITING
        }

        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = nextStatus,
                players = updatedPlayers,
            ),
        )
    }

    override fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        requireHost(room, playerId)
        check(room.status != RoomStatus.PLAYING) { "Auto-continue cannot change during active gameplay" }
        updateRoom(roomId, room.copy(autoContinueEnabled = enabled))
    }

    override fun startMatch(roomId: String, playerId: String): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        requireHost(room, playerId)
        check(room.status == RoomStatus.READY) { "Room is not ready to start" }
        check(room.players.size == 2) { "Two players are required" }
        check(room.players.all(Player::isReady)) { "Both players must be ready" }
        check(room.currentMatchId == null) { "Match already started" }

        val matchId = buildToken(length = 6)
        matches[roomId] = MatchState(matchId = matchId)

        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = RoomStatus.PLAYING,
                currentMatchId = matchId,
                currentMatch = MatchSession(
                    matchId = matchId,
                    roomId = roomId,
                    currentRound = 0,
                    totalRounds = TOTAL_ROUNDS,
                    rounds = emptyList(),
                    status = RoomStatus.PLAYING,
                ),
                lastMatchSummary = null,
                players = room.players.map { it.copy(continueConfirmed = false) },
            ),
        )
    }

    override fun confirmNextRound(roomId: String, playerId: String): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        requireMatch(roomId)
        check(room.status == RoomStatus.ROUND_CONFIRMING) { "Room is not waiting for confirmations" }

        val updatedPlayers = room.players.updatePlayer(playerId) { copy(continueConfirmed = true) }
        val allConfirmed = updatedPlayers.all(Player::continueConfirmed)

        if (!allConfirmed) {
            return@synchronized updateRoom(roomId, room.copy(players = updatedPlayers))
        }

        val currentMatch = room.currentMatch
        if (currentMatch != null && currentMatch.currentRound >= currentMatch.totalRounds) {
            val roomReadyToFinish = room.copy(players = updatedPlayers.map { it.copy(continueConfirmed = false) })
            return@synchronized updateRoom(roomId, roomReadyToFinish).let {
                finishMatch(roomId)
            }
        }

        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = RoomStatus.PLAYING,
                currentMatch = room.currentMatch?.copy(status = RoomStatus.PLAYING),
                players = updatedPlayers.map { it.copy(continueConfirmed = false) },
            ),
        )
    }

    override fun playNextRound(roomId: String): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        check(room.status == RoomStatus.PLAYING) { "Match is not ready to play" }
        val match = requireMatch(roomId)

        val playerOneValue = random.nextInt(1, 7)
        val playerTwoValue = random.nextInt(1, 7)
        val round = RoundResult(
            roundIndex = match.rounds.size + 1,
            playerOneValue = playerOneValue,
            playerTwoValue = playerTwoValue,
            playerOneResult = outcomeFor(playerOneValue, playerTwoValue),
            playerTwoResult = outcomeFor(playerTwoValue, playerOneValue),
        )
        val rounds = match.rounds + round

        matches[roomId] = match.copy(rounds = rounds)
        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = RoomStatus.ROUND_CONFIRMING,
                currentMatch = MatchSession(
                    matchId = match.matchId,
                    roomId = roomId,
                    currentRound = rounds.size,
                    totalRounds = TOTAL_ROUNDS,
                    rounds = rounds,
                    status = RoomStatus.ROUND_CONFIRMING,
                ),
                players = room.players.map { it.copy(continueConfirmed = false) },
            ),
        )
    }

    override fun finishMatch(roomId: String): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        val match = requireMatch(roomId)
        check(match.rounds.size == TOTAL_ROUNDS) { "Match cannot finish before all rounds are played" }
        matches.remove(roomId)

        val summary = MatchSession(
            matchId = match.matchId,
            roomId = roomId,
            currentRound = match.rounds.size,
            totalRounds = TOTAL_ROUNDS,
            rounds = match.rounds,
            status = RoomStatus.FINISHED,
            finalResult = if (match.rounds.isEmpty()) null else decideFinalResult(match.rounds),
        )

        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = RoomStatus.FINISHED,
                currentMatchId = null,
                currentMatch = null,
                lastMatchSummary = summary,
                players = room.players.map { it.copy(continueConfirmed = false) },
            ),
        )
    }

    override fun resetRoomForNextMatch(roomId: String): Room = synchronized(lock) {
        val room = requireRoom(roomId)
        check(room.status == RoomStatus.FINISHED) { "Only finished rooms can reset for the next match" }
        matches.remove(roomId)
        val nextStatus = if (room.players.size == 2) RoomStatus.READY else RoomStatus.WAITING

        updateRoom(
            roomId = roomId,
            room = room.copy(
                status = nextStatus,
                currentMatchId = null,
                currentMatch = null,
                players = room.players.map {
                    it.copy(
                        isReady = false,
                        continueConfirmed = false,
                    )
                },
            ),
        )
    }

    private fun requireRoom(roomId: String): Room {
        return rooms[roomId] ?: error("Room not found: $roomId")
    }

    private fun requireFlow(roomId: String): MutableStateFlow<Room> {
        return roomFlows[roomId] ?: error("Room not found: $roomId")
    }

    private fun requireMatch(roomId: String): MatchState {
        return matches[roomId] ?: error("Match not found for room: $roomId")
    }

    private fun requireHost(room: Room, playerId: String) {
        val player = room.players.firstOrNull { it.id == playerId } ?: error("Player not found: $playerId")
        check(player.isHost) { "Only the host can perform this action" }
    }

    private fun updateRoom(roomId: String, room: Room): Room {
        rooms[roomId] = room
        requireFlow(roomId).value = room
        return room
    }

    private fun buildToken(length: Int): String {
        val alphabet = ('A'..'Z').toList()
        return buildString(length) {
            repeat(length) {
                append(alphabet[random.nextInt(alphabet.size)])
            }
        }
    }

    private fun decideFinalResult(rounds: List<RoundResult>): GameOutcome {
        val wins = rounds.count { it.playerOneResult == GameOutcome.WIN }
        val losses = rounds.count { it.playerOneResult == GameOutcome.LOSE }
        return when {
            wins > losses -> GameOutcome.WIN
            losses > wins -> GameOutcome.LOSE
            else -> GameOutcome.DRAW
        }
    }

    private fun outcomeFor(value: Int, otherValue: Int): GameOutcome {
        return when {
            value > otherValue -> GameOutcome.WIN
            value < otherValue -> GameOutcome.LOSE
            else -> GameOutcome.DRAW
        }
    }

    private fun List<Player>.updatePlayer(playerId: String, transform: Player.() -> Player): List<Player> {
        var found = false
        val updated = map { player ->
            if (player.id == playerId) {
                found = true
                player.transform()
            } else {
                player
            }
        }
        check(found) { "Player not found: $playerId" }
        return updated
    }

    private data class MatchState(
        val matchId: String,
        val rounds: List<RoundResult> = emptyList(),
    )

    private companion object {
        const val TOTAL_ROUNDS = 3
    }
}
