package com.mumu.game.domain.repository

import kotlin.coroutines.Continuation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRepositoryContractTest {
    @Test
    fun ioBackedRepositoryOperations_areSuspendFunctions() {
        val suspendOperations = setOf(
            "createRoom",
            "joinRoom",
            "getRoom",
            "setReady",
            "setAutoContinue",
            "setTotalRounds",
            "setPlayerRollEnabled",
            "startMatch",
            "playNextRound",
            "confirmNextRound",
            "roll",
            "finishMatch",
            "resetRoomForNextMatch",
        )

        GameRepository::class.java.methods
            .filter { it.declaringClass == GameRepository::class.java }
            .forEach { method ->
                val hasContinuationParameter = method.parameterTypes.lastOrNull() == Continuation::class.java

                if (method.name in suspendOperations) {
                    assertTrue("${method.name} should be suspend", hasContinuationParameter)
                } else {
                    assertFalse("${method.name} should remain non-suspend", hasContinuationParameter)
                }
            }
    }
}
