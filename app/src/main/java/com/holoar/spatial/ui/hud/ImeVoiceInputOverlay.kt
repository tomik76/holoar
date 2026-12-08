package com.holoar.spatial.ui.hud

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.holoar.spatial.R
import com.holoar.spatial.model.DEFAULT_BOOKMARKS
import com.holoar.spatial.model.WebInputFocusState
import com.holoar.spatial.ui.theme.HoloCyan
import com.holoar.spatial.ui.theme.HoloDanger
import com.holoar.spatial.ui.theme.HoloGlassBorder
import com.holoar.spatial.ui.theme.HoloPanelBg
import java.util.Locale

@Composable
fun ImeVoiceInputOverlay(
    isOmniboxMode: Boolean,
    initialUrl: String,
    domFocusState: WebInputFocusState?,
    onNavigateUrl: (String) -> Unit,
    onSubmitDomText: (text: String, submit: Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

    var textValue by remember(isOmniboxMode, domFocusState) {
        mutableStateOf(
            if (isOmniboxMode) initialUrl else domFocusState?.currentText.orEmpty()
        )
    }
    var isListening by remember { mutableStateOf(false) }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onError(error: Int) { isListening = false }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    textValue = spoken
                    if (isOmniboxMode) {
                        onNavigateUrl(spoken)
                    } else {
                        onSubmitDomText(spoken, true)
                    }
                }
            }
        })
        onDispose {
            runCatching { speechRecognizer?.destroy() }
        }
    }

    val startVoiceCapture: () -> Unit = {
        val recognizer = speechRecognizer
        if (recognizer != null) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
            isListening = true
            recognizer.startListening(intent)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceCapture()
    }

    LaunchedEffect(isOmniboxMode, domFocusState) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = HoloPanelBg,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = BorderStroke(1.dp, HoloGlassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isOmniboxMode) {
                            stringResource(R.string.browser_omnibox_hint)
                        } else {
                            stringResource(R.string.ime_overlay_title)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = HoloCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.ime_overlay_close)
                        )
                    }
                }

                if (isOmniboxMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = stringResource(R.string.browser_bookmarks),
                            tint = HoloCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        DEFAULT_BOOKMARKS.forEach { bookmark ->
                            Surface(
                                color = Color(0xFF152949),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0x4400E5FF)),
                                modifier = Modifier.clickable {
                                    onNavigateUrl(bookmark.url)
                                }
                            ) {
                                Text(
                                    text = bookmark.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE6F4FA),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { updated ->
                            textValue = updated
                            if (!isOmniboxMode) {
                                onSubmitDomText(updated, false)
                            }
                        },
                        placeholder = {
                            Text(
                                text = when {
                                    isListening -> stringResource(R.string.ime_listening)
                                    isOmniboxMode -> stringResource(R.string.browser_omnibox_hint)
                                    !domFocusState?.placeholder.isNullOrBlank() -> domFocusState?.placeholder.orEmpty()
                                    else -> stringResource(R.string.ime_overlay_field_hint)
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (isOmniboxMode) ImeAction.Go else ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { onNavigateUrl(textValue) },
                            onSend = { onSubmitDomText(textValue, true) }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HoloCyan,
                            unfocusedBorderColor = Color(0x55FFFFFF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    if (speechRecognizer != null) {
                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    startVoiceCapture()
                                } else {
                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = stringResource(R.string.browser_voice_search),
                                tint = if (isListening) HoloDanger else HoloCyan
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isOmniboxMode) {
                                onNavigateUrl(textValue)
                            } else {
                                onSubmitDomText(textValue, true)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HoloCyan,
                            contentColor = Color(0xFF001824)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(
                                if (isOmniboxMode) R.string.browser_go else R.string.ime_overlay_send
                            ),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
