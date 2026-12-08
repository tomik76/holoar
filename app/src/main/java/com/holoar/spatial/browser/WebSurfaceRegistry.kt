package com.holoar.spatial.browser

import android.content.Context
import com.google.android.filament.Engine
import com.holoar.spatial.model.SpatialBrowserWindow
import com.holoar.spatial.model.WebInputFocusState
import io.github.sceneview.loaders.MaterialLoader

/**
 * Coordinates lifecycle-safe VirtualDisplayWebSurface instances for all active 3D browser windows.
 */
class WebSurfaceRegistry(
    private val context: Context,
    private val onWindowWebState: (
        windowId: String,
        url: String,
        title: String,
        isLoading: Boolean,
        progress: Int,
        canBack: Boolean,
        canForward: Boolean
    ) -> Unit,
    private val onInputFocused: (WebInputFocusState) -> Unit,
    private val onInputBlurred: (String) -> Unit
) {
    private val surfaces = linkedMapOf<String, VirtualDisplayWebSurface>()
    private var attachedEngine: Engine? = null

    fun ensureSurface(
        window: SpatialBrowserWindow,
        engine: Engine,
        materialLoader: MaterialLoader
    ): VirtualDisplayWebSurface {
        if (attachedEngine != null && attachedEngine !== engine) {
            disposeAll()
        }
        attachedEngine = engine

        return surfaces.getOrPut(window.id) {
            VirtualDisplayWebSurface(
                context = context,
                engine = engine,
                materialLoader = materialLoader,
                windowId = window.id,
                initialUrl = window.url,
                onStateChanged = { url, title, isLoading, progress, canBack, canForward ->
                    onWindowWebState(window.id, url, title, isLoading, progress, canBack, canForward)
                },
                onInputFocused = onInputFocused,
                onInputBlurred = onInputBlurred
            )
        }
    }

    fun get(windowId: String): VirtualDisplayWebSurface? = surfaces[windowId]

    fun syncWindowControls(window: SpatialBrowserWindow) {
        val surface = surfaces[window.id] ?: return
        surface.setDesktopMode(window.isDesktopMode)
        surface.setZoomPercent(window.zoomPercent)
        surface.setMuted(window.isMuted)
    }

    fun removeMissing(activeIds: Set<String>) {
        val toRemove = surfaces.keys.filter { it !in activeIds }
        for (id in toRemove) {
            surfaces.remove(id)?.destroy()
        }
    }

    fun disposeAll() {
        val all = surfaces.values.toList()
        surfaces.clear()
        attachedEngine = null
        for (surface in all) {
            surface.destroy()
        }
    }
}
