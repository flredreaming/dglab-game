package com.mumu.game.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppDestination

@Serializable
object GameSelectDestination : AppDestination

@Serializable
data class RoomEntryDestination(val gameId: String) : AppDestination

@Serializable
data class RoomDestination(val roomId: String) : AppDestination

@Serializable
data class MatchDestination(val roomId: String) : AppDestination

@Serializable
data class RoundConfirmDestination(val roomId: String) : AppDestination

@Serializable
data class BindQrDestination(val roomId: String) : AppDestination
