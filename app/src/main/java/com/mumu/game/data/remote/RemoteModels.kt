package com.mumu.game.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Envelope<T>(
    val code: Int,
    val message: String,
    val data: T? = null,
)

@Serializable
data class CreateRoomRequest(
    @SerialName("game_id") val gameId: String,
    @SerialName("player_name") val playerName: String,
    val config: RemoteRoomConfigRequest? = null,
)

@Serializable
data class JoinRoomRequest(
    @SerialName("player_name") val playerName: String,
)

@Serializable
data class RemoteRoomConfig(
    val autoContinueEnabled: Boolean = true,
    val totalRounds: Int = 3,
    val playerRollEnabled: Boolean = false,
)

@Serializable
data class RemoteRoomConfigRequest(
    val autoContinueEnabled: Boolean? = null,
    val totalRounds: Int? = null,
    val playerRollEnabled: Boolean? = null,
)

@Serializable
data class UpdateRoomConfigRequest(
    @SerialName("player_id") val playerId: String,
    val config: RemoteRoomConfigRequest,
)

@Serializable
data class RemotePlayer(
    @SerialName("player_id") val playerId: String,
    val name: String,
    @SerialName("is_host") val isHost: Boolean,
    @SerialName("is_ready") val isReady: Boolean = false,
    @SerialName("continue_confirmed") val continueConfirmed: Boolean = false,
    @SerialName("current_roll") val currentRoll: Int? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
)

@Serializable
data class RemoteRoundResult(
    @SerialName("round_index") val roundIndex: Int,
    @SerialName("player_one_value") val playerOneValue: Int,
    @SerialName("player_two_value") val playerTwoValue: Int,
    @SerialName("player_one_result") val playerOneResult: String,
    @SerialName("player_two_result") val playerTwoResult: String,
)

@Serializable
data class RemoteMatchSession(
    @SerialName("match_id") val matchId: String,
    @SerialName("room_id") val roomId: String,
    @SerialName("current_round") val currentRound: Int = 0,
    @SerialName("total_rounds") val totalRounds: Int = 3,
    val rounds: List<RemoteRoundResult> = emptyList(),
    @SerialName("final_result") val finalResult: String? = null,
    val status: String,
)

@Serializable
data class RemoteRoom(
    @SerialName("room_id") val roomId: String,
    @SerialName("game_id") val gameId: String,
    val status: String,
    val config: RemoteRoomConfig = RemoteRoomConfig(),
    val players: List<RemotePlayer> = emptyList(),
    @SerialName("current_match_id") val currentMatchId: String? = null,
    @SerialName("current_match") val currentMatch: RemoteMatchSession? = null,
    @SerialName("last_match_summary") val lastMatchSummary: RemoteMatchSession? = null,
)

@Serializable
data class CreateRoomResponse(
    @SerialName("room_id") val roomId: String,
    @SerialName("player_id") val playerId: String,
    val room: RemoteRoom,
)

@Serializable
data class RoomSnapshotPayload(
    val event: String,
    val room: RemoteRoom,
)

@Serializable
data class RoomSocketAction(
    val type: String,
    @SerialName("is_ready") val isReady: Boolean? = null,
    val enabled: Boolean? = null,
)

typealias CreateRoomResponseEnvelope = Envelope<CreateRoomResponse>
typealias JoinRoomResponseEnvelope = Envelope<CreateRoomResponse>
typealias GetRoomResponseEnvelope = Envelope<RemoteRoom>
typealias RoomSnapshotEnvelope = Envelope<RoomSnapshotPayload>
