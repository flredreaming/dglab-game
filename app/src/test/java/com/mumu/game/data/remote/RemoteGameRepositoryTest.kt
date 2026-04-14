package com.mumu.game.data.remote

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteGameRepositoryTest {
    @Test
    fun createRoom_returnsDomainRoomAndPersistsCurrentPlayerId() = runTest {
        val server = MockWebServer().apply {
            enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """
                        {
                          "code": 200,
                          "message": "success",
                          "data": {
                            "room_id": "ABCD",
                            "player_id": "ABCD-P1",
                            "room": {
                              "room_id": "ABCD",
                              "game_id": "dice",
                              "status": "WAITING",
                              "config": {
                                "autoContinueEnabled": false,
                                "totalRounds": 5,
                                "playerRollEnabled": true
                              },
                              "players": [
                                {
                                  "player_id": "ABCD-P1",
                                  "name": "Host",
                                  "is_host": true,
                                  "is_ready": false,
                                  "continue_confirmed": false,
                                  "is_online": false
                                }
                              ],
                              "current_match_id": null,
                              "current_match": null,
                              "last_match_summary": null
                            }
                          }
                        }
                        """.trimIndent()
                    )
            )
        }
        val json = Json { ignoreUnknownKeys = true }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RemoteApi::class.java)

        val repository = RemoteGameRepository(
            api = api,
            socketClient = object : RemoteRoomSocketClient {
                override fun connect(roomId: String, playerId: String) = emptyFlow<RoomSnapshotEnvelope>()

                override suspend fun send(action: RoomSocketAction) = Unit

                override suspend fun disconnect() = Unit
            },
            scope = backgroundScope,
        )

        val room = repository.createRoom(gameId = "dice", playerName = "Host")

        assertEquals("ABCD", room.roomId)
        assertEquals("dice", room.gameId)
        assertEquals("ABCD-P1", room.players.single().id)
        assertFalse(room.config.autoContinueEnabled)
        assertEquals(5, room.config.totalRounds)
        assertTrue(room.config.playerRollEnabled)
        assertEquals("ABCD-P1", repository.currentPlayerId("ABCD"))
        assertEquals("/rooms", server.takeRequest().path)
        server.shutdown()
    }

    @Test
    fun roll_waitsForSocketSendBeforeReturning() = runTest {
        val sendStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        val allowSendToFinish = kotlinx.coroutines.CompletableDeferred<Unit>()
        val apiCalls = AtomicInteger(0)
        val repository = RemoteGameRepository(
            api = object : RemoteApi {
                override suspend fun createRoom(request: CreateRoomRequest): CreateRoomResponseEnvelope {
                    error("unused")
                }

                override suspend fun joinRoom(roomId: String, request: JoinRoomRequest): JoinRoomResponseEnvelope {
                    error("unused")
                }

                override suspend fun getRoom(roomId: String): GetRoomResponseEnvelope {
                    apiCalls.incrementAndGet()
                    return Envelope(
                        code = 200,
                        message = "success",
                        data = remoteRoom(roomId = roomId),
                    )
                }

                override suspend fun updateRoomConfig(
                    roomId: String,
                    request: UpdateRoomConfigRequest,
                ): GetRoomResponseEnvelope {
                    error("unused")
                }
            },
            socketClient = object : RemoteRoomSocketClient {
                override fun connect(roomId: String, playerId: String): Flow<RoomSnapshotEnvelope> = emptyFlow()

                override suspend fun send(action: RoomSocketAction) {
                    sendStarted.complete(Unit)
                    allowSendToFinish.await()
                }

                override suspend fun disconnect() = Unit
            },
            scope = backgroundScope,
        )

        val pendingResult = async {
            repository.roll(roomId = "ABCD", playerId = "ABCD-P1")
        }

        sendStarted.await()
        advanceUntilIdle()

        assertFalse("roll should suspend until send completes", pendingResult.isCompleted)
        assertEquals(1, apiCalls.get())

        allowSendToFinish.complete(Unit)

        val room = pendingResult.await()
        assertEquals("ABCD", room.roomId)
        assertTrue(room.players.single().isHost)
    }

    @Test
    fun setTotalRounds_usesHttpConfigUpdateAndReturnsUpdatedRoom() = runTest {
        val server = MockWebServer().apply {
            enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """
                        {
                          "code": 200,
                          "message": "success",
                          "data": {
                            "room_id": "ABCD",
                            "game_id": "dice",
                            "status": "READY",
                              "config": {
                                "autoContinueEnabled": true,
                                "totalRounds": 7,
                                "playerRollEnabled": false
                              },
                            "players": [
                              {
                                "player_id": "ABCD-P1",
                                "name": "Host",
                                "is_host": true,
                                "is_ready": true,
                                "continue_confirmed": false,
                                "is_online": false
                              }
                            ],
                            "current_match_id": null,
                            "current_match": null,
                            "last_match_summary": null
                          }
                        }
                        """.trimIndent()
                    )
            )
        }
        val json = Json { ignoreUnknownKeys = true }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RemoteApi::class.java)

        val repository = RemoteGameRepository(
            api = api,
            socketClient = object : RemoteRoomSocketClient {
                override fun connect(roomId: String, playerId: String) = emptyFlow<RoomSnapshotEnvelope>()

                override suspend fun send(action: RoomSocketAction) = Unit

                override suspend fun disconnect() = Unit
            },
            scope = backgroundScope,
        )

        val room = repository.setTotalRounds(roomId = "ABCD", playerId = "ABCD-P1", totalRounds = 7)

        assertEquals(7, room.config.totalRounds)
        val request = server.takeRequest()
        assertEquals("/rooms/ABCD/config", request.path)
        assertTrue(request.body.readUtf8().contains("\"totalRounds\":7"))
        server.shutdown()
    }

    private fun remoteRoom(roomId: String): RemoteRoom {
        return RemoteRoom(
            roomId = roomId,
            gameId = "dice",
            status = "WAITING",
            config = RemoteRoomConfig(autoContinueEnabled = true, totalRounds = 3, playerRollEnabled = false),
            players = listOf(
                RemotePlayer(
                    playerId = "$roomId-P1",
                    name = "Host",
                    isHost = true,
                )
            ),
        )
    }
}
