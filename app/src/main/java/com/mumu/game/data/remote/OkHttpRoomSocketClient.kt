package com.mumu.game.data.remote

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

class OkHttpRoomSocketClient(
    private val baseWsUrl: String,
    private val client: OkHttpClient,
    private val json: Json,
) : RemoteRoomSocketClient {
    @Volatile
    private var socket: WebSocket? = null

    override fun connect(roomId: String, playerId: String): Flow<RoomSnapshotEnvelope> = callbackFlow {
        val request = Request.Builder()
            .url(buildSocketUrl(roomId = roomId, playerId = playerId))
            .build()

        val webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    trySend(json.decodeFromString<RoomSnapshotEnvelope>(text))
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    close()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    close(t)
                }
            },
        )
        socket = webSocket

        awaitClose {
            if (socket === webSocket) {
                socket = null
            }
            webSocket.close(1000, "closed")
        }
    }

    override suspend fun send(action: RoomSocketAction) {
        socket?.send(json.encodeToString(RoomSocketAction.serializer(), action))
    }

    override suspend fun disconnect() {
        socket?.close(1000, "closed")
        socket = null
    }

    private fun buildSocketUrl(roomId: String, playerId: String): String {
        val encodedPlayerId = URLEncoder.encode(playerId, StandardCharsets.UTF_8.toString())
        return "${baseWsUrl.trimEnd('/')}/ws/rooms/$roomId?player_id=$encodedPlayerId"
    }
}
