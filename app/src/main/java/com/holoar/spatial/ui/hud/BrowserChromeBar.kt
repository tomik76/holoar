package com.holoar.spatial.ui.hud

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.holoar.spatial.R
import com.holoar.spatial.browser.UrlOmniboxParser
import com.holoar.spatial.model.SpatialBrowserWindow
import com.holoar.spatial.ui.theme.HoloCyan
import com.holoar.spatial.ui.theme.HoloEmerald
import com.holoar.spatial.ui.theme.HoloGlassBg
import com.holoar.spatial.ui.theme.HoloGlassBorder

@Composable
fun BrowserChromeBar(
    windows: List<SpatialBrowserWindow>,
    activeWindow: SpatialBrowserWindow?,
    isStudioMode: Boolean,
    onSelectWindow: (String) -> Unit,
    onOpenOmnibox: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggleMute: () -> Unit,
    onTogglePopOut2D: () -> Unit,
    onDuplicateWindow: () -> Unit,
    onCloseWindow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = HoloGlassBg,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, HoloGlassBorder),
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        enabled = activeWindow?.canGoBack == true,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.browser_back),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onForward,
                        enabled = activeWindow?.canGoForward == true,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.browser_forward),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onReloadOrStop,
                        enabled = activeWindow != null,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (activeWindow?.isLoading == true) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = stringResource(
                                if (activeWindow?.isLoading == true) R.string.browser_stop else R.string.browser_reload
                            ),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Omnibox pill
                    Surface(
                        color = Color(0x66122440),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0x4400E5FF)),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                            .clickable(enabled = activeWindow != null, onClick = onOpenOmnibox)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (activeWindow?.isSecureHttps == true) {
                                    Icons.Default.Lock
                                } else {
                                    Icons.Default.LockOpen
                                },
                                contentDescription = null,
                                tint = if (activeWindow?.isSecureHttps == true) HoloEmerald else Color(0xFFFFB300),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeWindow?.let { UrlOmniboxParser.extractDisplayHost(it.url) }
                                    ?: stringResource(R.string.browser_omnibox_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = if (isStudioMode) Color(0x447C4DFF) else Color(0x3300E5FF),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isStudioMode) R.string.hud_studio_badge else R.string.hud_ar_badge
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoloCyan,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onTogglePopOut2D,
                        enabled = activeWindow != null,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (activeWindow?.isPoppedOut2D == true) {
                                Icons.Default.ViewInAr
                            } else {
                                Icons.Default.OpenInFull
                            },
                            contentDescription = stringResource(R.string.browser_popout_2d),
                            tint = HoloCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            enabled = activeWindow != null,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (activeWindow?.isDesktopMode == true) {
                                                R.string.browser_mobile_ua
                                            } else {
                                                R.string.browser_desktop_ua
                                            }
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (activeWindow?.isDesktopMode == true) {
                                            Icons.Default.PhoneAndroid
                                        } else {
                                            Icons.Default.Computer
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleDesktopUa()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("${stringResource(R.string.browser_zoom_in)} (${activeWindow?.zoomPercent ?: 100}%)") },
                                leadingIcon = { Icon(Icons.Default.ZoomIn, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onZoomIn()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browser_zoom_out)) },
                                leadingIcon = { Icon(Icons.Default.ZoomOut, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onZoomOut()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (activeWindow?.isMuted == true) R.string.browser_unmute else R.string.browser_mute
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (activeWindow?.isMuted == true) {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleMute()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browser_duplicate)) },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicateWindow()
                                }
                            )
                            if (activeWindow != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.browser_close)) },
                                    leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onCloseWindow(activeWindow.id)
                                    }
                                )
                            }
                        }
                    }
                }

                if (activeWindow?.isLoading == true) {
                    LinearProgressIndicator(
                        progress = { (activeWindow.progress.coerceIn(5, 100)) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = HoloCyan,
                        trackColor = Color.Transparent
                    )
                }
            }
        }

        // Compact multi-window tab strip
        if (windows.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                windows.forEachIndexed { index, win ->
                    val selected = win.id == activeWindow?.id
                    Surface(
                        color = if (selected) Color(0xCC0F2B47) else HoloGlassBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) HoloCyan else Color(0x33FFFFFF)
                        ),
                        modifier = Modifier.clickable { onSelectWindow(win.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${index + 1}. ${win.title.take(18)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.browser_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onCloseWindow(win.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen 2D Quick View overlay when user pops a 3D window out for dense reading,
 * with instant "Return to AR" snap-back.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PopOut2DBrowserOverlay(
    window: SpatialBrowserWindow,
    onReturnToAr: (latestUrl: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var latestUrl by remember(window.id) { mutableStateOf(window.url) }

    Surface(
        color = Color(0xF5070D19),
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = HoloGlassBg,
                border = BorderStroke(1.dp, HoloGlassBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = null,
                            tint = HoloCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = UrlOmniboxParser.extractDisplayHost(latestUrl),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = HoloCyan,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.clickable { onReturnToAr(latestUrl) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ViewInAr,
                                contentDescription = null,
                                tint = Color(0xFF001824),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.browser_snap_to_ar),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF001824)
                            )
                        }
                    }
                }
            }

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) latestUrl = url
                            }
                        }
                        loadUrl(window.url)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}
