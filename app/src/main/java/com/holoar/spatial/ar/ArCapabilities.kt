package com.holoar.spatial.ar

import android.content.Context
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session

/**
 * Runtime hardware capability probe for ARCore, Depth API, Raw Depth, and Environmental HDR.
 */
data class ArHardwareCapabilities(
    val isArCoreSupported: Boolean,
    val isTransientCheck: Boolean,
    val supportsAutomaticDepth: Boolean = false,
    val supportsRawDepth: Boolean = false
)

object ArCapabilities {

    fun checkAvailability(context: Context): ArHardwareCapabilities {
        val availability = runCatching {
            ArCoreApk.getInstance().checkAvailability(context)
        }.getOrNull() ?: return ArHardwareCapabilities(
            isArCoreSupported = false,
            isTransientCheck = false
        )

        return ArHardwareCapabilities(
            isArCoreSupported = availability.isSupported,
            isTransientCheck = availability.isTransient
        )
    }

    fun inspectSessionCapabilities(session: Session): ArHardwareCapabilities {
        val autoDepth = runCatching {
            session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
        }.getOrDefault(false)
        val rawDepth = runCatching {
            session.isDepthModeSupported(Config.DepthMode.RAW_DEPTH_ONLY)
        }.getOrDefault(false)

        return ArHardwareCapabilities(
            isArCoreSupported = true,
            isTransientCheck = false,
            supportsAutomaticDepth = autoDepth,
            supportsRawDepth = rawDepth
        )
    }
}
