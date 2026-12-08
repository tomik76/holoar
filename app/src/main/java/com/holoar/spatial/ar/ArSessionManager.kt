package com.holoar.spatial.ar

import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.LightEstimate
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.holoar.spatial.model.ArProSettings
import com.holoar.spatial.model.ArTelemetryState
import com.holoar.spatial.model.OcclusionMode
import com.holoar.spatial.model.Quat
import com.holoar.spatial.model.SpatialPose
import com.holoar.spatial.model.Vec3
import com.holoar.spatial.spatial.SpatialMath
import kotlin.math.max

/**
 * Manages ARCore session configuration (Depth, Environmental HDR, Instant Placement,
 * Horizontal/Vertical Planes) and extracts telemetry & plane candidates each frame.
 */
class ArSessionManager {

    var latestSession: Session? = null
        private set

    var latestFrame: Frame? = null
        private set

    var lastCapabilities: ArHardwareCapabilities = ArHardwareCapabilities(
        isArCoreSupported = false,
        isTransientCheck = false
    )
        private set

    private var lastAppliedSettings: ArProSettings? = null

    fun configureSession(
        session: Session,
        config: Config,
        settings: ArProSettings
    ) {
        latestSession = session
        lastCapabilities = ArCapabilities.inspectSessionCapabilities(session)
        lastAppliedSettings = settings

        config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
        config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
        config.instantPlacementMode = Config.InstantPlacementMode.LOCAL_Y_UP

        config.lightEstimationMode = if (settings.enableEnvironmentalHdr) {
            Config.LightEstimationMode.ENVIRONMENTAL_HDR
        } else {
            Config.LightEstimationMode.AMBIENT_INTENSITY
        }

        config.depthMode = resolveDepthMode(settings.occlusionMode, lastCapabilities)
    }

    fun applySettingsIfChanged(session: Session, settings: ArProSettings) {
        if (settings == lastAppliedSettings) return
        val config = session.config
        configureSession(session, config, settings)
        runCatching { session.configure(config) }
    }

    fun onFrameUpdated(
        session: Session,
        frame: Frame,
        settings: ArProSettings
    ): Pair<ArTelemetryState, List<SpatialMath.DetectedPlaneCandidate>> {
        latestSession = session
        latestFrame = frame
        applySettingsIfChanged(session, settings)

        val trackingLabel = when (frame.camera.trackingState) {
            TrackingState.TRACKING -> "TRACKING"
            TrackingState.PAUSED -> "PAUSED"
            TrackingState.STOPPED -> "STOPPED"
        }

        val allPlanes = runCatching {
            session.getAllTrackables(Plane::class.java)
        }.getOrDefault(emptyList())

        val candidates = mutableListOf<SpatialMath.DetectedPlaneCandidate>()
        var horizCount = 0
        var vertCount = 0

        for ((idx, plane) in allPlanes.withIndex()) {
            if (plane.trackingState != TrackingState.TRACKING || plane.subsumedBy != null) continue
            val isVert = plane.type == Plane.Type.VERTICAL
            if (isVert) vertCount++ else horizCount++

            val pose = plane.centerPose
            val yAxis = pose.yAxis
            candidates.add(
                SpatialMath.DetectedPlaneCandidate(
                    id = if (isVert) "V$idx" else "H$idx",
                    center = Vec3(pose.tx(), pose.ty(), pose.tz()),
                    normal = SpatialMath.normalize(Vec3(yAxis[0], yAxis[1], yAxis[2])),
                    isVertical = isVert,
                    extentX = plane.extentX,
                    extentZ = plane.extentZ
                )
            )
        }

        var ambientGain = 1.0f
        var lightDir = Vec3(0f, -1f, -0.4f)
        val estimate = frame.lightEstimate
        if (estimate.state == LightEstimate.State.VALID) {
            if (settings.enableEnvironmentalHdr) {
                val intensity = estimate.environmentalHdrMainLightIntensity
                val dir = estimate.environmentalHdrMainLightDirection
                ambientGain = max(0.35f, (intensity[0] + intensity[1] + intensity[2]) / 3f)
                lightDir = SpatialMath.normalize(Vec3(dir[0], dir[1], dir[2]))
            } else {
                ambientGain = max(0.35f, estimate.pixelIntensity * 1.4f)
            }
        }

        val telemetry = ArTelemetryState(
            isArCoreAvailable = true,
            isStudioFallbackActive = false,
            isDepthSupported = lastCapabilities.supportsAutomaticDepth,
            isRawDepthSupported = lastCapabilities.supportsRawDepth,
            trackingStateLabel = trackingLabel,
            detectedPlaneCount = candidates.size,
            horizontalPlaneCount = horizCount,
            verticalPlaneCount = vertCount,
            ambientIntensityGain = ambientGain,
            primaryLightDirection = lightDir
        )

        return telemetry to candidates
    }

    fun currentCameraPose(): SpatialPose? {
        val pose = latestFrame?.camera?.displayOrientedPose ?: return null
        return SpatialPose(
            position = Vec3(pose.tx(), pose.ty(), pose.tz()),
            rotation = Quat(pose.qx(), pose.qy(), pose.qz(), pose.qw())
        )
    }

    fun currentCameraForward(): Vec3? {
        val pose = latestFrame?.camera?.displayOrientedPose ?: return null
        // ARCore camera looks along -Z in camera local space
        val z = pose.zAxis
        return SpatialMath.normalize(Vec3(-z[0], -z[1], -z[2]))
    }

    private fun resolveDepthMode(
        mode: OcclusionMode,
        caps: ArHardwareCapabilities
    ): Config.DepthMode = when (mode) {
        OcclusionMode.OFF -> Config.DepthMode.DISABLED
        OcclusionMode.RAW -> when {
            caps.supportsRawDepth -> Config.DepthMode.RAW_DEPTH_ONLY
            caps.supportsAutomaticDepth -> Config.DepthMode.AUTOMATIC
            else -> Config.DepthMode.DISABLED
        }
        OcclusionMode.SMOOTH -> when {
            caps.supportsAutomaticDepth -> Config.DepthMode.AUTOMATIC
            else -> Config.DepthMode.DISABLED
        }
    }
}
