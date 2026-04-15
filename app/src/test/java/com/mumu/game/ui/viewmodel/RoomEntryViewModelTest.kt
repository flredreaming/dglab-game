package com.mumu.game.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomEntryViewModelTest {
    @Test
    fun initialState_keepsDialogsHiddenAndLanDiscoveryReserved() {
        val viewModel = RoomEntryViewModel()

        assertFalse(viewModel.uiState.value.isCreateModeDialogVisible)
        assertFalse(viewModel.uiState.value.isJoinModeDialogVisible)
        assertEquals("", viewModel.uiState.value.serverAddressInput)
        assertTrue(viewModel.uiState.value.discoveredLanServers.isEmpty())
    }

    @Test
    fun showCreateModeDialog_opensCreateDialogAndClosesJoinDialog() {
        val viewModel = RoomEntryViewModel()

        viewModel.showJoinModeDialog()
        viewModel.showCreateModeDialog()

        assertTrue(viewModel.uiState.value.isCreateModeDialogVisible)
        assertFalse(viewModel.uiState.value.isJoinModeDialogVisible)
    }

    @Test
    fun showJoinModeDialog_opensJoinDialogAndClosesCreateDialog() {
        val viewModel = RoomEntryViewModel()

        viewModel.showCreateModeDialog()
        viewModel.showJoinModeDialog()

        assertFalse(viewModel.uiState.value.isCreateModeDialogVisible)
        assertTrue(viewModel.uiState.value.isJoinModeDialogVisible)
    }

    @Test
    fun dismissDialogs_hidesAllDialogs() {
        val viewModel = RoomEntryViewModel()

        viewModel.showCreateModeDialog()
        viewModel.dismissDialogs()

        assertFalse(viewModel.uiState.value.isCreateModeDialogVisible)
        assertFalse(viewModel.uiState.value.isJoinModeDialogVisible)
    }

    @Test
    fun setServerAddressInput_updatesState() {
        val viewModel = RoomEntryViewModel()

        viewModel.setServerAddressInput("192.168.1.2:8000")

        assertEquals("192.168.1.2:8000", viewModel.uiState.value.serverAddressInput)
    }
}
