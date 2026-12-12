package com.jarvis.aiagent.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jarvis.aiagent.R
import com.jarvis.aiagent.model.ActionStatus
import com.jarvis.aiagent.model.ProviderType
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.voice.VoiceState

private val DeepBlack = Color(0xFF000000)
private val SurfaceDark = Color(0xFF070A11)
private val NeonBlue = Color(0xFF00A3FE)
private val NeonRose = Color(0xFFFC1D95)
private val TextPrimary = Color(0xFFF2F7FF)
private val TextMuted = Color(0xFF8EA1BD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AgentViewModel = viewModel()
            JarvisMobileScreen(vm)
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-check permissions when returning from Android Settings.
        val vm = runCatching { androidx.lifecycle.ViewModelProvider(this)[AgentViewModel::class.java] }.getOrNull()
        vm?.refreshPermissions()
    }
}

@Composable
private fun JarvisMobileScreen(vm: AgentViewModel) {
    val state by vm.uiState.collectAsState()
    val ctx = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var showModelDialog by remember { mutableStateOf(false) }
    var modelDropdownOpen by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        vm.refreshPermissions()
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            pendingMicAction?.invoke()
        }
        pendingMicAction = null
    }

    fun withMicPermission(action: () -> Unit) {
        if (state.micGranted) {
            action()
        } else {
            pendingMicAction = action
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
    }

    LaunchedEffect(state.transcript.size) {
        if (state.transcript.isNotEmpty()) {
            listState.animateScrollToItem(state.transcript.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepBlack)
            .imePadding()
    ) {
        // Top Header with Jarvis Logo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.jarvis_logo),
                    contentDescription = "Jarvis Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, NeonBlue, RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "JARVIS MOBILE",
                        color = NeonBlue,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = state.voiceStatus.ifBlank { state.statusText },
                        color = if (state.voiceState != VoiceState.IDLE) NeonRose else TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showModelDialog = true },
                    border = BorderStroke(1.dp, NeonBlue),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonBlue)
                ) {
                    Text("Models", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { vm.newConversation() },
                    border = BorderStroke(1.dp, NeonRose),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonRose)
                ) {
                    Text("New", fontSize = 12.sp)
                }
            }
        }

        // Permissions Banner if Accessibility / Overlay isn't granted
        if (!state.accessibilityEnabled || !state.overlayEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF14050E))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (!state.accessibilityEnabled) {
                        "Enable Accessibility to read & control apps"
                    } else {
                        "Optional: Allow overlay for floating Jarvis bubble"
                    },
                    color = NeonRose,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (!state.accessibilityEnabled) {
                    Button(
                        onClick = {
                            ctx.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonRose)
                    ) {
                        Text("Enable", fontSize = 11.sp, color = Color.White)
                    }
                } else {
                    Button(
                        onClick = {
                            ctx.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${ctx.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonBlue)
                    ) {
                        Text("Overlay", fontSize = 11.sp, color = Color.White)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF040A12))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Accessibility & Overlay ready", color = NeonBlue, fontSize = 11.sp)
                TextButton(onClick = { vm.toggleOverlayService() }) {
                    Text("Launch Floating Bubble", color = NeonRose, fontSize = 11.sp)
                }
            }
        }

        // Model Selector + Auto-step Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                OutlinedButton(
                    onClick = { modelDropdownOpen = true },
                    border = BorderStroke(1.dp, NeonBlue.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = state.selectedModel?.label ?: "Select Model",
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                }
                DropdownMenu(
                    expanded = modelDropdownOpen,
                    onDismissRequest = { modelDropdownOpen = false }
                ) {
                    state.models.forEach { model ->
                        DropdownMenuItem(
                            text = { Text("${model.label} (${model.modelId})") },
                            onClick = {
                                vm.selectModel(model)
                                modelDropdownOpen = false
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { withMicPermission { vm.toggleVoiceMode() } },
                    border = BorderStroke(1.dp, if (state.voiceEnabled) NeonRose else NeonBlue),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (state.voiceEnabled) Color(0xFF260618) else DeepBlack,
                        contentColor = if (state.voiceEnabled) NeonRose else NeonBlue
                    )
                ) {
                    Text(
                        text = if (state.voiceEnabled) "Hey Jarvis: ON" else "Hey Jarvis: OFF",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.autoSafeSteps,
                        onCheckedChange = { vm.setAutoSafeSteps(it) }
                    )
                    Text("Auto", color = TextMuted, fontSize = 11.sp)
                }
            }
        }

        // Quick Action Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip("Maps Directions") {
                vm.sendPrompt("Open Google Maps and start driving directions to the nearest airport")
            }
            QuickChip("Read Latest Gmail") {
                vm.sendPrompt("Open Gmail application and read the latest email")
            }
            QuickChip("List Installed Apps") {
                vm.sendPrompt("List installed apps on my phone")
            }
            QuickChip("Read Screen") {
                vm.sendPrompt("Read what is currently on my screen")
            }
        }

        // Transcript
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.transcript, key = { it.id }) { item ->
                when (item) {
                    is TranscriptItem.ChatBubble -> ChatBubbleCard(item)
                    is TranscriptItem.ActionCard -> ToolApprovalCard(
                        item = item,
                        onApprove = { vm.decideAction(item.itemId, true) },
                        onDecline = { vm.decideAction(item.itemId, false) }
                    )
                }
            }
        }

        // Prompt Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text("Ask Jarvis to open Maps, read Gmail…", color = TextMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonBlue,
                    unfocusedBorderColor = NeonBlue.copy(alpha = 0.35f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.weight(1f),
                maxLines = 4
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { withMicPermission { vm.startSingleVoiceCommand() } },
                enabled = !state.busy,
                border = BorderStroke(
                    1.dp,
                    if (state.voiceState == VoiceState.LISTENING_COMMAND) NeonRose else NeonBlue
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (state.voiceState == VoiceState.LISTENING_COMMAND) Color(0xFF260618) else SurfaceDark,
                    contentColor = if (state.voiceState == VoiceState.LISTENING_COMMAND) NeonRose else NeonBlue
                )
            ) {
                Text(
                    text = if (state.voiceState == VoiceState.LISTENING_COMMAND) "Listening" else "Mic",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = {
                    val toSend = prompt
                    prompt = ""
                    vm.sendPrompt(toSend)
                },
                enabled = !state.busy && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonBlue)
            ) {
                Text("Send", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showModelDialog) {
        ModelManagerDialog(
            vm = vm,
            onDismiss = { showModelDialog = false }
        )
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, NeonRose.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SurfaceDark,
            contentColor = TextPrimary
        )
    ) {
        Text(label, fontSize = 12.sp)
    }
}

@Composable
private fun ChatBubbleCard(item: TranscriptItem.ChatBubble) {
    val borderColor = if (item.isUser) NeonRose else NeonBlue.copy(alpha = 0.45f)
    val bgColor = if (item.isUser) Color(0xFF180612) else SurfaceDark
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = if (item.isUser) "YOU" else "JARVIS MOBILE",
                color = if (item.isUser) NeonRose else NeonBlue,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(text = item.text, color = TextPrimary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ToolApprovalCard(
    item: TranscriptItem.ActionCard,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        color = Color(0xFF04101B),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NeonBlue),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Action: ${item.call.name}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = item.status.name,
                    color = NeonRose,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = item.call.arguments.toString(2),
                color = Color(0xFF8DD8FF),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
            if (item.status == ActionStatus.PENDING_APPROVAL) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonBlue)
                    ) {
                        Text("Approve & run", color = Color.White, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onDecline,
                        border = BorderStroke(1.dp, NeonRose)
                    ) {
                        Text("Decline", color = NeonRose, fontSize = 12.sp)
                    }
                }
            }
            if (!item.result.isNullOrBlank()) {
                Text(
                    text = item.result,
                    color = TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ModelManagerDialog(vm: AgentViewModel, onDismiss: () -> Unit) {
    val state by vm.uiState.collectAsState()
    var label by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf(ProviderType.OPENAI) }
    var modelId by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf(ProviderType.OPENAI.defaultEndpoint) }
    var apiKey by remember { mutableStateOf("") }
    var providerMenuOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Manage AI Models", color = NeonBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.models.forEach { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${m.label} (${m.modelId})", color = TextPrimary, fontSize = 12.sp)
                        TextButton(onClick = { vm.removeModel(m.id) }) {
                            Text("Remove", color = NeonRose, fontSize = 11.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Name") },
                    singleLine = true
                )
                Box {
                    OutlinedButton(onClick = { providerMenuOpen = true }) {
                        Text("Provider: ${provider.label}", color = TextPrimary)
                    }
                    DropdownMenu(
                        expanded = providerMenuOpen,
                        onDismissRequest = { providerMenuOpen = false }
                    ) {
                        ProviderType.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.label) },
                                onClick = {
                                    provider = p
                                    endpoint = p.defaultEndpoint
                                    providerMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID (e.g. gpt-4o-mini, gemini-2.5-flash)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("API Base URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key (optional for Ollama)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (label.isNotBlank() && modelId.isNotBlank() && endpoint.isNotBlank()) {
                        vm.addModel(label, provider, modelId, endpoint, apiKey)
                        label = ""
                        modelId = ""
                        apiKey = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonBlue)
            ) {
                Text("Add Model", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = NeonRose)
            }
        }
    )
}
