package com.mumu.game.ui.viewmodel

import com.mumu.game.data.local.LocalGameRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchViewModelTest {
    private val repository = LocalGameRepository()

    @Test
    fun bindRoom_missingRoom_emitsMessage() = runBlocking {
        val scope = testScope()
        val viewModel = MatchViewModel(repository = repository, scope = scope)
        val message = async(start = CoroutineStart.UNDISPATCHED) {
            viewModel.events.first() as MatchViewModel.Event.ShowMessage
        }

        viewModel.bindRoom("MISS")

        assertTrue(message.await().message.contains("Room not found"))
        scope.cancel()
    }

    private fun testScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
}
