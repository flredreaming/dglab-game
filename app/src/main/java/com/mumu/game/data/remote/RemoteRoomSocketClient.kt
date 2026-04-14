package com.mumu.game.data.remote

import kotlinx.coroutines.flow.Flow

interface RemoteRoomSocketClient {
    fun connect(roomId: String, playerId: String): Flow<RoomSnapshotEnvelope>

    suspend fun send(action: RoomSocketAction)

    suspend fun disconnect()
}
