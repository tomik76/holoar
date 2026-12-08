package com.holoar.spatial
import androidx.compose.ui.platform.LocalResources
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.ArCoreApk
import com.holoar.spatial.ar.ArCapabilities
import com.holoar.spatial.ar.ArSessionManager
import com.holoar.spatial.ar.SpatialSceneHost
import com.holoar.spatial.browser.WebSurfaceRegistry
import com.holoar.spatial.model.PlacementMode
import com.holoar.spatial.model.Vec3
import com.holoar.spatial.spatial.SpatialWorkspaceStore
import com.holoar.spatial.ui.hud.ArProDrawer
import com.holoar.spatial.ui.hud.BrowserChromeBar
import com.holoar.spatial.ui.hud.HolographicSpatialDock
import com.holoar.spatial.ui.hud.ImeVoiceInputOverlay
import com.holoar.spatial.ui.hud.PopOut2DBrowserOverlay
import com.holoar.spatial.ui.theme.HoloArTheme
import com.holoar.spatial.ui.theme.HoloCyan
import com.holoar.spatial.ui.theme.HoloGlassBorder
import com.holoar.spatial.ui.theme.HoloPanelBg
import com.holoar.spatial.viewmodel.SpatialWorkspaceViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SpatialWorkspaceViewModel by viewModels {
        SpatialWorkspaceViewModel.Factory(SpatialWorkspaceStore(applicationContext))
    }

    private var arInstallRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            HoloArTheme {
                HoloArRootScreen(
                    viewModel = viewModel,
                    onRequestArCoreInstall = {
                        if (!arInstallRequested) {
                            arInstallRequested = true
                            runCatching {
                                ArCoreApk.getInstance().requestInstall(this, true)
                            }
                        }
                    }
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.persistNow()
    }
}

@Composable
private fun HoloArRootScreen(
    viewModel: SpatialWorkspaceViewModel,
    onRequestArCoreInstall: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var userChoseStudioPreview by remember { mutableStateOf(false) }
    var isArCoreSupported by remember { mutableStateOf(true) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            userChoseStudioPreview = true
        }
    }

    // Probe ARCore availability (handling transient check)
    LaunchedEffect(hasCameraPermission) {
        fun probe() {
            val caps = ArCapabilities.checkAvailability(context)
            if (caps.isTransientCheck) {
                Handler(Looper.getMainLooper()).postDelayed({ probe() }, 250L)
            } else {
                isArCoreSupported = caps.isArCoreSupported
                if (caps.isArCoreSupported && hasCameraPermission) {
                    onRequestArCoreInstall()
                } else if (!caps.isArCoreSupported) {
                    viewModel.setStudioFallbackActive(
                        isStudio = true,
                        banner = resources.getString(R.string.arcore_install_notice)
                    )
                }
            }
        }
        probe()
    }

    val useStudioFallback = uiState.arProSettings.forceStudioPreview ||
        !isArCoreSupported ||
        userChoseStudioPreview ||
        !hasCameraPermission

    val arSessionManager = remember { ArSessionManager() }
    val webSurfaceRegistry = remember(context) {
        WebSurfaceRegistry(
            context = context,
            onWindowWebState = { id, url, title, loading, progress, canBack, canForward ->
                viewModel.updateWebState(id, url, title, loading, progress, canBack, canForward)
            },
            onInputFocused = { focusState -> viewModel.onWebInputFocused(focusState) },
            onInputBlurred = { windowId -> viewModel.onWebInputBlurred(windowId) }
        )
    }

    val currentCameraOrigin: () -> Vec3 = {
        arSessionManager.currentCameraPose()?.position ?: Vec3(0f, 0.25f, 0.45f)
    }
    val currentCameraForward: () -> Vec3 = {
        arSessionManager.currentCameraForward() ?: Vec3(0f, 0f, -1f)
    }

    if (!hasCameraPermission && !userChoseStudioPreview) {
        PermissionGateScreen(
            onEnableAr = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onLaunchStudio = {
                userChoseStudioPreview = true
                viewModel.setStudioFallbackActive(isStudio = true)
            }
        )
        return
    }

    val activeWindow = uiState.activeWindow

    Box(modifier = Modifier.fillMaxSize()) {
        SpatialSceneHost(
            windows = uiState.windows,
            activeWindowId = uiState.activeWindowId,
            interactionMode = uiState.interactionMode,
            arProSettings = uiState.arProSettings,
            useStudioFallback = useStudioFallback,
            arSessionManager = arSessionManager,
            webSurfaceRegistry = webSurfaceRegistry,
            onArFrameTelemetry = { session, frame ->
                val (telemetry, planes) = arSessionManager.onFrameUpdated(
                    session = session,
                    frame = frame,
                    settings = uiState.arProSettings
                )
                viewModel.updateArTelemetry(telemetry, planes)
            },
            onSelectWindow = viewModel::selectWindow,
            onUpdateWindowPose = viewModel::updateWindowPose,
            onUpdateWindowScale = viewModel::updateWindowScale,
            onArSessionError = { err ->
                viewModel.setStudioFallbackActive(isStudio = true, banner = err)
            }
        )

        // Top floating browser chrome bar (~8% top margin)
        BrowserChromeBar(
            windows = uiState.windows,
            activeWindow = activeWindow,
            isStudioMode = useStudioFallback,
            onSelectWindow = viewModel::selectWindow,
            onOpenOmnibox = { viewModel.setOmniboxOpen(true) },
            onBack = { activeWindow?.let { webSurfaceRegistry.get(it.id)?.goBack() } },
            onForward = { activeWindow?.let { webSurfaceRegistry.get(it.id)?.goForward() } },
            onReloadOrStop = {
                activeWindow?.let { webSurfaceRegistry.get(it.id)?.reloadOrStop(it.isLoading) }
            },
            onToggleDesktopUa = { activeWindow?.let { viewModel.toggleDesktopMode(it.id) } },
            onZoomIn = { activeWindow?.let { viewModel.adjustZoom(it.id, 15) } },
            onZoomOut = { activeWindow?.let { viewModel.adjustZoom(it.id, -15) } },
            onToggleMute = { activeWindow?.let { viewModel.toggleMute(it.id) } },
            onTogglePopOut2D = { activeWindow?.let { viewModel.togglePopOut2D(it.id) } },
            onDuplicateWindow = {
                viewModel.duplicateActiveWindow(currentCameraOrigin(), currentCameraForward())
            },
            onCloseWindow = viewModel::closeWindow,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
        )

        // Bottom floating spatial dock
        HolographicSpatialDock(
            activeWindow = activeWindow,
            interactionMode = uiState.interactionMode,
            onNewBrowser = {
                viewModel.spawnBrowserWindow(
                    initialUrl = "https://www.google.com",
                    cameraPos = currentCameraOrigin(),
                    cameraForward = currentCameraForward()
                )
            },
            onToggleInteractionMode = viewModel::toggleInteractionMode,
            onCurvatureChange = { curve ->
                activeWindow?.let { viewModel.updateWindowCurvature(it.id, curve) }
            },
            onDistanceChange = { dist ->
                activeWindow?.let {
                    viewModel.updateWindowDistance(
                        windowId = it.id,
                        distanceMeters = dist,
                        cameraPos = currentCameraOrigin(),
                        cameraForward = currentCameraForward()
                    )
                }
            },
            onScaleChange = { scale ->
                activeWindow?.let { viewModel.updateWindowScale(it.id, scale) }
            },
            onSnapToWall = { viewModel.snapActiveWindow(currentCameraOrigin()) },
            onLevelUpright = viewModel::levelActiveWindowUpright,
            onOpenArPro = { viewModel.setArProDrawerOpen(true) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
        )

        // 2D Quick View Pop-out overlay
        if (activeWindow?.isPoppedOut2D == true) {
            PopOut2DBrowserOverlay(
                window = activeWindow,
                onReturnToAr = { latestUrl ->
                    if (!latestUrl.isNullOrBlank() && latestUrl != activeWindow.url) {
                        webSurfaceRegistry.get(activeWindow.id)?.loadUrl(latestUrl)
                    }
                    viewModel.togglePopOut2D(activeWindow.id)
                },
                modifier = Modifier.safeDrawingPadding()
            )
        }

        // AR Pro Engine & Telemetry Drawer
        if (uiState.isArProDrawerOpen) {
            ArProDrawer(
                settings = uiState.arProSettings,
                telemetry = uiState.telemetry,
                activePlacementMode = activeWindow?.placementMode ?: PlacementMode.WORLD_LOCKED,
                onSelectOcclusion = viewModel::setOcclusionMode,
                onToggleDepthHeatmap = viewModel::setShowDepthHeatmap,
                onTogglePlaneGrid = viewModel::setShowPlaneGrid,
                onToggleHdr = viewModel::setEnableEnvironmentalHdr,
                onSelectPlacementMode = { mode ->
                    activeWindow?.let { viewModel.setPlacementMode(it.id, mode) }
                },
                onToggleStudioPreview = viewModel::toggleForceStudioPreview,
                onResetWorkspace = viewModel::resetWorkspace,
                onDismiss = { viewModel.setArProDrawerOpen(false) },
                modifier = Modifier.safeDrawingPadding()
            )
        }

        // Spatial Keyboard / Omnibox / Voice Input Bridge
        val domFocus = uiState.activeInputFocus
        if (uiState.isOmniboxOpen || domFocus != null) {
            ImeVoiceInputOverlay(
                isOmniboxMode = uiState.isOmniboxOpen,
                initialUrl = activeWindow?.url ?: "https://www.google.com",
                domFocusState = domFocus,
                onNavigateUrl = { input ->
                    activeWindow?.let { webSurfaceRegistry.get(it.id)?.loadUrl(input) }
                    viewModel.setOmniboxOpen(false)
                },
                onSubmitDomText = { text, submit ->
                    val targetId = domFocus?.windowId ?: activeWindow?.id
                    if (targetId != null) {
                        webSurfaceRegistry.get(targetId)?.injectText(text, submit)
                    }
                    if (submit) viewModel.dismissImeOverlay()
                },
                onDismiss = {
                    viewModel.setOmniboxOpen(false)
                    viewModel.dismissImeOverlay()
                },
                modifier = Modifier.safeDrawingPadding()
            )
        }
    }
}

@Composable
private fun PermissionGateScreen(
    onEnableAr: () -> Unit,
    onLaunchStudio: () -> Unit
) {
    Surface(
        color = Color(0xFF050A14),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = HoloPanelBg,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, HoloGlassBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ViewInAr,
                        contentDescription = null,
                        tint = HoloCyan,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = stringResource(R.string.perm_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = HoloCyan,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.perm_rationale),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onEnableAr,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HoloCyan,
                            contentColor = Color(0xFF001824)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.perm_grant_camera),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onLaunchStudio,
                        border = BorderStroke(1.dp, HoloCyan),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.perm_continue_studio),
                            color = HoloCyan
                        )
                    }
                }
            }
        }
    }
}
