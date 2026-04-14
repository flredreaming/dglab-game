package com.mumu.game.domain.repository

import com.mumu.game.domain.model.GameDefinition
import com.mumu.game.domain.model.Room
import kotlinx.coroutines.flow.Flow

interface GameRepository {
    fun getGameList(): List<GameDefinition>

    suspend fun createRoom(gameId: String, playerName: String): Room

    suspend fun joinRoom(roomId: String, playerName: String): Room

    suspend fun getRoom(roomId: String): Room

    fun observeRoom(roomId: String): Flow<Room>

    suspend fun setReady(roomId: String, playerId: String, isReady: Boolean): Room

    suspend fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean): Room

    suspend fun setTotalRounds(roomId: String, playerId: String, totalRounds: Int): Room

    suspend fun setPlayerRollEnabled(roomId: String, playerId: String, enabled: Boolean): Room

    suspend fun startMatch(roomId: String, playerId: String): Room

    suspend fun roll(roomId: String, playerId: String): Room

    suspend fun confirmNextRound(roomId: String, playerId: String): Room

    suspend fun playNextRound(roomId: String): Room

    suspend fun finishMatch(roomId: String): Room

    suspend fun resetRoomForNextMatch(roomId: String): Room

    fun currentPlayerId(roomId: String): String?
}
