package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.CoreStatus
import com.example.data.LanguageMode
import com.example.ui.components.ArcReactorCore
import com.example.ui.components.JarvisCommandBar
import com.example.ui.components.JarvisHudBackground
import com.example.ui.components.JarvisMessageBubble
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanBorder
import com.example.ui.theme.ArcCyanGlow
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceHigh
import com.example.ui.theme.StarkAmber
import com.example.ui.theme.StarkCrimson
import com.example.ui.theme.StarkEmerald
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisScreen(
    viewModel: JarvisViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showClearDialog by remember { mutableStateOf(false) }

    val micDeniedMsg = stringResource(R.string.permission_mic_required)
    val openSettingsLabel = stringResource(R.string.permission_open_settings)
    val copiedToast = stringResource(R.string.copied_toast)

    val speechActivityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(
                android.speech.RecognizerIntent.EXTRA_RESULTS
            )
            val transcript = matches?.firstOrNull { !it.isNullOrBlank() }.orEmpty()
            viewModel.onExternalSpeechResult(transcript)
        }
    }

    val launchSystemRecognizer: (Intent) -> Unit = { speechIntent ->
        try {
            viewModel.stopSpeaking()
            speechActivityLauncher.launch(speechIntent)
        } catch (_: android.content.ActivityNotFoundException) {
            // Fallback to inline SpeechRecognizer only if no voice dialog activity exists
            viewModel.startInlineVoiceFallback()
        } catch (_: Exception) {
            viewModel.emitNotice(context.getString(R.string.speech_error_generic))
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleVoiceInput()
        } else {
            coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = micDeniedMsg,
                    actionLabel = openSettingsLabel,
                    duration = SnackbarDuration.Long
                )
                if (result == SnackbarResult.ActionPerformed) {
                    val settingsIntent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(settingsIntent)
                }
            }
        }
    }

    val handleMicClick: () -> Unit = {
        if (uiState.isListening) {
            viewModel.toggleVoiceInput()
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                viewModel.toggleVoiceInput()
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val handleCopy: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("JARVIS", text))
        viewModel.emitNotice(copiedToast)
    }

    val voiceDialogActionLabel = stringResource(R.string.speech_use_dialog_action)

    LaunchedEffect(Unit) {
        viewModel.events.collect { notice ->
            val result = snackbarHostState.showSnackbar(
                message = notice.message,
                actionLabel = if (notice.offerVoiceDialog) voiceDialogActionLabel else null,
                duration = if (notice.offerVoiceDialog) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && notice.offerVoiceDialog) {
                viewModel.requestSystemVoiceDialog()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.systemRecognizerEvents.collect { speechIntent ->
            launchSystemRecognizer(speechIntent)
        }
    }

    val lastMsgLength = uiState.messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(uiState.messages.size, lastMsgLength) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    val isWelcomeStage = uiState.messages.size <= 1

    JarvisHudBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = JarvisSurfaceHigh,
                        contentColor = HudTextPrimary,
                        actionColor = ArcCyan,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        ) { _ ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                ) {
                    TopHudBar(
                        coreStatus = uiState.coreStatus,
                        languageMode = uiState.languageMode,
                        isAutoSpeakEnabled = uiState.isAutoSpeakEnabled,
                        canClear = uiState.messages.size > 1,
                        onCycleLanguage = viewModel::cycleLanguageMode,
                        onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                        onRequestClear = { showClearDialog = true }
                    )

                    // Compact docked core indicator during active conversation
                    AnimatedVisibility(
                        visible = !isWelcomeStage,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            ArcReactorCore(
                                status = uiState.coreStatus,
                                rmsLevel = uiState.micRmsLevel,
                                size = 64.dp,
                                onClick = handleMicClick
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = statusLabel(uiState.coreStatus),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColor(uiState.coreStatus)
                                )
                                Text(
                                    text = languageSubtitle(uiState.languageMode),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextSecondary
                                )
                            }
                        }
                    }

                    // Chat Stream
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("chat_message_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isWelcomeStage) {
                            item(key = "hero_core") {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 6.dp)
                                ) {
                                    ArcReactorCore(
                                        status = uiState.coreStatus,
                                        rmsLevel = uiState.micRmsLevel,
                                        size = 144.dp,
                                        onClick = handleMicClick
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = statusLabel(uiState.coreStatus),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = statusColor(uiState.coreStatus)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = languageSubtitle(uiState.languageMode),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HudTextSecondary
                                    )
                                }
                            }
                        }

                        items(items = uiState.messages, key = { it.id }) { message ->
                            JarvisMessageBubble(
                                message = message,
                                isSpeaking = uiState.speakingMessageId == message.id,
                                onToggleSpeak = viewModel::toggleSpeakMessage,
                                onCopy = handleCopy,
                                onRetry = { prompt -> viewModel.sendMessage(prompt, isRetry = true) }
                            )
                        }

                        if (isWelcomeStage) {
                            item(key = "quick_chips") {
                                QuickPromptsSection(
                                    onPromptSelected = { prompt -> viewModel.sendMessage(prompt) }
                                )
                            }
                        }
                    }

                    // Bottom Command Console (Mic + Text + Send)
                    JarvisCommandBar(
                        inputText = uiState.inputText,
                        languageMode = uiState.languageMode,
                        isGenerating = uiState.isGenerating,
                        isListening = uiState.isListening,
                        partialTranscript = uiState.partialTranscript,
                        rmsLevel = uiState.micRmsLevel,
                        onInputChanged = viewModel::onInputChanged,
                        onMicClick = handleMicClick,
                        onSendClick = viewModel::sendCurrentInput
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = JarvisSurfaceHigh,
            titleContentColor = HudTextPrimary,
            textContentColor = HudTextSecondary,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = stringResource(R.string.clear_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearChat()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ArcCyan),
                    modifier = Modifier.testTag("confirm_clear_button")
                ) {
                    Text(
                        text = stringResource(R.string.clear_dialog_confirm),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = HudTextSecondary)
                ) {
                    Text(
                        text = stringResource(R.string.clear_dialog_cancel),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

@Composable
private fun TopHudBar(
    coreStatus: CoreStatus,
    languageMode: LanguageMode,
    isAutoSpeakEnabled: Boolean,
    canClear: Boolean,
    onCycleLanguage: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onRequestClear: () -> Unit
) {
    Surface(
        color = JarvisSurface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, ArcCyanBorder.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = ArcCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor(coreStatus))
                    )
                    Text(
                        text = "${statusLabel(coreStatus)} • ${stringResource(R.string.jarvis_system_subtitle)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Language cycle chip (AUTO -> EN -> HI) with guaranteed 48.dp touch target
            Surface(
                onClick = onCycleLanguage,
                shape = RoundedCornerShape(10.dp),
                color = ArcCyanGlow,
                border = BorderStroke(1.dp, ArcCyanBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("language_mode_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = stringResource(R.string.cd_language_selector),
                        tint = ArcCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when (languageMode) {
                            LanguageMode.AUTO -> stringResource(R.string.lang_auto)
                            LanguageMode.ENGLISH -> stringResource(R.string.lang_en)
                            LanguageMode.HINDI -> stringResource(R.string.lang_hi)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            IconButton(
                onClick = onToggleAutoSpeak,
                modifier = Modifier.testTag("auto_speak_toggle")
            ) {
                Icon(
                    imageVector = if (isAutoSpeakEnabled) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = stringResource(
                        if (isAutoSpeakEnabled) R.string.cd_toggle_auto_speak_on else R.string.cd_toggle_auto_speak_off
                    ),
                    tint = if (isAutoSpeakEnabled) ArcCyan else HudTextSecondary
                )
            }

            IconButton(
                onClick = onRequestClear,
                enabled = canClear,
                modifier = Modifier.testTag("clear_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_clear_chat),
                    tint = if (canClear) HudTextSecondary else HudTextSecondary.copy(alpha = 0.35f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickPromptsSection(
    onPromptSelected: (String) -> Unit
) {
    val chips = listOf(
        stringResource(R.string.chip_1_label) to stringResource(R.string.chip_1_prompt),
        stringResource(R.string.chip_2_label) to stringResource(R.string.chip_2_prompt),
        stringResource(R.string.chip_3_label) to stringResource(R.string.chip_3_prompt),
        stringResource(R.string.chip_4_label) to stringResource(R.string.chip_4_prompt)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ArcCyan.copy(alpha = 0.8f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = stringResource(R.string.quick_commands_label),
                style = MaterialTheme.typography.labelSmall,
                color = HudTextSecondary
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEachIndexed { index, (label, prompt) ->
                Surface(
                    onClick = { onPromptSelected(prompt) },
                    shape = RoundedCornerShape(12.dp),
                    color = JarvisSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, ArcCyanBorder.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("quick_prompt_chip_$index")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: CoreStatus): String = when (status) {
    CoreStatus.ONLINE -> stringResource(R.string.jarvis_status_online)
    CoreStatus.LISTENING -> stringResource(R.string.jarvis_status_listening)
    CoreStatus.THINKING -> stringResource(R.string.jarvis_status_thinking)
    CoreStatus.SPEAKING -> stringResource(R.string.jarvis_status_speaking)
    CoreStatus.ERROR -> stringResource(R.string.jarvis_status_error)
}

@Composable
private fun statusColor(status: CoreStatus): Color = when (status) {
    CoreStatus.ONLINE -> StarkEmerald
    CoreStatus.LISTENING -> StarkAmber
    CoreStatus.THINKING -> ArcCyan
    CoreStatus.SPEAKING -> ArcCyan
    CoreStatus.ERROR -> StarkCrimson
}

@Composable
private fun languageSubtitle(mode: LanguageMode): String = when (mode) {
    LanguageMode.AUTO -> stringResource(R.string.subtitle_auto)
    LanguageMode.ENGLISH -> stringResource(R.string.subtitle_en)
    LanguageMode.HINDI -> stringResource(R.string.subtitle_hi)
}
