package com.mumu.game.domain.repository

import com.mumu.game.domain.model.GameDefinition
import com.mumu.game.domain.model.Room
import kotlinx.coroutines.flow.Flow

interface GameRepository {
    fun getGameList(): List<GameDefinition>

    fun createRoom(gameId: String, playerName: String): Room

    fun joinRoom(roomId: String, playerName: String): Room

    fun getRoom(roomId: String): Room

    fun observeRoom(roomId: String): Flow<Room>

    fun setReady(roomId: String, playerId: String, isReady: Boolean): Room

    fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean): Room

    fun startMatch(roomId: String, playerId: String): Room

    fun confirmNextRound(roomId: String, playerId: String): Room

    fun playNextRound(roomId: String): Room

    fun finishMatch(roomId: String): Room

    fun resetRoomForNextMatch(roomId: String): Room
}
