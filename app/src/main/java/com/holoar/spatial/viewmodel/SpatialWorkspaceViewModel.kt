package com.holoar.spatial.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.holoar.spatial.model.ArProSettings
import com.holoar.spatial.model.ArTelemetryState
import com.holoar.spatial.model.InteractionMode
import com.holoar.spatial.model.OcclusionMode
import com.holoar.spatial.model.PersistedWorkspace
import com.holoar.spatial.model.PlacementMode
import com.holoar.spatial.model.SpatialBrowserWindow
import com.holoar.spatial.model.SpatialPose
import com.holoar.spatial.model.Vec3
import com.holoar.spatial.model.WebInputFocusState
import com.holoar.spatial.spatial.SpatialMath
import com.holoar.spatial.spatial.SpatialMath.plus
import com.holoar.spatial.spatial.SpatialMath.minus
import com.holoar.spatial.spatial.SpatialMath.times
import com.holoar.spatial.spatial.WorkspacePersistence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class SpatialWorkspaceUiState(
    val windows: List<SpatialBrowserWindow> = emptyList(),
    val activeWindowId: String? = null,
    val interactionMode: InteractionMode = InteractionMode.INTERACT,
    val arProSettings: ArProSettings = ArProSettings(),
    val telemetry: ArTelemetryState = ArTelemetryState(),
    val detectedPlanes: List<SpatialMath.DetectedPlaneCandidate> = emptyList(),
    val activeInputFocus: WebInputFocusState? = null,
    val isOmniboxOpen: Boolean = false,
    val isArProDrawerOpen: Boolean = false,
    val statusBanner: String? = null
) {
    val activeWindow: SpatialBrowserWindow?
        get() = windows.firstOrNull { it.id == activeWindowId } ?: windows.firstOrNull()
}

class SpatialWorkspaceViewModel(
    private val persistence: WorkspacePersistence
) : ViewModel() {

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<SpatialWorkspaceUiState> = _uiState.asStateFlow()

    private fun loadInitialState(): SpatialWorkspaceUiState {
        val saved = persistence.loadWorkspace()
        if (saved != null && saved.windows.isNotEmpty()) {
            val activeId = saved.activeWindowId?.takeIf { id -> saved.windows.any { it.id == id } }
                ?: saved.windows.first().id
            return SpatialWorkspaceUiState(
                windows = saved.windows.map { it.copy(isLoading = false, progress = 0) },
                activeWindowId = activeId,
                arProSettings = saved.arProSettings
            )
        }
        val initialWindow = createWindowInstance(
            url = "https://www.google.com",
            index = 0,
            cameraPos = Vec3(0f, 0f, 0f),
            cameraForward = Vec3(0f, 0f, -1f)
        )
        return SpatialWorkspaceUiState(
            windows = listOf(initialWindow),
            activeWindowId = initialWindow.id
        )
    }

    fun spawnBrowserWindow(
        initialUrl: String = "https://www.google.com",
        cameraPos: Vec3 = Vec3(0f, 0f, 0f),
        cameraForward: Vec3 = Vec3(0f, 0f, -1f)
    ): SpatialBrowserWindow {
        val currentCount = _uiState.value.windows.size
        val window = createWindowInstance(
            url = initialUrl,
            index = currentCount,
            cameraPos = cameraPos,
            cameraForward = cameraForward
        )
        _uiState.update { state ->
            state.copy(
                windows = state.windows + window,
                activeWindowId = window.id
            )
        }
        persist()
        return window
    }

    fun duplicateActiveWindow(
        cameraPos: Vec3 = Vec3(0f, 0f, 0f),
        cameraForward: Vec3 = Vec3(0f, 0f, -1f)
    ) {
        val active = _uiState.value.activeWindow ?: return
        val spawned = spawnBrowserWindow(
            initialUrl = active.url,
            cameraPos = cameraPos,
            cameraForward = cameraForward
        )
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == spawned.id) {
                        w.copy(
                            curvature = active.curvature,
                            scale = active.scale,
                            isDesktopMode = active.isDesktopMode,
                            zoomPercent = active.zoomPercent
                        )
                    } else w
                }
            )
        }
        persist()
    }

    fun closeWindow(windowId: String) {
        _uiState.update { state ->
            val remaining = state.windows.filterNot { it.id == windowId }
            val nextActive = if (state.activeWindowId == windowId) {
                remaining.firstOrNull()?.id
            } else {
                state.activeWindowId
            }
            val nextFocus = state.activeInputFocus?.takeIf { it.windowId != windowId }
            state.copy(
                windows = remaining,
                activeWindowId = nextActive,
                activeInputFocus = nextFocus
            )
        }
        persist()
    }

    fun selectWindow(windowId: String) {
        _uiState.update { state ->
            if (state.windows.any { it.id == windowId }) {
                state.copy(activeWindowId = windowId)
            } else state
        }
        persist()
    }

    fun setInteractionMode(mode: InteractionMode) {
        _uiState.update { it.copy(interactionMode = mode) }
    }

    fun toggleInteractionMode() {
        _uiState.update { state ->
            val next = if (state.interactionMode == InteractionMode.INTERACT) {
                InteractionMode.ARRANGE
            } else {
                InteractionMode.INTERACT
            }
            state.copy(interactionMode = next)
        }
    }

    fun updateWindowPose(windowId: String, pose: SpatialPose, persistImmediately: Boolean = false) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(pose = pose) else w
                }
            )
        }
        if (persistImmediately) persist()
    }

    fun updateWindowScale(windowId: String, scale: Float) {
        val clamped = scale.coerceIn(0.4f, 2.6f)
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(scale = clamped) else w
                }
            )
        }
        persist()
    }

    fun updateWindowCurvature(windowId: String, curvature: Float) {
        val clamped = curvature.coerceIn(0f, 1f)
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(curvature = clamped) else w
                }
            )
        }
        persist()
    }

    fun updateWindowDistance(
        windowId: String,
        distanceMeters: Float,
        cameraPos: Vec3,
        cameraForward: Vec3
    ) {
        val clamped = distanceMeters.coerceIn(0.6f, 4.0f)
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) {
                        val dir = SpatialMath.normalize(w.pose.position - cameraPos)
                            .takeIf { SpatialMath.length(w.pose.position - cameraPos) > 0.05f }
                            ?: SpatialMath.normalize(cameraForward)
                        val newPos = cameraPos + (dir * clamped)
                        w.copy(
                            distanceMeters = clamped,
                            pose = w.pose.copy(position = newPos)
                        )
                    } else w
                }
            )
        }
        persist()
    }

    fun levelActiveWindowUpright() {
        val activeId = _uiState.value.activeWindow?.id ?: return
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == activeId) {
                        w.copy(pose = SpatialMath.levelUpright(w.pose))
                    } else w
                }
            )
        }
        persist()
    }

    fun setPlacementMode(windowId: String, mode: PlacementMode) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(placementMode = mode) else w
                }
            )
        }
        persist()
    }

    fun snapActiveWindow(cameraPos: Vec3) {
        val active = _uiState.value.activeWindow ?: return
        val outcome = SpatialMath.computeSnapPose(
            currentPose = active.pose,
            cameraPos = cameraPos,
            planes = _uiState.value.detectedPlanes
        )
        val nextPlacement = if (outcome.snappedToWall) {
            PlacementMode.WALL_SNAPPED
        } else {
            PlacementMode.WORLD_LOCKED
        }
        val nextCurvature = if (outcome.snappedToWall) 0f else active.curvature

        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == active.id) {
                        w.copy(
                            pose = outcome.pose,
                            placementMode = nextPlacement,
                            curvature = nextCurvature
                        )
                    } else w
                },
                telemetry = state.telemetry.copy(lastSnappedTarget = outcome.targetLabel)
            )
        }
        persist()
    }

    fun updateWebState(
        windowId: String,
        url: String,
        title: String,
        isLoading: Boolean,
        progress: Int,
        canBack: Boolean,
        canForward: Boolean
    ) {
        val isHttps = url.trim().lowercase().startsWith("https://")
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) {
                        w.copy(
                            url = url,
                            title = title,
                            isLoading = isLoading,
                            progress = progress,
                            isSecureHttps = isHttps,
                            canGoBack = canBack,
                            canGoForward = canForward
                        )
                    } else w
                }
            )
        }
    }

    fun toggleDesktopMode(windowId: String) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(isDesktopMode = !w.isDesktopMode) else w
                }
            )
        }
        persist()
    }

    fun adjustZoom(windowId: String, deltaPercent: Int) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) {
                        w.copy(zoomPercent = (w.zoomPercent + deltaPercent).coerceIn(50, 200))
                    } else w
                }
            )
        }
        persist()
    }

    fun toggleMute(windowId: String) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(isMuted = !w.isMuted) else w
                }
            )
        }
        persist()
    }

    fun togglePopOut2D(windowId: String) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { w ->
                    if (w.id == windowId) w.copy(isPoppedOut2D = !w.isPoppedOut2D) else w
                }
            )
        }
    }

    fun setOcclusionMode(mode: OcclusionMode) {
        _uiState.update { state ->
            state.copy(arProSettings = state.arProSettings.copy(occlusionMode = mode))
        }
        persist()
    }

    fun setShowDepthHeatmap(show: Boolean) {
        _uiState.update { state ->
            state.copy(arProSettings = state.arProSettings.copy(showDepthHeatmap = show))
        }
        persist()
    }

    fun setShowPlaneGrid(show: Boolean) {
        _uiState.update { state ->
            state.copy(arProSettings = state.arProSettings.copy(showPlaneGrid = show))
        }
        persist()
    }

    fun setEnableEnvironmentalHdr(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(arProSettings = state.arProSettings.copy(enableEnvironmentalHdr = enabled))
        }
        persist()
    }

    fun toggleForceStudioPreview() {
        _uiState.update { state ->
            state.copy(
                arProSettings = state.arProSettings.copy(
                    forceStudioPreview = !state.arProSettings.forceStudioPreview
                )
            )
        }
        persist()
    }

    fun setArProDrawerOpen(open: Boolean) {
        _uiState.update { it.copy(isArProDrawerOpen = open) }
    }

    fun updateArTelemetry(
        telemetry: ArTelemetryState,
        planes: List<SpatialMath.DetectedPlaneCandidate>
    ) {
        _uiState.update { state ->
            state.copy(
                telemetry = telemetry.copy(lastSnappedTarget = state.telemetry.lastSnappedTarget),
                detectedPlanes = planes
            )
        }
    }

    fun setStudioFallbackActive(isStudio: Boolean, banner: String? = null) {
        _uiState.update { state ->
            state.copy(
                telemetry = state.telemetry.copy(
                    isStudioFallbackActive = isStudio,
                    trackingStateLabel = if (isStudio) "STUDIO" else state.telemetry.trackingStateLabel
                ),
                statusBanner = banner
            )
        }
    }

    fun onWebInputFocused(focusState: WebInputFocusState) {
        _uiState.update { it.copy(activeInputFocus = focusState, activeWindowId = focusState.windowId) }
    }

    fun onWebInputBlurred(windowId: String) {
        _uiState.update { state ->
            if (state.activeInputFocus?.windowId == windowId) {
                state.copy(activeInputFocus = null)
            } else state
        }
    }

    fun dismissImeOverlay() {
        _uiState.update { it.copy(activeInputFocus = null) }
    }

    fun setOmniboxOpen(open: Boolean) {
        _uiState.update { it.copy(isOmniboxOpen = open) }
    }

    fun resetWorkspace() {
        persistence.clearWorkspace()
        val fresh = createWindowInstance(
            url = "https://www.google.com",
            index = 0,
            cameraPos = Vec3(0f, 0f, 0f),
            cameraForward = Vec3(0f, 0f, -1f)
        )
        _uiState.update { state ->
            state.copy(
                windows = listOf(fresh),
                activeWindowId = fresh.id,
                activeInputFocus = null,
                isOmniboxOpen = false
            )
        }
        persist()
    }

    fun persistNow() {
        persist()
    }

    private fun persist() {
        val state = _uiState.value
        persistence.saveWorkspace(
            PersistedWorkspace(
                windows = state.windows,
                activeWindowId = state.activeWindowId,
                arProSettings = state.arProSettings
            )
        )
    }

    private fun createWindowInstance(
        url: String,
        index: Int,
        cameraPos: Vec3,
        cameraForward: Vec3
    ): SpatialBrowserWindow {
        val fwd = SpatialMath.normalize(Vec3(cameraForward.x, cameraForward.y * 0.3f, cameraForward.z))
        val right = SpatialMath.normalize(SpatialMath.cross(fwd, Vec3(0f, 1f, 0f)))
        val lateralOffset = when (index % 3) {
            0 -> 0f
            1 -> 0.72f
            else -> -0.72f
        }
        val verticalOffset = if (index >= 3) 0.35f else 0.05f
        val dist = 1.65f
        val pos = cameraPos + (fwd * dist) + (right * lateralOffset) + Vec3(0f, verticalOffset, 0f)
        val facingUser = SpatialMath.normalize(Vec3(-fwd.x, -fwd.y * 0.2f, -fwd.z))
        val rot = SpatialMath.lookRotation(facingUser)

        return SpatialBrowserWindow(
            id = UUID.randomUUID().toString().take(8),
            url = url,
            pose = SpatialPose(position = pos, rotation = rot),
            distanceMeters = dist
        )
    }

    class Factory(private val persistence: WorkspacePersistence) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SpatialWorkspaceViewModel(persistence) as T
        }
    }
}
