package com.holoar.spatial.viewmodel

import com.holoar.spatial.model.ArTelemetryState
import com.holoar.spatial.model.InteractionMode
import com.holoar.spatial.model.OcclusionMode
import com.holoar.spatial.model.PersistedWorkspace
import com.holoar.spatial.model.PlacementMode
import com.holoar.spatial.model.Vec3
import com.holoar.spatial.spatial.SpatialMath
import com.holoar.spatial.spatial.WorkspacePersistence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialWorkspaceViewModelTest {

    private class FakeWorkspacePersistence : WorkspacePersistence {
        var stored: PersistedWorkspace? = null
        override fun loadWorkspace(): PersistedWorkspace? = stored
        override fun saveWorkspace(workspace: PersistedWorkspace) {
            stored = workspace
        }
        override fun clearWorkspace() {
            stored = null
        }
    }

    @Test
    fun `initializes with one browser window when store is empty`() {
        val fake = FakeWorkspacePersistence()
        val vm = SpatialWorkspaceViewModel(fake)
        val state = vm.uiState.value

        assertEquals(1, state.windows.size)
        assertNotNull(state.activeWindow)
        assertEquals("https://www.google.com", state.activeWindow!!.url)
    }

    @Test
    fun `spawn duplicate and close manage multi-window stack and persistence`() {
        val fake = FakeWorkspacePersistence()
        val vm = SpatialWorkspaceViewModel(fake)

        val second = vm.spawnBrowserWindow("https://m.youtube.com")
        assertEquals(2, vm.uiState.value.windows.size)
        assertEquals(second.id, vm.uiState.value.activeWindowId)

        vm.updateWindowCurvature(second.id, 0.85f)
        vm.duplicateActiveWindow()
        assertEquals(3, vm.uiState.value.windows.size)
        assertEquals(0.85f, vm.uiState.value.activeWindow!!.curvature, 1e-4f)

        val activeBeforeClose = vm.uiState.value.activeWindowId!!
        vm.closeWindow(activeBeforeClose)
        assertEquals(2, vm.uiState.value.windows.size)
        assertNotNull(fake.stored)
        assertEquals(2, fake.stored!!.windows.size)
    }

    @Test
    fun `scale curvature and distance clamp to safe physical bounds`() {
        val vm = SpatialWorkspaceViewModel(FakeWorkspacePersistence())
        val id = vm.uiState.value.activeWindow!!.id

        vm.updateWindowScale(id, 10f)
        assertEquals(2.6f, vm.uiState.value.activeWindow!!.scale, 1e-4f)

        vm.updateWindowCurvature(id, -0.5f)
        assertEquals(0f, vm.uiState.value.activeWindow!!.curvature, 1e-4f)

        vm.updateWindowDistance(id, 9.0f, Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        assertEquals(4.0f, vm.uiState.value.activeWindow!!.distanceMeters, 1e-4f)
    }

    @Test
    fun `wall snap sets WALL_SNAPPED mode and flattens curvature`() {
        val vm = SpatialWorkspaceViewModel(FakeWorkspacePersistence())
        val id = vm.uiState.value.activeWindow!!.id
        vm.updateWindowCurvature(id, 0.7f)

        val wall = SpatialMath.DetectedPlaneCandidate(
            id = "V1",
            center = Vec3(0f, 0f, -1.6f),
            normal = Vec3(0f, 0f, 1f),
            isVertical = true,
            extentX = 3f,
            extentZ = 2.5f
        )
        vm.updateArTelemetry(ArTelemetryState(isArCoreAvailable = true), listOf(wall))
        vm.snapActiveWindow(cameraPos = Vec3(0f, 0f, 0f))

        val updated = vm.uiState.value.activeWindow!!
        assertEquals(PlacementMode.WALL_SNAPPED, updated.placementMode)
        assertEquals(0f, updated.curvature, 1e-4f)
    }

    @Test
    fun `restores saved workspace and toggles AR Pro settings`() {
        val fake = FakeWorkspacePersistence()
        val firstVm = SpatialWorkspaceViewModel(fake)
        firstVm.setOcclusionMode(OcclusionMode.RAW)
        firstVm.setShowDepthHeatmap(true)
        firstVm.toggleInteractionMode()
        assertEquals(InteractionMode.ARRANGE, firstVm.uiState.value.interactionMode)

        val restoredVm = SpatialWorkspaceViewModel(fake)
        assertEquals(OcclusionMode.RAW, restoredVm.uiState.value.arProSettings.occlusionMode)
        assertTrue(restoredVm.uiState.value.arProSettings.showDepthHeatmap)
    }
}
