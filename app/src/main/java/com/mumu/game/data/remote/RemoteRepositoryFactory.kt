package com.mumu.game.data.remote

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.mumu.game.domain.repository.GameRepository
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit

object RemoteRepositoryFactory {
    fun create(serverAddress: String): GameRepository {
        val normalizedAddress = normalizeServerAddress(serverAddress)
        check(normalizedAddress.isNotBlank()) { "Server address is required" }

        val json = Json { ignoreUnknownKeys = true }
        val okHttpClient = OkHttpClient.Builder().build()
        val retrofit = Retrofit.Builder()
            .baseUrl("http://$normalizedAddress/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

        return RemoteGameRepository(
            api = retrofit.create(RemoteApi::class.java),
            socketClient = OkHttpRoomSocketClient(
                baseWsUrl = "ws://$normalizedAddress/",
                client = okHttpClient,
                json = json,
            ),
        )
    }

    private fun normalizeServerAddress(serverAddress: String): String {
        return serverAddress
            .trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("ws://")
            .removePrefix("wss://")
            .trimEnd('/')
    }
}
