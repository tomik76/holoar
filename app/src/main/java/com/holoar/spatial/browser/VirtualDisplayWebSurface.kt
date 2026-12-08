package com.holoar.spatial.browser

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Stream
import com.google.android.filament.Texture
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.material.setExternalTexture
import io.github.sceneview.safeDestroyStream
import io.github.sceneview.safeDestroyTexture
import io.github.sceneview.texture.VideoTexture
import com.holoar.spatial.model.WebInputFocusState
import android.util.Log

/**
 * Hardware-accelerated offscreen Chromium WebView rendered via VirtualDisplay + Presentation
 * into an Android SurfaceTexture bound to a Filament Stream + VideoTexture.
 *
 * All construction, WebView interactions, and destruction must happen on the main thread.
 */
class VirtualDisplayWebSurface(
    private val context: Context,
    private val engine: Engine,
    private val materialLoader: MaterialLoader,
    val windowId: String,
    initialUrl: String,
    private val onStateChanged: (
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
    private val surfaceTexture: SurfaceTexture = SurfaceTexture(0).apply {
        detachFromGLContext()
        setDefaultBufferSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
    }
    private val surface: Surface = Surface(surfaceTexture)

    private val stream: Stream = Stream.Builder()
        .stream(surfaceTexture)
        .build(engine)

   private val videoTexture: Texture = VideoTexture.Builder()
        .stream(stream)
        .build(engine)

    val materialInstance: MaterialInstance = materialLoader
        .createVideoInstance(videoTexture, null)
        .apply { setExternalTexture(videoTexture) }

    private val displayManager: DisplayManager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

private val displayManager: DisplayManager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: BrowserPresentation? = null
    private var webView: WebView? = null
    private var isDestroyed = false
    private var currentDesktopMode = false
    private var currentMuted = false
    private var currentZoomPercent = 100
    private var currentDownTimeMs = 0L

    private val mobileUserAgent: String by lazy {
        WebSettings.getDefaultUserAgent(context)
    }

    init {
        initVirtualDisplayAndPresentation(initialUrl)
    }

    private fun initVirtualDisplayAndPresentation(initialUrl: String) {
        val flagCandidates = intArrayOf(
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
        )

        for (flags in flagCandidates) {
            var candidateVd: VirtualDisplay? = null
            var candidatePresentation: BrowserPresentation? = null
            try {
                candidateVd = displayManager.createVirtualDisplay(
                    "HoloAR-Browser-$windowId",
                    VIRTUAL_WIDTH,
                    VIRTUAL_HEIGHT,
                    VIRTUAL_DPI,
                    surface,
                    flags
                )
                val display = candidateVd?.display
                if (display == null) {
                    runCatching { candidateVd?.release() }
                    continue
                }
                candidatePresentation = BrowserPresentation(
                    outerContext = context,
                    display = display,
                    initialUrl = initialUrl
                )
                candidatePresentation.show()
                virtualDisplay = candidateVd
                presentation = candidatePresentation
                return
            } catch (t: Throwable) {
                Log.w(TAG, "VirtualDisplay/Presentation failed for flags=$flags", t)
                webView?.apply {
                    stopLoading()
                    removeJavascriptInterface(WebViewJsBridge.INTERFACE_NAME)
                    webChromeClient = null
                    destroy()
                }
                webView = null
                runCatching { candidatePresentation?.dismiss() }
                runCatching { candidateVd?.release() }
            }
        }
        Log.e(TAG, "All VirtualDisplay presentation flag combinations failed for window=$windowId")
    }

    fun getAttachedWebView(): WebView? = webView

    fun loadUrl(rawInput: String) {
        if (isDestroyed) return
        val normalized = UrlOmniboxParser.normalizeInput(rawInput)
        webView?.loadUrl(normalized)
    }

    fun goBack() {
        if (isDestroyed) return
        webView?.takeIf { it.canGoBack() }?.goBack()
    }

    fun goForward() {
        if (isDestroyed) return
        webView?.takeIf { it.canGoForward() }?.goForward()
    }

    fun reloadOrStop(isLoading: Boolean) {
        if (isDestroyed) return
        if (isLoading) webView?.stopLoading() else webView?.reload()
    }

    fun setDesktopMode(desktop: Boolean) {
        if (isDestroyed || currentDesktopMode == desktop) return
        currentDesktopMode = desktop
        val view = webView ?: return
        view.settings.userAgentString = if (desktop) DESKTOP_USER_AGENT else mobileUserAgent
        view.settings.useWideViewPort = true
        view.settings.loadWithOverviewMode = desktop
        view.reload()
    }

    fun setZoomPercent(zoomPercent: Int) {
        if (isDestroyed) return
        val clamped = zoomPercent.coerceIn(50, 200)
        if (currentZoomPercent == clamped) return
        currentZoomPercent = clamped
        webView?.setInitialScale(clamped)
        webView?.settings?.textZoom = clamped
    }

    fun setMuted(muted: Boolean) {
        if (isDestroyed || currentMuted == muted) return
        currentMuted = muted
        webView?.evaluateJavascript(WebViewJsBridge.buildMuteScript(muted), null)
    }

    fun injectText(text: String, submit: Boolean) {
        if (isDestroyed) return
        webView?.evaluateJavascript(WebViewJsBridge.buildApplyTextScript(text, submit), null)
    }

    fun dispatchTouch(action: Int, u: Float, v: Float) {
        if (isDestroyed) return
        val target = webView ?: return
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) {
            currentDownTimeMs = now
        }
        val px = (u.coerceIn(0f, 1f) * VIRTUAL_WIDTH)
        val py = (v.coerceIn(0f, 1f) * VIRTUAL_HEIGHT)

        val event = MotionEvent.obtain(
            if (currentDownTimeMs > 0L) currentDownTimeMs else now,
            now,
            action,
            px,
            py,
            0
        ).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        target.dispatchTouchEvent(event)
        event.recycle()
    }

    fun destroy() {
        if (isDestroyed) return
        isDestroyed = true

        webView?.apply {
            stopLoading()
            removeJavascriptInterface(WebViewJsBridge.INTERFACE_NAME)
            webChromeClient = null
            destroy()
        }
        webView = null

        runCatching { presentation?.dismiss() }
        presentation = null

        runCatching { virtualDisplay?.release() }
        runCatching { materialLoader.destroyMaterialInstance(materialInstance) }
        runCatching { engine.safeDestroyTexture(videoTexture) }
        runCatching { engine.safeDestroyStream(stream) }
        runCatching { surface.release() }
        runCatching { surfaceTexture.release() }
    }

    private inner class BrowserPresentation(
        outerContext: Context,
        display: Display,
        private val initialUrl: String
    ) : Presentation(outerContext, display) {

        @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)

            val params = ViewGroup.LayoutParams(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
            val createdWebView = WebView(context).apply {
                layoutParams = params
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                isFocusable = true
                isFocusableInTouchMode = true

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                }

addJavascriptInterface(
                    WebViewJsBridge(
                        windowId = this@VirtualDisplayWebSurface.windowId,
                        onInputFocusedCallback = onInputFocused,
                        onInputBlurredCallback = onInputBlurred
                    ),
                    WebViewJsBridge.INTERFACE_NAME
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = false

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        notifyState(view, url, isLoading = true, progress = view?.progress ?: 10)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(WebViewJsBridge.FOCUS_OBSERVER_JS, null)
                        if (currentMuted) {
                            view?.evaluateJavascript(WebViewJsBridge.buildMuteScript(true), null)
                        }
                        notifyState(view, url, isLoading = false, progress = 100)
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        notifyState(
                            view,
                            view?.url,
                            isLoading = newProgress < 100,
                            progress = newProgress
                        )
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        notifyState(
                            view,
                            view?.url,
                            isLoading = (view?.progress ?: 100) < 100,
                            progress = view?.progress ?: 100,
                            overrideTitle = title
                        )
                    }
                }

                loadUrl(UrlOmniboxParser.normalizeInput(initialUrl))
            }

            webView = createdWebView
            setContentView(createdWebView, params)
        }

        private fun notifyState(
            view: WebView?,
            url: String?,
            isLoading: Boolean,
            progress: Int,
            overrideTitle: String? = null
        ) {
            if (isDestroyed) return
            val resolvedUrl = url ?: view?.url ?: initialUrl
            val resolvedTitle = overrideTitle?.takeIf { it.isNotBlank() }
                ?: view?.title?.takeIf { it.isNotBlank() }
                ?: UrlOmniboxParser.extractDisplayHost(resolvedUrl)
            onStateChanged(
                resolvedUrl,
                resolvedTitle,
                isLoading,
                progress.coerceIn(0, 100),
                view?.canGoBack() ?: false,
                view?.canGoForward() ?: false
            )
        }
    }

    companion object {
        private const val TAG = "VirtualDisplayWebSurface"
        const val VIRTUAL_WIDTH = 1280
        const val VIRTUAL_HEIGHT = 720
        const val VIRTUAL_DPI = 220
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
