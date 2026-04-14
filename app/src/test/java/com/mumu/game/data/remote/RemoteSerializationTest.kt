package com.mumu.game.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSerializationTest {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    @Test
    fun createRoomEnvelope_decodesSuccessPayload() {
        val payload =
            """
            {
              "code": 200,
              "message": "success",
              "data": {
                "room_id": "0001",
                "player_id": "0001-P1",
                "room": {
                  "room_id": "0001",
                  "game_id": "dice",
                  "status": "WAITING",
                  "config": {
                    "autoContinueEnabled": true,
                    "totalRounds": 5,
                    "playerRollEnabled": false
                  },
                  "players": [
                    {
                      "player_id": "0001-P1",
                      "name": "Host",
                      "is_host": true,
                      "is_ready": false,
                      "continue_confirmed": false
                    }
                  ],
                  "current_match_id": null,
                  "current_match": null,
                  "last_match_summary": null
                }
              }
            }
            """.trimIndent()

        val envelope = json.decodeFromString<CreateRoomResponseEnvelope>(payload)

        assertEquals(200, envelope.code)
        assertEquals("0001", envelope.data?.roomId)
        assertEquals("0001-P1", envelope.data?.playerId)
        assertEquals("0001", envelope.data?.room?.roomId)
        assertEquals(5, envelope.data?.room?.config?.totalRounds)
        assertFalse(envelope.data?.room?.players?.single()?.isOnline ?: true)
    }

    @Test
    fun roomSnapshotEnvelope_decodesWebSocketSnapshotWithMatchSummary() {
        val payload =
            """
            {
              "code": 200,
              "message": "room_snapshot",
              "data": {
                "event": "room_snapshot",
                "room": {
                  "room_id": "0001",
                  "game_id": "dice",
                  "status": "ROUND_CONFIRMING",
                  "config": {
                    "autoContinueEnabled": true,
                    "totalRounds": 3,
                    "playerRollEnabled": true
                  },
                  "players": [
                    {
                      "player_id": "0001-P1",
                      "name": "Host",
                      "is_host": true,
                      "is_ready": true,
                      "continue_confirmed": true,
                      "is_online": true
                    },
                    {
                      "player_id": "0001-P2",
                      "name": "Guest",
                      "is_host": false,
                      "is_ready": true,
                      "continue_confirmed": false,
                      "is_online": true
                    }
                  ],
                  "current_match_id": "0001-M1",
                  "current_match": {
                    "match_id": "0001-M1",
                    "room_id": "0001",
                    "current_round": 3,
                    "total_rounds": 3,
                    "rounds": [
                      {
                        "round_index": 3,
                        "player_one_value": 6,
                        "player_two_value": 2,
                        "player_one_result": "WIN",
                        "player_two_result": "LOSE"
                      }
                    ],
                    "final_result": "WIN",
                    "status": "ROUND_CONFIRMING"
                  },
                  "last_match_summary": null
                }
              }
            }
            """.trimIndent()

        val envelope = json.decodeFromString<RoomSnapshotEnvelope>(payload)

        assertEquals(200, envelope.code)
        assertEquals("room_snapshot", envelope.message)
        assertEquals("room_snapshot", envelope.data?.event)
        assertEquals("0001", envelope.data?.room?.roomId)
        assertTrue(envelope.data?.room?.config?.autoContinueEnabled == true)
        assertTrue(envelope.data?.room?.config?.playerRollEnabled == true)
        assertTrue(envelope.data?.room?.players?.all { it.isOnline } == true)
        assertEquals(3, envelope.data?.room?.currentMatch?.currentRound)
        assertEquals("WIN", envelope.data?.room?.currentMatch?.finalResult)
        assertNull(envelope.data?.room?.lastMatchSummary)
    }
}
