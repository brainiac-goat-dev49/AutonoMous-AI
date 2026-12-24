package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.AutonomousApp
import com.example.device.DeviceActionManager
import com.example.data.PreferencesManager
import com.example.service.OverlayDisplayMode
import com.example.ui.MainViewModel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceHighlight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val prefs = AutonomousApp.preferencesManager
    val tts = AutonomousApp.ttsManager

    var confirmationMode by remember { mutableStateOf(prefs.confirmationMode) }
    var aiPlatform by remember { mutableStateOf(prefs.aiPlatform) }
    var selectedModel by remember { mutableStateOf(prefs.selectedModel) }
    var customApiKey by remember { mutableStateOf(prefs.customApiKey) }
    var customEndpoint by remember { mutableStateOf(prefs.customApiEndpoint) }
    var isApiKeyVisible by remember { mutableStateOf(false) }

    var testStatusMessage by remember { mutableStateOf<String?>(null) }
    var testStatusSuccess by remember { mutableStateOf<Boolean?>(null) }
    var isTestingConnection by remember { mutableStateOf(false) }

    var wakeWord by remember { mutableStateOf(prefs.wakeWord) }
    var aiName by remember { mutableStateOf(prefs.aiName) }
    var isThinkingMode by remember { mutableStateOf(prefs.isThinkingModeEnabled) }
    var isAutoActions by remember { mutableStateOf(prefs.isAutoActionsEnabled) }
    var isTtsEnabled by remember { mutableStateOf(prefs.isTtsEnabled) }
    var ttsEngine by remember { mutableStateOf(prefs.ttsEngine) }
    var geminiVoiceName by remember {
        mutableStateOf(
            if (prefs.geminiVoiceName.equals("Orpheus", ignoreCase = true)) "Orus" else prefs.geminiVoiceName
        )
    }
    var ttsPitch by remember { mutableFloatStateOf(prefs.ttsPitch) }
    var ttsSpeed by remember { mutableFloatStateOf(prefs.ttsSpeed) }

    val offlineTtsState by tts.onnxTtsEngine.state.collectAsState()
    val ttsStatusMessage by tts.lastStatusMessage.collectAsState()
    val ttsStatusSuccess by tts.lastStatusSuccess.collectAsState()

    var hasOverlayPermission by remember {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context))
    }
    val accessibilityState by viewModel.accessibilityState.collectAsState()
    val overlayDisplayMode by viewModel.overlayDisplayMode.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
                viewModel.refreshBts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Header
        Text(
            text = "SYSTEM CONFIGURATION",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.5.sp
            ),
            color = CyanPrimary
        )
        Text(
            text = "Fine-tune autonomous confirmation, AI platform, custom API keys, and offline models",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 1. Autonomous Execution & Modal Confirmation Type Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Autonomous Confirmation Mode",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = "Choose how modal dialogs & action buttons are handled",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Toggle Selection Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkBackground)
                        .border(1.dp, DarkBorder, RoundedCornerShape(10.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Auto (Full Autonomous)
                    val isAutoSelected = confirmationMode == PreferencesManager.MODE_AUTO
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isAutoSelected) CyanPrimary.copy(alpha = 0.25f) else DarkBackground)
                            .border(
                                1.dp,
                                if (isAutoSelected) CyanPrimary else DarkBorder.copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                confirmationMode = PreferencesManager.MODE_AUTO
                                prefs.confirmationMode = PreferencesManager.MODE_AUTO
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isAutoSelected) CyanPrimary else TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Auto Mode",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAutoSelected) CyanPrimary else TextSecondary
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Full Autonomous",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    color = if (isAutoSelected) TextPrimary else TextMuted
                                )
                            )
                        }
                    }

                    // Manual Confirmation
                    val isManualSelected = confirmationMode == PreferencesManager.MODE_MANUAL
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isManualSelected) AmberWarning.copy(alpha = 0.25f) else DarkBackground)
                            .border(
                                1.dp,
                                if (isManualSelected) AmberWarning else DarkBorder.copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                confirmationMode = PreferencesManager.MODE_MANUAL
                                prefs.confirmationMode = PreferencesManager.MODE_MANUAL
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isManualSelected) AmberWarning else TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Manual Mode",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isManualSelected) AmberWarning else TextSecondary
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Confirm Modals",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    color = if (isManualSelected) TextPrimary else TextMuted
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (confirmationMode == PreferencesManager.MODE_AUTO) {
                        "✓ Auto Mode: AI automatically solves cookie popups, permissions, and continues through app flows without pausing for confirmation."
                    } else {
                        "⚠ Manual Mode: AI pauses on on-screen modal choices ('Accept', 'Deny', 'Continue'), speaks an audio alert, and awaits your tap on chat button chips."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = if (confirmationMode == PreferencesManager.MODE_AUTO) EmeraldSuccess else AmberWarning
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. AI Intelligence Platform, Model & API Key Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, DarkBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = null,
                        tint = PurpleAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "AI Platform & Model Engine",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Switch between Google Gemini and OpenAI cloud models with API keys",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Platform Selection Chips
                Text(
                    text = "AI Platform:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Google Gemini
                    FilterChip(
                        selected = aiPlatform == PreferencesManager.PLATFORM_GEMINI,
                        onClick = {
                            aiPlatform = PreferencesManager.PLATFORM_GEMINI
                            prefs.aiPlatform = PreferencesManager.PLATFORM_GEMINI
                            if (!selectedModel.contains("gemini")) {
                                selectedModel = PreferencesManager.DEFAULT_GEMINI_MODEL
                                prefs.selectedModel = PreferencesManager.DEFAULT_GEMINI_MODEL
                            }
                        },
                        label = { Text("Gemini", fontSize = 11.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanPrimary,
                            selectedLabelColor = DarkBackground,
                            selectedLeadingIconColor = DarkBackground,
                            containerColor = DarkSurfaceHighlight,
                            labelColor = TextSecondary
                        )
                    )

                    // OpenAI
                    FilterChip(
                        selected = aiPlatform == PreferencesManager.PLATFORM_OPENAI,
                        onClick = {
                            aiPlatform = PreferencesManager.PLATFORM_OPENAI
                            prefs.aiPlatform = PreferencesManager.PLATFORM_OPENAI
                            if (!selectedModel.contains("gpt")) {
                                selectedModel = PreferencesManager.DEFAULT_OPENAI_MODEL
                                prefs.selectedModel = PreferencesManager.DEFAULT_OPENAI_MODEL
                            }
                        },
                        label = { Text("OpenAI", fontSize = 11.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurpleAccent,
                            selectedLabelColor = DarkBackground,
                            selectedLeadingIconColor = DarkBackground,
                            containerColor = DarkSurfaceHighlight,
                            labelColor = TextSecondary
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Model Selector based on platform
                Text(
                    text = "Select Model:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))

                val availableModels = when (aiPlatform) {
                    PreferencesManager.PLATFORM_GEMINI -> PreferencesManager.GEMINI_MODELS
                    else -> PreferencesManager.OPENAI_MODELS
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableModels.forEach { m ->
                        val isSelected = selectedModel.equals(m, ignoreCase = true)
                        val chipColor = when (aiPlatform) {
                            PreferencesManager.PLATFORM_OPENAI -> PurpleAccent
                            else -> CyanPrimary
                        }
                        val labelText = when (m.lowercase()) {
                            "gemini-helium" -> "Gemini Helium (New)"
                            "gemini-neon" -> "Gemini Neon • Paid"
                            "gemini-hydrogen" -> "Gemini Hydrogen"
                            "gemini-carbon" -> "Gemini Carbon • Paid"
                            "gemini-3.5-flash-lite" -> "Gemini 3.5 Flash Lite"
                            "gemini-flash-latest" -> "Gemini Flash Latest"
                            "gemini-flash-lite-latest" -> "Gemini Flash-Lite Latest"
                            "gpt-6.3-astra" -> "GPT-6.3 Astra • Flagship"
                            "gpt-6.2-sol" -> "GPT-6.2 Sol (Default)"
                            "gpt-6.1-terra" -> "GPT-6.1 Terra • Vision"
                            "gpt-6-luna" -> "GPT-6 Luna • Fast"
                            else -> m
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedModel = m
                                prefs.selectedModel = m
                            },
                            label = {
                                Text(labelText, fontSize = 11.sp)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipColor,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Custom API Key (Optional):",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = customApiKey,
                    onValueChange = {
                        customApiKey = it
                        prefs.customApiKey = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = if (aiPlatform == PreferencesManager.PLATFORM_GEMINI) "Default environment key active" else "Enter OpenAI API Key (sk-...)",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Key, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(16.dp))
                    },
                    trailingIcon = {
                        IconButton(onClick = { isApiKeyVisible = !isApiKeyVisible }) {
                            Icon(
                                imageVector = if (isApiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    visualTransformation = if (isApiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = DarkBorder,
                        focusedContainerColor = DarkBackground,
                        unfocusedContainerColor = DarkBackground,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Quick links to obtain API keys
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val keyPortalModifier = Modifier.weight(1f)
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = keyPortalModifier,
                        border = BorderStroke(
                            1.dp,
                            if (aiPlatform == PreferencesManager.PLATFORM_GEMINI) CyanPrimary.copy(alpha = 0.7f) else DarkBorder
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Google AI Studio",
                            fontSize = 11.sp,
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.openai.com/api-keys")).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = keyPortalModifier,
                        border = BorderStroke(
                            1.dp,
                            if (aiPlatform == PreferencesManager.PLATFORM_OPENAI) PurpleAccent.copy(alpha = 0.7f) else DarkBorder
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = PurpleAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "OpenAI Platform",
                            fontSize = 11.sp,
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Custom API Endpoint (for OpenAI proxies or custom servers)
                if (aiPlatform == PreferencesManager.PLATFORM_OPENAI) {
                    Text(
                        text = "Custom API Endpoint (Optional):",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedTextField(
                        value = customEndpoint,
                        onValueChange = {
                            customEndpoint = it
                            prefs.customApiEndpoint = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                text = "https://api.openai.com/v1/chat/completions",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PurpleAccent,
                            unfocusedBorderColor = DarkBorder,
                            focusedContainerColor = DarkBackground,
                            unfocusedContainerColor = DarkBackground,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Test Connection Button
                Button(
                    onClick = {
                        isTestingConnection = true
                        testStatusMessage = null
                        testStatusSuccess = null
                        coroutineScope.launch {
                            val result = AutonomousApp.geminiService.testModelConnection(
                                platform = aiPlatform,
                                model = selectedModel,
                                customApiKey = customApiKey,
                                customEndpoint = customEndpoint
                            )
                            isTestingConnection = false
                            testStatusSuccess = result.success
                            testStatusMessage = if (result.success) {
                                "✓ ${result.message} (${result.latencyMs}ms)"
                            } else {
                                "✗ ${result.message} (${result.latencyMs}ms)"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkSurfaceHighlight,
                        contentColor = CyanPrimary
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isTestingConnection
                ) {
                    if (isTestingConnection) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = CyanPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifying ${selectedModel}...")
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test AI Model Connection")
                    }
                }

                if (!testStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = testStatusMessage ?: "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            color = when (testStatusSuccess) {
                                true -> EmeraldSuccess
                                false -> RoseDanger
                                null -> TextSecondary
                            }
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3. Screen Overlay Permission Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (hasOverlayPermission) DarkBorder else AmberWarning)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = if (hasOverlayPermission) EmeraldSuccess else AmberWarning,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Screenview HUD Overlay",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }

                    Icon(
                        imageVector = if (hasOverlayPermission) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (hasOverlayPermission) EmeraldSuccess else AmberWarning,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (hasOverlayPermission)
                        "Overlay permission active. Drag the floating bubble to either screen edge to toggle the HUD, or add the \"AI HUD Bubble\" tile in system Quick Settings."
                    else
                        "Overlay permission is required so AutonoMous AI can show the floating bubble and HUD over any app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(10.dp))
                if (!hasOverlayPermission) {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberWarning,
                            contentColor = DarkBackground
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Screen Overlay Permission", fontWeight = FontWeight.Bold)
                    }
                } else {
                    val isBubbleVisible = overlayDisplayMode != OverlayDisplayMode.HIDDEN
                    Button(
                        onClick = { viewModel.toggleFloatingBubble(context) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isBubbleVisible) DarkSurfaceHighlight else CyanPrimary,
                            contentColor = if (isBubbleVisible) RoseDanger else DarkBackground
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isBubbleVisible) "Hide Floating Bubble" else "Launch Floating Bubble",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3b. Accessibility & Post-Update Restricted Settings Card
        val isA11yActive = accessibilityState == DeviceActionManager.AccessibilityState.ACTIVE
        val isA11yReconnecting = accessibilityState == DeviceActionManager.AccessibilityState.ENABLED_RECONNECTING
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (isA11yActive) DarkBorder else AmberWarning)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Accessibility,
                            contentDescription = null,
                            tint = if (isA11yActive) EmeraldSuccess else AmberWarning,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Accessibility & Screen Control",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }

                    Icon(
                        imageVector = if (isA11yActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isA11yActive) EmeraldSuccess else AmberWarning,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = when (accessibilityState) {
                        DeviceActionManager.AccessibilityState.ACTIVE ->
                            "Accessibility service is bound and active for tapping, typing, screenshots, and screen lock."
                        DeviceActionManager.AccessibilityState.ENABLED_RECONNECTING ->
                            "Android still shows Accessibility ON in Settings, but it is unbound after an app update. Tap 'Open Accessibility' to toggle it Off -> On (or tap 'App Info' -> ⋮ -> Allow restricted settings)."
                        DeviceActionManager.AccessibilityState.DISABLED ->
                            "Required for on-screen automation and screen inspection. If the switch is greyed out or says 'Not allowed' after an APK update, tap 'App Info' -> ⋮ (top-right) -> Allow restricted settings first."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                if (!isA11yActive) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.openAccessibilitySettings() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberWarning,
                                contentColor = DarkBackground
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isA11yReconnecting) "Reconnect A11y" else "Open Accessibility",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.openAppInfoSettings() },
                            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "App Info (Restricted)",
                                color = CyanPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 4. Wake Word Hotword Selector
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, DarkBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Hearing,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wakecall Hotword",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val wakeOptions = listOf("Hey Autonomous", "Autonomous", "Jarvis", "Computer", "Omega")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wakeOptions.forEach { opt ->
                        FilterChip(
                            selected = wakeWord.equals(opt, ignoreCase = true),
                            onClick = {
                                wakeWord = opt
                                prefs.wakeWord = opt
                            },
                            label = { Text(opt, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Custom 15-char wake word input
                Text(
                    text = "Custom Wake Word (max 15 chars):",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = wakeWord,
                    onValueChange = { input ->
                        if (input.length <= 15) {
                            wakeWord = input
                            prefs.wakeWord = input
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("e.g. Athena, Friday, Neo", fontSize = 12.sp, color = TextMuted)
                    },
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Screen-off wake call active with Partial WakeLock",
                                fontSize = 10.sp,
                                color = EmeraldSuccess
                            )
                            Text(
                                text = "${wakeWord.length}/15",
                                fontSize = 10.sp,
                                color = TextMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = DarkBorder,
                        focusedContainerColor = DarkBackground,
                        unfocusedContainerColor = DarkBackground,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    singleLine = true
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 5. AI Reasoning & Thinking Mode
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, DarkBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = PurpleAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Deep Thinking Reasoning",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            Text(
                                text = "Expanded multi-step reasoning budget & BTS planning",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextSecondary
                            )
                        }
                    }

                    Switch(
                        checked = isThinkingMode,
                        onCheckedChange = {
                            isThinkingMode = it
                            prefs.isThinkingModeEnabled = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DarkBackground,
                            checkedTrackColor = PurpleAccent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Auto Actions Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Autonomous Device Actions",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            Text(
                                text = "Execute flashlight, volume, alarms and gestures automatically",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextSecondary
                            )
                        }
                    }

                    Switch(
                        checked = isAutoActions,
                        onCheckedChange = {
                            isAutoActions = it
                            prefs.isAutoActionsEnabled = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DarkBackground,
                            checkedTrackColor = EmeraldSuccess
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 6. Gemini AI Voice Synthesizer & TTS Engine
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Voice Synthesizer (TTS)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = "Powered by Gemini Cloud Neural Voices & System Engine",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextSecondary
                            )
                        }
                    }

                    Switch(
                        checked = isTtsEnabled,
                        onCheckedChange = {
                            isTtsEnabled = it
                            prefs.isTtsEnabled = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DarkBackground,
                            checkedTrackColor = CyanPrimary
                        )
                    )
                }

                if (isTtsEnabled) {
                    Spacer(modifier = Modifier.height(14.dp))

                    // TTS Engine Selection
                    Text(
                        text = "Voice Engine Source:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = ttsEngine == PreferencesManager.TTS_ENGINE_GEMINI,
                            onClick = {
                                ttsEngine = PreferencesManager.TTS_ENGINE_GEMINI
                                prefs.ttsEngine = PreferencesManager.TTS_ENGINE_GEMINI
                            },
                            label = { Text("Gemini Cloud TTS", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )

                        FilterChip(
                            selected = ttsEngine == PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL,
                            onClick = {
                                ttsEngine = PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL
                                prefs.ttsEngine = PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL
                            },
                            label = { Text("Offline Neural (HF)", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldSuccess,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )

                        FilterChip(
                            selected = ttsEngine == PreferencesManager.TTS_ENGINE_SYSTEM,
                            onClick = {
                                ttsEngine = PreferencesManager.TTS_ENGINE_SYSTEM
                                prefs.ttsEngine = PreferencesManager.TTS_ENGINE_SYSTEM
                            },
                            label = { Text("System Voice", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurpleAccent,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )
                    }

                    if (ttsEngine == PreferencesManager.TTS_ENGINE_GEMINI) {
                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Pick Gemini AI Voice:",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        val geminiVoices = listOf(
                            Triple("Puck", "Energetic Male", "⚡"),
                            Triple("Charon", "Deep Baritone", "🎙️"),
                            Triple("Kore", "Firm & Calm Female", "✨"),
                            Triple("Fenrir", "Resonant Male", "🐺"),
                            Triple("Aoede", "Soft & Warm Female", "🎵"),
                            Triple("Zephyr", "Bright & Friendly", "🌬️"),
                            Triple("Orus", "Clear & Firm Male", "🎻"),
                            Triple("Leda", "Youthful Female", "🌟")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            geminiVoices.forEach { (vName, description, icon) ->
                                val isSelected = geminiVoiceName.equals(vName, ignoreCase = true)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        geminiVoiceName = vName
                                        prefs.geminiVoiceName = vName
                                    },
                                    label = {
                                        Text("$icon $vName ($description)", fontSize = 11.sp)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanPrimary,
                                        selectedLabelColor = DarkBackground,
                                        containerColor = DarkSurfaceHighlight,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Uses your Custom API Key (or app env key) with 24kHz PCM-to-WAV playback.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextMuted
                        )
                    } else if (ttsEngine == PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(DarkBackground)
                                .border(
                                    1.dp,
                                    if (offlineTtsState.isDownloaded) EmeraldSuccess.copy(alpha = 0.6f) else DarkBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "MMS-TTS English (Quantized ONNX)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Free, fast, 100% offline HuggingFace voice model",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                            color = TextSecondary
                                        )
                                    }
                                    if (offlineTtsState.isDownloaded && !offlineTtsState.isDownloading) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Downloaded",
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = offlineTtsState.statusMessage,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = when {
                                        offlineTtsState.errorMessage != null -> RoseDanger
                                        offlineTtsState.isDownloaded -> EmeraldSuccess
                                        else -> TextSecondary
                                    }
                                )

                                if (offlineTtsState.isDownloading) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { offlineTtsState.downloadProgress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = EmeraldSuccess,
                                        trackColor = DarkSurfaceHighlight
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { tts.onnxTtsEngine.cancelDownload() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Cancel Download", color = RoseDanger, fontSize = 12.sp)
                                    }
                                } else if (!offlineTtsState.isDownloaded) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            coroutineScope.launch {
                                                tts.onnxTtsEngine.downloadModel()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldSuccess,
                                            contentColor = DarkBackground
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Download Voice Model (~36 MB)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                tts.onnxTtsEngine.deleteModel()
                                            }
                                        },
                                        border = BorderStroke(1.dp, RoseDanger.copy(alpha = 0.6f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = RoseDanger, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Remove Downloaded Model", color = RoseDanger, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Pitch
                    Text(
                        text = "Pitch: ${String.format("%.1f", ttsPitch)}x",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Slider(
                        value = ttsPitch,
                        onValueChange = {
                            ttsPitch = it
                            prefs.ttsPitch = it
                        },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary)
                    )

                    // Speed
                    Text(
                        text = "Speed: ${String.format("%.2f", ttsSpeed)}x",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Slider(
                        value = ttsSpeed,
                        onValueChange = {
                            ttsSpeed = it
                            prefs.ttsSpeed = it
                        },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            val sampleMsg = when (ttsEngine) {
                                PreferencesManager.TTS_ENGINE_GEMINI ->
                                    "AutonoMous AI Gemini voice $geminiVoiceName active and ready."
                                PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL ->
                                    "AutonoMous AI offline neural voice active and ready."
                                else ->
                                    "AutonoMous AI system offline voice active and operational."
                            }
                            tts.speak(sampleMsg, ttsPitch, ttsSpeed)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkSurfaceHighlight,
                            contentColor = CyanPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when (ttsEngine) {
                                PreferencesManager.TTS_ENGINE_GEMINI -> "Test $geminiVoiceName Gemini Voice"
                                PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL -> "Test Offline Neural Voice"
                                else -> "Test System Voice Audio"
                            }
                        )
                    }

                    if (!ttsStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = ttsStatusMessage ?: "",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = if (ttsStatusSuccess == true) EmeraldSuccess else AmberWarning
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 7. Background Auto-Start & Battery Exemption
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Persistent Autostart on Boot",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Survives device reboots & system restarts",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "AutonoMous AI is registered to automatically start upon device boot and restore all scheduled tasks. To ensure your device manufacturer (Samsung, Xiaomi, Oppo, etc.) does not kill background processes when idle, exempt the app from battery optimizations.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            try {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(fallbackIntent)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSuccess.copy(alpha = 0.2f),
                        contentColor = EmeraldSuccess
                    ),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, EmeraldSuccess),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Exempt From Battery Optimizations", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(36.dp))
    }
}
