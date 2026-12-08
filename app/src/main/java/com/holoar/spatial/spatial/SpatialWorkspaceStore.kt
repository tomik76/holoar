package com.holoar.spatial.spatial

import android.content.Context
import com.holoar.spatial.model.PersistedWorkspace
import com.holoar.spatial.model.SpatialPose
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Abstraction for local and future cloud/XR spatial anchor persistence
 * (e.g., ARCore Cloud Anchors or Android XR androidx.xr.scenecore SpatialEntity anchors).
 */
interface SpatialAnchorProvider {
    suspend fun resolvePersistedPose(anchorId: String): SpatialPose?
    suspend fun hostAnchor(windowId: String, pose: SpatialPose): String?
}

/**
 * Local-only default anchor provider used until Cloud Anchors or Android XR runtime is enabled.
 */
class LocalSpatialAnchorProvider : SpatialAnchorProvider {
    override suspend fun resolvePersistedPose(anchorId: String): SpatialPose? = null
    override suspend fun hostAnchor(windowId: String, pose: SpatialPose): String? = "local-$windowId"
}

/**
 * Persistence store for multi-window layout, URLs, curvature, and AR Pro settings.
 */
interface WorkspacePersistence {
    fun loadWorkspace(): PersistedWorkspace?
    fun saveWorkspace(workspace: PersistedWorkspace)
    fun clearWorkspace()
}

class SpatialWorkspaceStore(
    context: Context,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
) : WorkspacePersistence {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadWorkspace(): PersistedWorkspace? {
        val raw = prefs.getString(KEY_WORKSPACE_JSON, null) ?: return null
        return runCatching { json.decodeFromString<PersistedWorkspace>(raw) }.getOrNull()
    }

    override fun saveWorkspace(workspace: PersistedWorkspace) {
        val encoded = json.encodeToString(workspace)
        prefs.edit().putString(KEY_WORKSPACE_JSON, encoded).apply()
    }

    override fun clearWorkspace() {
        prefs.edit().remove(KEY_WORKSPACE_JSON).apply()
    }

    companion object {
        private const val PREFS_NAME = "holoar_workspace"
        private const val KEY_WORKSPACE_JSON = "workspace_v1"
    }
}
