package com.holoar.spatial.browser

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import com.holoar.spatial.model.WebInputFocusState
import org.json.JSONObject

/**
 * Bridges DOM input focus/blur events from the offscreen WebView inside 3D space
 * to the Jetpack Compose IME & Voice Input Overlay.
 */
class WebViewJsBridge(
    private val windowId: String,
    private val onInputFocusedCallback: (WebInputFocusState) -> Unit,
    private val onInputBlurredCallback: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onInputFocused(
        fieldId: String?,
        fieldType: String?,
        value: String?,
        placeholder: String?
    ) {
        val state = WebInputFocusState(
            windowId = windowId,
            fieldId = fieldId.orEmpty(),
            fieldType = fieldType.orEmpty().ifEmpty { "text" },
            currentText = value.orEmpty(),
            placeholder = placeholder.orEmpty()
        )
        mainHandler.post { onInputFocusedCallback(state) }
    }

    @JavascriptInterface
    fun onInputBlurred() {
        mainHandler.post { onInputBlurredCallback(windowId) }
    }

    companion object {
        const val INTERFACE_NAME = "HoloArBridge"

        /**
         * Installs a lightweight DOM focusin/focusout listener on editable elements.
         */
        val FOCUS_OBSERVER_JS = """
            (function() {
                if (window.__holoArFocusInstalled) return;
                window.__holoArFocusInstalled = true;
                function isEditable(el) {
                    if (!el) return false;
                    var tag = (el.tagName || '').toLowerCase();
                    if (tag === 'textarea') return true;
                    if (tag === 'input') {
                        var t = (el.type || 'text').toLowerCase();
                        return ['button','submit','reset','checkbox','radio','file','image','hidden','range','color'].indexOf(t) === -1;
                    }
                    return el.isContentEditable === true;
                }
                document.addEventListener('focusin', function(e) {
                    var el = e.target;
                    if (!isEditable(el)) return;
                    var val = (el.isContentEditable ? el.innerText : el.value) || '';
                    var ph = el.placeholder || el.getAttribute('aria-label') || '';
                    var fid = el.id || el.name || '';
                    var ftype = el.type || (el.tagName || 'text').toLowerCase();
                    if (window.HoloArBridge) {
                        window.HoloArBridge.onInputFocused(fid, ftype, val, ph);
                    }
                }, true);
                document.addEventListener('focusout', function(e) {
                    setTimeout(function() {
                        if (!isEditable(document.activeElement) && window.HoloArBridge) {
                            window.HoloArBridge.onInputBlurred();
                        }
                    }, 120);
                }, true);
            })();
        """.trimIndent()

        fun buildApplyTextScript(text: String, submit: Boolean): String {
            val escaped = JSONObject.quote(text)
            val submitFlag = if (submit) "true" else "false"
            return """
                (function() {
                    var el = document.activeElement;
                    if (!el) return;
                    var val = $escaped;
                    if (el.isContentEditable) {
                        el.innerText = val;
                    } else {
                        var proto = Object.getPrototypeOf(el);
                        var desc = proto && Object.getOwnPropertyDescriptor(proto, 'value');
                        if (desc && desc.set) {
                            desc.set.call(el, val);
                        } else {
                            el.value = val;
                        }
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                    if ($submitFlag) {
                        var form = el.form;
                        if (form) {
                            if (form.requestSubmit) form.requestSubmit(); else form.submit();
                        } else {
                            el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
                            el.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
                        }
                    }
                })();
            """.trimIndent()
        }

        fun buildMuteScript(muted: Boolean): String {
            val flag = if (muted) "true" else "false"
            return """
                (function() {
                    document.querySelectorAll('video, audio').forEach(function(m) {
                        m.muted = $flag;
                    });
                })();
            """.trimIndent()
        }
    }
}
