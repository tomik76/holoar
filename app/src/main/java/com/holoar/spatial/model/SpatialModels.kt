package com.holoar.spatial.model

import kotlinx.serialization.Serializable

/**
 * Occlusion pipeline mode exposed in the AR Pro Drawer.
 */
enum class OcclusionMode {
    SMOOTH,
    RAW,
    OFF
}

/**
 * Spatial anchoring behavior for a 3D browser window.
 */
enum class PlacementMode {
    WORLD_LOCKED,
    FOLLOW_GAZE,
    WALL_SNAPPED
}

/**
 * Interaction disambiguation mode in the Spatial HUD.
 */
enum class InteractionMode {
    INTERACT,
    ARRANGE
}

/**
 * Lightweight 3D vector suitable for pure Kotlin math, Compose state, and JSON persistence.
 */
@Serializable
data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

/**
 * Unit quaternion representing 3D orientation (x, y, z, w).
 */
@Serializable
data class Quat(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val w: Float = 1f
)

/**
 * 6DoF spatial pose in world meters.
 */
@Serializable
data class SpatialPose(
    val position: Vec3 = Vec3(0f, 0f, -1.6f),
    val rotation: Quat = Quat(0f, 0f, 0f, 1f)
)

/**
 * Curated WebXR & spatial web bookmarks.
 */
data class SpatialBookmark(
    val title: String,
    val url: String
)

val DEFAULT_BOOKMARKS = listOf(
    SpatialBookmark("Google", "https://www.google.com"),
    SpatialBookmark("YouTube", "https://m.youtube.com"),
    SpatialBookmark("Wikipedia", "https://en.wikipedia.org"),
    SpatialBookmark("WebXR Samples", "https://immersive-web.github.io/webxr-samples/"),
    SpatialBookmark("Three.js", "https://threejs.org/examples/")
)

/**
 * Complete state of a single 3D holographic browser window.
 */
@Serializable
data class SpatialBrowserWindow(
    val id: String,
    val title: String = "HoloAR Browser",
    val url: String = "https://www.google.com",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val isSecureHttps: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val zoomPercent: Int = 100,
    val isMuted: Boolean = false,
    val isPoppedOut2D: Boolean = false,
    val pose: SpatialPose = SpatialPose(),
    val scale: Float = 1.0f,
    val curvature: Float = 0.25f,
    val distanceMeters: Float = 1.6f,
    val placementMode: PlacementMode = PlacementMode.WORLD_LOCKED,
    val hasAnchor: Boolean = false
)

/**
 * Live ARCore hardware capabilities and runtime telemetry shown in AR Pro Drawer.
 */
data class ArTelemetryState(
    val isArCoreAvailable: Boolean = false,
    val isStudioFallbackActive: Boolean = true,
    val isDepthSupported: Boolean = false,
    val isRawDepthSupported: Boolean = false,
    val trackingStateLabel: String = "STUDIO",
    val detectedPlaneCount: Int = 0,
    val horizontalPlaneCount: Int = 0,
    val verticalPlaneCount: Int = 0,
    val ambientIntensityGain: Float = 1.0f,
    val primaryLightDirection: Vec3 = Vec3(0f, -1f, -0.4f),
    val lastSnappedTarget: String? = null
)

/**
 * AR Pro engine settings.
 */
@Serializable
data class ArProSettings(
    val occlusionMode: OcclusionMode = OcclusionMode.SMOOTH,
    val showDepthHeatmap: Boolean = false,
    val showPlaneGrid: Boolean = true,
    val enableEnvironmentalHdr: Boolean = true,
    val forceStudioPreview: Boolean = false
)

/**
 * Active DOM input focus state bridged from WebView JavaScript into Compose IME.
 */
data class WebInputFocusState(
    val windowId: String,
    val fieldId: String = "",
    val fieldType: String = "text",
    val currentText: String = "",
    val placeholder: String = ""
)

/**
 * Persisted workspace snapshot.
 */
@Serializable
data class PersistedWorkspace(
    val windows: List<SpatialBrowserWindow> = emptyList(),
    val activeWindowId: String? = null,
    val arProSettings: ArProSettings = ArProSettings()
)
