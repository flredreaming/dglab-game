package com.mumu.game.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface RemoteApi {
    @POST("rooms")
    suspend fun createRoom(@Body request: CreateRoomRequest): CreateRoomResponseEnvelope

    @POST("rooms/{room_id}/join")
    suspend fun joinRoom(
        @Path("room_id") roomId: String,
        @Body request: JoinRoomRequest,
    ): JoinRoomResponseEnvelope

    @GET("rooms/{room_id}")
    suspend fun getRoom(@Path("room_id") roomId: String): GetRoomResponseEnvelope

    @PATCH("rooms/{room_id}/config")
    suspend fun updateRoomConfig(
        @Path("room_id") roomId: String,
        @Body request: UpdateRoomConfigRequest,
    ): GetRoomResponseEnvelope
}
