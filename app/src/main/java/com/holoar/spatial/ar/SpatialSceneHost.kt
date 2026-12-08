package com.holoar.spatial.ar

import android.graphics.Bitmap
import android.opengl.Matrix
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.google.android.filament.Box as FilamentBox
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.LightManager
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.VertexBuffer
import com.google.ar.core.Frame
import com.google.ar.core.InstantPlacementPoint
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.holoar.spatial.browser.WebSurfaceRegistry
import com.holoar.spatial.model.ArProSettings
import com.holoar.spatial.model.InteractionMode
import com.holoar.spatial.model.PlacementMode
import com.holoar.spatial.model.SpatialBrowserWindow
import com.holoar.spatial.model.SpatialPose
import com.holoar.spatial.model.Vec3
import com.holoar.spatial.spatial.CurvedScreenMesh
import com.holoar.spatial.spatial.SpatialMath
import com.holoar.spatial.spatial.SpatialMath.minus
import com.holoar.spatial.spatial.SpatialMath.plus
import com.holoar.spatial.spatial.SpatialMath.times
import io.github.sceneview.SceneView
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.ar.rememberARCameraNode
import io.github.sceneview.rememberScene
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Dual-mode 3D spatial host rendering holographic 3D WebView screens:
 * - ARCore Passthrough mode via SceneView 4.x `ARSceneView` (Depth, HDR Light, Planes, Instant Placement)
 * - 3D Spatial Studio Preview fallback via SceneView 4.x `SceneView` with virtual spatial floor grid
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SpatialSceneHost(
    windows: List<SpatialBrowserWindow>,
    activeWindowId: String?,
    interactionMode: InteractionMode,
    arProSettings: ArProSettings,
    useStudioFallback: Boolean,
    arSessionManager: ArSessionManager,
    webSurfaceRegistry: WebSurfaceRegistry,
    onArFrameTelemetry: (Session, Frame) -> Unit,
    onSelectWindow: (String) -> Unit,
    onUpdateWindowPose: (String, SpatialPose, Boolean) -> Unit,
    onUpdateWindowScale: (String, Float) -> Unit,
    onArSessionError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)

    var viewportWidth by remember { mutableIntStateOf(1) }
    var viewportHeight by remember { mutableIntStateOf(1) }
    var activeCameraRef by remember { mutableStateOf<Camera?>(null) }

    val depthHeatmapRenderer = remember { DepthHeatmapRenderer() }
    var depthHeatmapBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val currentWindows by rememberUpdatedState(windows)
    val currentInteractionMode by rememberUpdatedState(interactionMode)
    val currentSettings by rememberUpdatedState(arProSettings)
    val currentActiveId by rememberUpdatedState(activeWindowId)

    // Gesture state for direct 3D manipulation vs WebView touch forwarding
    val touchTracker = remember { DynamicTouchState() }

    // Sync active browser surfaces and dispose on unmount
    DisposableEffect(engine) {
        onDispose {
            webSurfaceRegistry.disposeAll()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                viewportWidth = size.width.coerceAtLeast(1)
                viewportHeight = size.height.coerceAtLeast(1)
            }
            .pointerInteropFilter { event ->
                handleSpatialPointerEvent(
                    event = event,
                    camera = activeCameraRef,
                    viewWidth = viewportWidth,
                    viewHeight = viewportHeight,
                    windows = currentWindows,
                    activeWindowId = currentActiveId,
                    interactionMode = currentInteractionMode,
                    arSessionManager = arSessionManager,
                    useStudioFallback = useStudioFallback,
                    webSurfaceRegistry = webSurfaceRegistry,
                    tracker = touchTracker,
                    onSelectWindow = onSelectWindow,
                    onUpdateWindowPose = onUpdateWindowPose,
                    onUpdateWindowScale = onUpdateWindowScale
                )
            }
    ) {
       if (!useStudioFallback) {
            val arScene = rememberScene(engine)
            val arCameraNode = rememberARCameraNode(engine)

            ARSceneView(
                modifier = Modifier.fillMaxSize(),
                engine = engine,
                scene = arScene,
                cameraNode = arCameraNode,
                modelLoader = modelLoader,
                materialLoader = materialLoader,
                planeRenderer = arProSettings.showPlaneGrid,
                sessionConfiguration = { session, config ->
                    arSessionManager.configureSession(session, config, currentSettings)
                },
                onSessionFailed = { ex ->
                    onArSessionError(ex.localizedMessage ?: "ARCore session error")
                },
                onSessionUpdated = { session, frame ->
                    onArFrameTelemetry(session, frame)
                    if (currentSettings.showDepthHeatmap) {
                        depthHeatmapRenderer.tryRenderHeatmap(
                            frame = frame,
                            mode = currentSettings.occlusionMode
                        )?.let { bmp ->
                            depthHeatmapBitmap = bmp
                        }
                    } else if (depthHeatmapBitmap != null) {
                        depthHeatmapBitmap = null
                    }
                    updateFollowGazeWindows(
                        windows = currentWindows,
                        arSessionManager = arSessionManager,
                        camera = arCameraNode.camera,
                        onUpdateWindowPose = onUpdateWindowPose
                    )
                }
            ) {
                SideEffect {
                    activeCameraRef = arCameraNode.camera
                }
                RenderSpatialBrowserWindows(
                    engine = engine,
                    scene = arScene,
                    materialLoader = materialLoader,
                    windows = currentWindows,
                    activeWindowId = currentActiveId,
                    webSurfaceRegistry = webSurfaceRegistry
                )
            }
        } else {
            val studioScene = rememberScene(engine)
            val studioCameraNode = rememberCameraNode(engine) {
                position = io.github.sceneview.math.Position(0f, 0.25f, 0.45f)
            }
            val cameraManipulator = rememberCameraManipulator()
            val allowOrbit = interactionMode == InteractionMode.ARRANGE &&
                touchTracker.arrangingWindowId == null

            SceneView(
                modifier = Modifier.fillMaxSize(),
                engine = engine,
                scene = studioScene,
                modelLoader = modelLoader,
                materialLoader = materialLoader,
                cameraNode = studioCameraNode,
                cameraManipulator = if (allowOrbit) cameraManipulator else null,
                onFrame = { _ ->
                    updateFollowGazeWindows(
                        windows = currentWindows,
                        arSessionManager = null,
                        camera = studioCameraNode.camera,
                        onUpdateWindowPose = onUpdateWindowPose
                    )
                }
            ) {
                SideEffect {
                    activeCameraRef = studioCameraNode.camera
                }

                StudioSpatialEnvironment(
                    engine = engine,
                    scene = studioScene,
                    materialLoader = materialLoader
                )

                RenderSpatialBrowserWindows(
                    engine = engine,
                    scene = studioScene,
                    materialLoader = materialLoader,
                    windows = currentWindows,
                    activeWindowId = currentActiveId,
                    webSurfaceRegistry = webSurfaceRegistry
                )
            }
        }

        val heatmap = depthHeatmapBitmap
        if (arProSettings.showDepthHeatmap && heatmap != null && !useStudioFallback) {
            Image(
                bitmap = heatmap.asImageBitmap(),
                contentDescription = "Depth Heatmap",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 72.dp, end = 16.dp)
                    .size(width = 128.dp, height = 96.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
    }
}

@Composable
private fun RenderSpatialBrowserWindows(
    engine: Engine,
    scene: Scene,
    materialLoader: MaterialLoader,
    windows: List<SpatialBrowserWindow>,
    activeWindowId: String?,
    webSurfaceRegistry: WebSurfaceRegistry
) {
    val activeIds = remember(windows) { windows.map { it.id }.toSet() }
    DisposableEffect(activeIds) {
        webSurfaceRegistry.removeMissing(activeIds)
        onDispose { }
    }

    val activeBezelMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = Color(0xFF00E5FF),
            metallic = 0.75f,
            roughness = 0.22f,
            reflectance = 0.6f
        )
    }
    val inactiveBezelMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = Color(0xFF334B6E),
            metallic = 0.55f,
            roughness = 0.35f,
            reflectance = 0.4f
        )
    }

    DisposableEffect(materialLoader) {
        onDispose {
            runCatching { materialLoader.destroyMaterialInstance(activeBezelMaterial) }
            runCatching { materialLoader.destroyMaterialInstance(inactiveBezelMaterial) }
        }
    }

    windows.forEach { window ->
        androidx.compose.runtime.key(window.id) {
            val isActive = window.id == activeWindowId
            var spawned by remember(window.id) { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(window.id) {
                spawned = true
            }
            val animatedScale by animateFloatAsState(
                targetValue = if (spawned) window.scale else 0.15f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 280f),
                label = "windowSpawnScale"
            )

            val mesh = remember(window.id, engine, scene) {
                val webSurface = webSurfaceRegistry.ensureSurface(window, engine, materialLoader)
                CurvedScreenMesh(
                    engine = engine,
                    scene = scene,
                    screenMaterial = webSurface.materialInstance,
                    bezelMaterial = if (isActive) activeBezelMaterial else inactiveBezelMaterial
                )
            }

            webSurfaceRegistry.syncWindowControls(window)
            mesh.updateCurvature(window.curvature)
            mesh.setVisible(!window.isPoppedOut2D)
            mesh.setWorldTransform(
                SpatialMath.poseToColumnMajorMatrix(
                    pose = window.pose,
                    uniformScale = animatedScale
                )
            )

            DisposableEffect(mesh) {
                onDispose {
                    mesh.destroy()
                }
            }
        }
    }
}

@Composable
private fun StudioSpatialEnvironment(
    engine: Engine,
    scene: Scene,
    materialLoader: MaterialLoader
) {
    val gridMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = Color(0xFF123654),
            metallic = 0.1f,
            roughness = 0.7f,
            reflectance = 0.2f
        )
    }

    DisposableEffect(engine, scene, gridMaterial) {
        val lightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.98f, 0.96f)
            .intensity(90_000f)
            .direction(0.25f, -0.85f, -0.45f)
            .castShadows(true)
            .build(engine, lightEntity)
        scene.addEntity(lightEntity)

        val lines = 21
        val halfExtent = 5.0f
        val step = (halfExtent * 2f) / (lines - 1)
        val vertexCount = lines * 4
        val floatBuf = ByteBuffer.allocateDirect(vertexCount * 3 * 4).order(ByteOrder.nativeOrder())
        val fb = floatBuf.asFloatBuffer()
        val floorY = -0.75f

        for (i in 0 until lines) {
            val coord = -halfExtent + i * step
            fb.put(coord); fb.put(floorY); fb.put(-halfExtent)
            fb.put(coord); fb.put(floorY); fb.put(halfExtent)
            fb.put(-halfExtent); fb.put(floorY); fb.put(coord)
            fb.put(halfExtent); fb.put(floorY); fb.put(coord)
        }
        floatBuf.rewind()

        val vb = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(vertexCount)
            .attribute(
                VertexBuffer.VertexAttribute.POSITION,
                0,
                VertexBuffer.AttributeType.FLOAT3,
                0,
                12
            )
            .build(engine)
        vb.setBufferAt(engine, 0, floatBuf)

        val indices = ByteBuffer.allocateDirect(vertexCount * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until vertexCount) {
            indices.putShort(i.toShort())
        }
        indices.flip()
        val ib = IndexBuffer.Builder()
            .indexCount(vertexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, indices)

        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(FilamentBox(0f, floorY, 0f, halfExtent, 0.05f, halfExtent))
            .geometry(0, RenderableManager.PrimitiveType.LINES, vb, ib)
            .material(0, gridMaterial)
            .culling(false)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, entity)

        scene.addEntity(entity)

       onDispose {
            scene.removeEntity(lightEntity)
            engine.destroyEntity(lightEntity)
            EntityManager.get().destroy(lightEntity)

            scene.removeEntity(entity)
            engine.destroyEntity(entity)
            EntityManager.get().destroy(entity)
            engine.destroyVertexBuffer(vb)
            engine.destroyIndexBuffer(ib)
            runCatching { materialLoader.destroyMaterialInstance(gridMaterial) }
        }
    }
}

private fun updateFollowGazeWindows(
    windows: List<SpatialBrowserWindow>,
    arSessionManager: ArSessionManager?,
    camera: Camera?,
    onUpdateWindowPose: (String, SpatialPose, Boolean) -> Unit
) {
    val followWindows = windows.filter { it.placementMode == PlacementMode.FOLLOW_GAZE }
    if (followWindows.isEmpty()) return

    val camPos: Vec3
    val camFwd: Vec3
    val arPos = arSessionManager?.currentCameraPose()?.position
    val arFwd = arSessionManager?.currentCameraForward()
    if (arPos != null && arFwd != null) {
        camPos = arPos
        camFwd = arFwd
    } else if (camera != null) {
        val m = FloatArray(16)
        camera.getModelMatrix(m)
        camPos = Vec3(m[12], m[13], m[14])
        camFwd = SpatialMath.normalize(Vec3(-m[8], -m[9], -m[10]))
    } else {
        return
    }

    for (w in followWindows) {
        val next = SpatialMath.computeFollowGazePose(
            currentPose = w.pose,
            cameraPosition = camPos,
            cameraForward = camFwd,
            distanceMeters = w.distanceMeters,
            smoothingAlpha = 0.08f
        )
        onUpdateWindowPose(w.id, next, false)
    }
}

private fun computeCameraRay(
    camera: Camera,
    touchX: Float,
    touchY: Float,
    viewWidth: Int,
    viewHeight: Int
): SpatialMath.Ray? {
    if (viewWidth <= 0 || viewHeight <= 0) return null
    val model = FloatArray(16)
    val view = FloatArray(16)
    val projD = DoubleArray(16)
    camera.getModelMatrix(model)
    camera.getViewMatrix(view)
    camera.getProjectionMatrix(projD)
    val proj = FloatArray(16) { projD[it].toFloat() }

    val vp = FloatArray(16)
    val invVp = FloatArray(16)
    Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
    if (!Matrix.invertM(invVp, 0, vp, 0)) return null

    val ndcX = (2f * touchX / viewWidth.toFloat()) - 1f
    val ndcY = 1f - (2f * touchY / viewHeight.toFloat())
    val clipPoint = floatArrayOf(ndcX, ndcY, 0.5f, 1f)
    val worldPoint = FloatArray(4)
    Matrix.multiplyMV(worldPoint, 0, invVp, 0, clipPoint, 0)
    if (abs(worldPoint[3]) < 1e-6f) return null

    val invW = 1f / worldPoint[3]
    val target = Vec3(worldPoint[0] * invW, worldPoint[1] * invW, worldPoint[2] * invW)
    val origin = Vec3(model[12], model[13], model[14])
    val camForward = SpatialMath.normalize(Vec3(-model[8], -model[9], -model[10]))
    var dir = SpatialMath.normalize(target - origin)
    if (SpatialMath.dot(dir, camForward) < 0f) {
        dir = dir * -1f
    }
    return SpatialMath.Ray(origin = origin, direction = dir)
}

private fun raycastWindows(
    ray: SpatialMath.Ray,
    windows: List<SpatialBrowserWindow>
): SpatialMath.ScreenHitResult? {
    var closest: SpatialMath.ScreenHitResult? = null
    for (w in windows) {
        if (w.isPoppedOut2D) continue
        val hit = SpatialMath.intersectScreen(
            windowId = w.id,
            ray = ray,
            pose = w.pose,
            scale = w.scale,
            curvature = w.curvature
        ) ?: continue
        if (closest == null || hit.distanceAlongRay < closest.distanceAlongRay) {
            closest = hit
        }
    }
    return closest
}

private fun handleSpatialPointerEvent(
    event: MotionEvent,
    camera: Camera?,
    viewWidth: Int,
    viewHeight: Int,
    windows: List<SpatialBrowserWindow>,
    activeWindowId: String?,
    interactionMode: InteractionMode,
    arSessionManager: ArSessionManager,
    useStudioFallback: Boolean,
    webSurfaceRegistry: WebSurfaceRegistry,
    tracker: DynamicTouchState,
    onSelectWindow: (String) -> Unit,
    onUpdateWindowPose: (String, SpatialPose, Boolean) -> Unit,
    onUpdateWindowScale: (String, Float) -> Unit
): Boolean {
    val cam = camera ?: return false
    val action = event.actionMasked

    // Two-finger pinch-to-scale on active or arranged window
    if (event.pointerCount >= 2) {
        val span = hypot(
            (event.getX(0) - event.getX(1)).toDouble(),
            (event.getY(0) - event.getY(1)).toDouble()
        ).toFloat()
        val targetId = tracker.arrangingWindowId ?: activeWindowId ?: windows.firstOrNull()?.id
        val targetWindow = windows.firstOrNull { it.id == targetId }
        if (targetWindow != null) {
            if (action == MotionEvent.ACTION_POINTER_DOWN || tracker.lastPinchSpan <= 1f) {
                tracker.lastPinchSpan = span
            } else if (action == MotionEvent.ACTION_MOVE && span > 1f) {
                val ratio = span / tracker.lastPinchSpan
                tracker.lastPinchSpan = span
                onUpdateWindowScale(targetWindow.id, targetWindow.scale * ratio)
            }
        }
        // Cancel any active WebView touch when pinching
        tracker.interactingWindowId?.let { id ->
            webSurfaceRegistry.get(id)?.dispatchTouch(MotionEvent.ACTION_CANCEL, 0.5f, 0.5f)
            tracker.interactingWindowId = null
        }
        return true
    }

    val touchX = event.x
    val touchY = event.y

    when (action) {
        MotionEvent.ACTION_DOWN -> {
            tracker.lastPinchSpan = 0f

            val ray = computeCameraRay(cam, touchX, touchY, viewWidth, viewHeight) ?: return false
            val hit = raycastWindows(ray, windows) ?: return false
            onSelectWindow(hit.windowId)

            val shouldArrange = interactionMode == InteractionMode.ARRANGE ||
                hit.region == SpatialMath.HitRegion.TITLE_BEZEL

            if (shouldArrange) {
                tracker.arrangingWindowId = hit.windowId
                tracker.interactingWindowId = null
                tracker.dragDepthMeters = hit.distanceAlongRay.coerceIn(0.6f, 4.0f)
                return true
            } else {
                tracker.interactingWindowId = hit.windowId
                tracker.arrangingWindowId = null
                webSurfaceRegistry.get(hit.windowId)?.dispatchTouch(MotionEvent.ACTION_DOWN, hit.u, hit.v)
                return true
            }
        }

        MotionEvent.ACTION_MOVE -> {
            val interactId = tracker.interactingWindowId
            if (interactId != null) {
                val win = windows.firstOrNull { it.id == interactId } ?: return false
                val ray = computeCameraRay(cam, touchX, touchY, viewWidth, viewHeight)
                val hit = if (ray != null) {
                    SpatialMath.intersectScreen(win.id, ray, win.pose, win.scale, win.curvature)
                } else null
                if (hit != null) {
                    webSurfaceRegistry.get(interactId)?.dispatchTouch(MotionEvent.ACTION_MOVE, hit.u, hit.v)
                }
                return true
            }

            val arrangeId = tracker.arrangingWindowId
            if (arrangeId != null) {
                val win = windows.firstOrNull { it.id == arrangeId } ?: return false
                val ray = computeCameraRay(cam, touchX, touchY, viewWidth, viewHeight) ?: return true
                val movedPose = computeDraggedPose(
                    touchX = touchX,
                    touchY = touchY,
                    ray = ray,
                    dragDepthMeters = tracker.dragDepthMeters,
                    currentPose = win.pose,
                    arSessionManager = if (useStudioFallback) null else arSessionManager
                )
                onUpdateWindowPose(win.id, movedPose, false)
                return true
            }
            return false
        }

        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
            tracker.lastPinchSpan = 0f
            val interactId = tracker.interactingWindowId
            if (interactId != null) {
                val win = windows.firstOrNull { it.id == interactId }
                val ray = computeCameraRay(cam, touchX, touchY, viewWidth, viewHeight)
                val hit = if (win != null && ray != null) {
                    SpatialMath.intersectScreen(win.id, ray, win.pose, win.scale, win.curvature)
                } else null
                val u = hit?.u ?: 0.5f
                val v = hit?.v ?: 0.5f
                webSurfaceRegistry.get(interactId)?.dispatchTouch(action, u, v)
                tracker.interactingWindowId = null
                return true
            }

            val arrangeId = tracker.arrangingWindowId
            if (arrangeId != null) {
                val win = windows.firstOrNull { it.id == arrangeId }
                if (win != null) {
                    onUpdateWindowPose(win.id, win.pose, true)
                }
                tracker.arrangingWindowId = null
                return true
            }
            return false
        }
    }
    return false
}

private fun computeDraggedPose(
    touchX: Float,
    touchY: Float,
    ray: SpatialMath.Ray,
    dragDepthMeters: Float,
    currentPose: SpatialPose,
    arSessionManager: ArSessionManager?
): SpatialPose {
    val frame = arSessionManager?.latestFrame
    if (frame != null && frame.camera.trackingState == TrackingState.TRACKING) {
        val planeHit = runCatching {
            frame.hitTest(touchX, touchY).firstOrNull { hitResult ->
                val trackable = hitResult.trackable
                trackable is Plane && trackable.trackingState == TrackingState.TRACKING &&
                    trackable.isPoseInPolygon(hitResult.hitPose)
            }
        }.getOrNull()

        if (planeHit != null) {
            val plane = planeHit.trackable as Plane
            val hp = planeHit.hitPose
            val pos = Vec3(hp.tx(), hp.ty(), hp.tz())
            return if (plane.type == Plane.Type.VERTICAL) {
                val yAxis = hp.yAxis
                val normal = SpatialMath.normalize(Vec3(yAxis[0], 0f, yAxis[2]))
                SpatialPose(pos + (normal * 0.04f), SpatialMath.lookRotation(normal))
            } else {
                val lifted = Vec3(pos.x, pos.y + 0.42f, pos.z)
                val toCam = SpatialMath.normalize(
                    Vec3(ray.origin.x - lifted.x, 0f, ray.origin.z - lifted.z)
                )
                SpatialPose(lifted, SpatialMath.lookRotation(toCam))
            }
        }

        val instantHit = runCatching {
            frame.hitTestInstantPlacement(touchX, touchY, dragDepthMeters).firstOrNull { hitResult ->
                val trackable = hitResult.trackable
                trackable is InstantPlacementPoint && trackable.trackingState == TrackingState.TRACKING
            }
        }.getOrNull()

        if (instantHit != null) {
            val hp = instantHit.hitPose
            val pos = Vec3(hp.tx(), hp.ty() + 0.25f, hp.tz())
            val toCam = SpatialMath.normalize(Vec3(ray.origin.x - pos.x, 0f, ray.origin.z - pos.z))
            return SpatialPose(pos, SpatialMath.lookRotation(toCam))
        }
    }

    val newPos = ray.origin + (ray.direction * dragDepthMeters)
    val toCam = SpatialMath.normalize(Vec3(ray.origin.x - newPos.x, 0f, ray.origin.z - newPos.z))
    return currentPose.copy(
        position = newPos,
        rotation = SpatialMath.lookRotation(toCam)
    )
}

private class DynamicTouchState {
    var interactingWindowId: String? = null
    var arrangingWindowId: String? = null
    var lastPinchSpan = 0f
    var dragDepthMeters = 1.6f
}
