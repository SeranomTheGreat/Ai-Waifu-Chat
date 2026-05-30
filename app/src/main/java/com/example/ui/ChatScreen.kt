package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MessageEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

// WhatsApp color tokens matching High Density theme
val WhatsAppLightTeal = Color(0xFF128C7E)
val WhatsAppDarkTeal = Color(0xFFF0F2F5) // Light gray header background
val WhatsAppBrightGreen = Color(0xFF25D366)
val WhatsAppGreenPrimary = Color(0xFF008069) // True WhatsApp Green for active accents
val WhatsAppChatBgLight = Color(0xFFEFEAE2)  // Lighter sand background
val WhatsAppBubbleSent = Color(0xFFD9FDD3)   // Soft green sent bubble
val WhatsAppBubbleReceived = Color(0xFFFFFFFF) // Crisp white received bubble
val WhatsAppBorderSent = Color(0xFFC3E6BD)   // Bubble outline green color
val WhatsAppDoubleTickBlue = Color(0xFF34B7F1)
val WhatsAppDoubleTickGray = Color(0xFF8696A0)
val WhatsAppHeaderTextGray = Color(0xFF111827) // Dark gray near-black text
val WhatsAppHeaderSubText = Color(0xFF16A34A)  // Active green typing text
val WhatsAppHeaderIconGray = Color(0xFF54656F) // Slate gray action icons

data class WhatsAppColorPalette(
    val greenPrimary: Color = Color(0xFF008069),
    val darkTeal: Color = Color(0xFFF0F2F5),
    val chatBg: Color = Color(0xFFEFEAE2),
    val bubbleSent: Color = Color(0xFFD9FDD3),
    val bubbleReceived: Color = Color(0xFFFFFFFF),
    val borderSent: Color = Color(0xFFC3E6BD),
    val headerText: Color = Color(0xFF111827),
    val headerIcon: Color = Color(0xFF54656F),
    val cardBg: Color = Color.White,
    val screenBg: Color = Color(0xFFF9FAFB),
    val secondaryText: Color = Color(0xFF4B5563)
)

val LocalWhatsAppColors = androidx.compose.runtime.staticCompositionLocalOf { WhatsAppColorPalette() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onBackClick: () -> Unit = {}
) {
    val messages by viewModel.messages.collectAsState()
    val isTyping by viewModel.isTyping.collectAsState()
    val activePlayingVoiceId by viewModel.activePlayingVoiceId.collectAsState()
    val voiceProgress by viewModel.voiceProgress.collectAsState()

    val uploadedLlmModelName by viewModel.uploadedLlmModelName.collectAsState()
    val uploadedVoiceModelName by viewModel.uploadedVoiceModelName.collectAsState()
    val isLlmToVoiceConnecting by viewModel.isLlmToVoiceConnecting.collectAsState()
    val systemPromptState by viewModel.systemPromptState.collectAsState()
    val customGalleryPhotos by viewModel.customGalleryPhotos.collectAsState()
    val personaName by viewModel.personaName.collectAsState()
    val personaProfileImageUri by viewModel.personaProfileImageUri.collectAsState()

    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current

    var selectedMessageToDelete by remember { mutableStateOf<MessageEntity?>(null) }
    var showMenuDropdown by remember { mutableStateOf(false) }
    var showPocketPalPanel by remember { mutableStateOf(false) }
    var showModelInputOverlay by remember { mutableStateOf(true) }

    // Profile Image Media Picker Launcher
    val profileImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.updateOutputPersonaProfileImage(uri.toString())
        }
    }

    // File Manager Launchers for custom models (.gguf) and voice (.onnx)
    val llmFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val name = getFileNameFromUri(context, uri) ?: "custom-llm.gguf"
            viewModel.setLlmModel(name)
        }
    }

    val voiceFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val name = getFileNameFromUri(context, uri) ?: "custom-voice.onnx"
            viewModel.setVoiceModel(name)
        }
    }

    // Dynamic Bulk Picture Gallery Picker Launcher
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (!uris.isNullOrEmpty()) {
            val uriStrings = uris.map { it.toString() }
            viewModel.uploadGalleryPhotos(uriStrings)
        }
    }

    // Auto scroll to message count changes
    LaunchedEffect(messages.size, isTyping) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val isDark by viewModel.isDarkTheme.collectAsState()
    val bitmapCache by viewModel.bitmapCache.collectAsState()

    val companionAvatarBitmap = remember(personaProfileImageUri, bitmapCache) {
        personaProfileImageUri?.let { bitmapCache[it] }
    }
    LaunchedEffect(personaProfileImageUri) {
        personaProfileImageUri?.let { uri ->
            if (!bitmapCache.containsKey(uri)) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    viewModel.getOrLoadSelfieBitmap(uri)
                }
            }
        }
    }

    val currentPalette = if (isDark) {
        WhatsAppColorPalette(
            greenPrimary = Color(0xFF00A884),
            darkTeal = Color(0xFF1F2C34),
            chatBg = Color(0xFF0B141A),
            bubbleSent = Color(0xFF005C4B),
            bubbleReceived = Color(0xFF202C33),
            borderSent = Color(0xFF025143),
            headerText = Color(0xFFE9EDEF),
            headerIcon = Color(0xFF8696A0),
            cardBg = Color(0xFF1F2C34),
            screenBg = Color(0xFF111B21),
            secondaryText = Color(0xFF8696A0)
        )
    } else {
        WhatsAppColorPalette()
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalWhatsAppColors provides currentPalette) {
        val WhatsAppGreenPrimary = LocalWhatsAppColors.current.greenPrimary
        val WhatsAppDarkTeal = LocalWhatsAppColors.current.darkTeal
        val WhatsAppChatBgLight = LocalWhatsAppColors.current.chatBg
        val WhatsAppBubbleSent = LocalWhatsAppColors.current.bubbleSent
        val WhatsAppBubbleReceived = LocalWhatsAppColors.current.bubbleReceived
        val WhatsAppBorderSent = LocalWhatsAppColors.current.borderSent
        val WhatsAppHeaderTextGray = LocalWhatsAppColors.current.headerText
        val WhatsAppHeaderIconGray = LocalWhatsAppColors.current.headerIcon
        val WhatsAppHeaderSubText = if (isDark) Color(0xFF00A884) else Color(0xFF16A34A)

        if (showModelInputOverlay) {
            ModelInputSetupScreen(
                uploadedLlmModelName = uploadedLlmModelName,
                uploadedVoiceModelName = uploadedVoiceModelName,
                personaName = personaName,
                systemPromptState = systemPromptState,
                palette = LocalWhatsAppColors.current,
                onSubmit = { llm, voice, persona, prompt ->
                    viewModel.setLlmModel(llm)
                    viewModel.setVoiceModel(voice)
                    viewModel.updateOutputPersonaName(persona)
                    viewModel.updateSystemPrompt(prompt)
                    viewModel.clearChat() // ensures no leftover template messages
                    showModelInputOverlay = false
                }
            )
        } else {
            Scaffold(
                containerColor = currentPalette.screenBg,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = WhatsAppDarkTeal,
                            titleContentColor = WhatsAppHeaderTextGray,
                            navigationIconContentColor = WhatsAppHeaderIconGray,
                            actionIconContentColor = WhatsAppHeaderIconGray
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                            // Profile Avatar
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(WhatsAppGreenPrimary)
                            ) {
                                if (companionAvatarBitmap != null) {
                                    androidx.compose.foundation.Image(
                                        bitmap = companionAvatarBitmap.asImageBitmap(),
                                        contentDescription = "Custom Companion Profile Image",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = "Avatar Profile",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Contact Status Information
                            Column {
                                Text(
                                    text = personaName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WhatsAppHeaderTextGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                AnimatedContent(
                                    targetState = isTyping,
                                    label = "typing_indicator"
                                ) { typing ->
                                    if (typing) {
                                        Text(
                                            text = "typing...",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = WhatsAppHeaderSubText
                                        )
                                    } else {
                                        Text(
                                            text = "Online (Llama.cpp local)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = Color.Gray
                                        )
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Navigate Back",
                                tint = WhatsAppHeaderIconGray
                            )
                        }
                    },
                    actions = {
                        // Dynamic Theme Mode Switch Button ☀️/🌙
                        IconButton(
                            onClick = { viewModel.toggleDarkTheme() },
                            modifier = Modifier.size(48.dp).testTag("dark_mode_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                contentDescription = "Toggle Theme Mode",
                                tint = if (isDark) Color(0xFFFFD700) else WhatsAppHeaderIconGray
                            )
                        }

                        // PocketPal Direct Settings Controller 🛠️
                        IconButton(
                            onClick = { showPocketPalPanel = true },
                            modifier = Modifier.size(48.dp).testTag("pocketpal_tuning_quickbutton")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "PocketPal Local Config Panel",
                                tint = WhatsAppGreenPrimary // Vivid active green highlight!
                            )
                        }
                        // Call placeholders
                        IconButton(
                            onClick = { viewModel.sendTextMessage("Call connection simulation...") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Simulate Voice Call",
                                tint = WhatsAppHeaderIconGray
                            )
                        }
                        IconButton(
                            onClick = { viewModel.sendUserSelfie() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = "Simulate Video selfie share",
                                tint = WhatsAppHeaderIconGray
                            )
                        }
                        // Additional Settings Click
                        Box {
                            IconButton(
                                onClick = { showMenuDropdown = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Toggle Settings Menu",
                                    tint = WhatsAppHeaderIconGray
                                )
                            }
                            DropdownMenu(
                                expanded = showMenuDropdown,
                                onDismissRequest = { showMenuDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("PocketPal Engine Config 🛠️") },
                                    onClick = {
                                        showPocketPalPanel = true
                                        showMenuDropdown = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = "Configure local LLM & Voice models"
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear Local Chat Session") },
                                    onClick = {
                                        viewModel.clearChat()
                                        showMenuDropdown = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Clear Chat Icon"
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Unpack Offline GGUF Template") },
                                    onClick = {
                                        viewModel.sendTextMessage("How do I hook up GGUF or Llama CPP locally?")
                                        showMenuDropdown = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Simulate Selfie Command") },
                                    onClick = {
                                        viewModel.sendTextMessage("Show me a selfie")
                                        showMenuDropdown = false
                                    }
                                )
                            }
                        }
                    }
                )
                HorizontalDivider(color = Color(0xFFD1D5DB), thickness = 1.dp)
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        
        // Modal Alert to Delete Message
        if (selectedMessageToDelete != null) {
            AlertDialog(
                onDismissRequest = { selectedMessageToDelete = null },
                title = { Text("Delete Message?") },
                text = { Text("This will remove this message safely from your local Room database store.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            selectedMessageToDelete?.let { viewModel.deleteMessage(it) }
                            selectedMessageToDelete = null
                        }
                    ) {
                        Text("Delete", color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { selectedMessageToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // PocketPal model setup configuration panel setup
        if (showPocketPalPanel) {
            PocketPalEnginePanel(
                viewModel = viewModel,
                uploadedLlmModelName = uploadedLlmModelName,
                uploadedVoiceModelName = uploadedVoiceModelName,
                isLlmToVoiceConnecting = isLlmToVoiceConnecting,
                systemPrompt = systemPromptState,
                onUpdateSystemPrompt = { viewModel.updateSystemPrompt(it) },
                personaName = personaName,
                onUpdatePersonaName = { viewModel.updateOutputPersonaName(it) },
                personaProfileImageUri = personaProfileImageUri,
                onLaunchProfileImagePicker = { profileImageLauncher.launch("image/*") },
                customGalleryPhotosCount = customGalleryPhotos.size,
                onLaunchGalleryPicker = { galleryPickerLauncher.launch("image/*") },
                onLaunchLlmPicker = { llmFileLauncher.launch("*/*") },
                onLaunchVoicePicker = { voiceFileLauncher.launch("*/*") },
                onSelectLlm = { viewModel.setLlmModel(it) },
                onSelectVoice = { viewModel.setVoiceModel(it) },
                onToggleConnection = { viewModel.setLlmToVoiceConnecting(it) },
                onDismiss = { showPocketPalPanel = false }
            )
        }

        // Main chat viewport
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                // Beautiful WhatsApp subtle background grid/pattern line drawing (completely self-contained!)
                .drawBehind {
                    val canvasWidth = size.width
                    val canvasHeight = size.height
                    
                    // Simple, soft-tone stylized background doodle pattern
                    val patternSpacing = 64.dp.toPx()
                    val strokeColor = Color(0x06000000)
                    
                    var x = 0f
                    while (x < canvasWidth) {
                        drawLine(
                            color = strokeColor,
                            start = Offset(x, 0f),
                            end = Offset(x, canvasHeight),
                            strokeWidth = 1.dp.toPx()
                        )
                        x += patternSpacing
                    }
                    
                    var y = 0f
                    while (y < canvasHeight) {
                        drawLine(
                            color = strokeColor,
                            start = Offset(0f, y),
                            end = Offset(canvasWidth, y),
                            strokeWidth = 1.dp.toPx()
                        )
                        y += patternSpacing
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                
                // List of Messages
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(
                            message = message,
                            viewModel = viewModel,
                            isPlaying = activePlayingVoiceId == message.id,
                            playbackProgress = voiceProgress[message.id] ?: 0.0f,
                            onLongClick = {
                                selectedMessageToDelete = message
                            }
                        )
                    }

                    // Simulated small delay typing text inside bubbles
                    if (isTyping) {
                        item {
                            TypingBubblePlaceholder()
                        }
                    }
                }

                // Dynamic Input bar panel matching iOS/Android standard WhatsApp
                ChatInputBar(
                    textInput = textInput,
                    onValueChange = { textInput = it },
                    onSendText = {
                        viewModel.sendTextMessage(textInput)
                        textInput = ""
                        keyboardController?.hide()
                    },
                    onTriggerSelfie = {
                        viewModel.sendUserSelfie()
                    },
                    onSendVoiceMessage = { duration ->
                        viewModel.sendVoiceMessage(duration)
                    }
                )
            }
        }
    }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: MessageEntity,
    viewModel: ChatViewModel,
    isPlaying: Boolean,
    playbackProgress: Float,
    onLongClick: () -> Unit
) {
    val WhatsAppBubbleSent = LocalWhatsAppColors.current.bubbleSent
    val WhatsAppBubbleReceived = LocalWhatsAppColors.current.bubbleReceived
    val WhatsAppBorderSent = LocalWhatsAppColors.current.borderSent
    val msgTextColor = if (LocalWhatsAppColors.current.screenBg != Color(0xFFF9FAFB)) Color(0xFFE9EDEF) else Color(0xFF111B21)

    val isSender = message.isSender
    val alignment = if (isSender) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleColor = if (isSender) WhatsAppBubbleSent else WhatsAppBubbleReceived
    
    // Bubble shapes with distinctive WhatsApp tail corners
    val bubbleShape = if (isSender) {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 0.dp,
            bottomEnd = 16.dp,
            bottomStart = 16.dp
        )
    } else {
        RoundedCornerShape(
            topStart = 0.dp,
            topEnd = 16.dp,
            bottomEnd = 16.dp,
            bottomStart = 16.dp
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bubble_${message.id}"),
        contentAlignment = alignment
    ) {
        Surface(
            color = bubbleColor,
            shape = bubbleShape,
            tonalElevation = 1.dp,
            border = if (isSender) androidx.compose.foundation.BorderStroke(1.dp, WhatsAppBorderSent) else null,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(
                    onClick = {
                        if (message.type == "VOICE") {
                            viewModel.togglePlayVoiceMessage(message.id, message.voiceDuration ?: 5)
                        }
                    },
                    onLongClick = onLongClick
                )
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                // Parse message type layout
                when (message.type) {
                    "IMAGE" -> {
                        ImageBubbleContent(
                            assetPath = message.extraPath ?: "",
                            viewModel = viewModel
                        )
                    }
                    "VOICE" -> {
                        VoiceBubbleContent(
                            durationSeconds = message.voiceDuration ?: 5,
                            isPlaying = isPlaying,
                            progress = playbackProgress,
                            isSender = isSender
                        )
                    }
                    else -> {
                        // Standard text bubble
                        Text(
                            text = message.content,
                            color = msgTextColor,
                            fontSize = 15.sp,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                // Bottom sub-row: Timestamp and double ticks
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val formattedTime = remember(message.timestamp) {
                        try {
                            val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
                            sdf.format(Date(message.timestamp))
                        } catch (e: Exception) {
                            "12:00 PM"
                        }
                    }

                    Text(
                        text = formattedTime,
                        fontSize = 10.sp,
                        color = Color.Gray
                    )

                    if (isSender) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = "Read status ticks",
                            tint = if (message.type == "VOICE" && playbackProgress > 0.1f) {
                                WhatsAppDoubleTickBlue
                            } else {
                                WhatsAppDoubleTickGray
                            },
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ImageBubbleContent(
    assetPath: String,
    viewModel: ChatViewModel
) {
    val bitmapCache by viewModel.bitmapCache.collectAsState()
    val bitmap = remember(assetPath, bitmapCache) {
        bitmapCache[assetPath]
    }
    LaunchedEffect(assetPath) {
        if (!bitmapCache.containsKey(assetPath)) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                viewModel.getOrLoadSelfieBitmap(assetPath)
            }
        }
    }

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFA5C0A1)),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Selfie photo portrait",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // Small gradient on base of image
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.05f)
                            )
                        }
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = WhatsAppLightTeal,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Loading selfie file...",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
            }
            
            // Photo trigger tag
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "Selfie 📸",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Selfie requested offline via pattern",
            fontSize = 11.sp,
            color = Color.Black.copy(alpha = 0.6f)
        )
    }
}

@Composable
fun VoiceBubbleContent(
    durationSeconds: Int,
    isPlaying: Boolean,
    progress: Float,
    isSender: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        // Contact indicator (Left profile for standard VN)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0xFF22C55E)) // Green-500 tone for classic look
        ) {
            IconButton(
                onClick = {}, // Handled by bubble parent combo click
                enabled = false,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Audio Progression bar tracking simulation
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                // Wave bar representations
                val totalBars = 16
                for (i in 0 until totalBars) {
                    val completionLimit = i.toFloat() / totalBars.toFloat()
                    val barTint = if (progress >= completionLimit) {
                        Color(0xFF22C55E) // Green-500 active played wave
                    } else {
                        Color(0xFFD1D5DB) // Gray-300 unplayed wave
                    }
                    
                    // Wavy heights determined dynamically per bar index
                    val wavyHeight = remember(i) { (4 + (i * 7) % 11).dp }
                    
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(wavyHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .background(barTint)
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Duration state text
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val currentSecondsPlay = (progress * durationSeconds).toInt()
                Text(
                    text = String.format("0:%02d", if (isPlaying) currentSecondsPlay else durationSeconds),
                    fontSize = 11.sp,
                    color = Color.Gray
                )
                Text(
                    text = "🎙️ Voice Clip",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
fun TypingBubblePlaceholder() {
    val WhatsAppBubbleReceived = LocalWhatsAppColors.current.bubbleReceived
    val WhatsAppGreenPrimary = LocalWhatsAppColors.current.greenPrimary
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            color = WhatsAppBubbleReceived,
            shape = RoundedCornerShape(
                topStart = 0.dp,
                topEnd = 12.dp,
                bottomEnd = 12.dp,
                bottomStart = 12.dp
            ),
            modifier = Modifier.width(80.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Continuous pulse circle dots
                val infinitelyAnimatedDots = remember { listOf(0f, 1f, 2f) }
                infinitelyAnimatedDots.forEach { index ->
                    var dotScale by remember { mutableStateOf(0.4f) }
                    LaunchedEffect(Unit) {
                        delay(index.toLong() * 200)
                        while (true) {
                            dotScale = 1f
                            delay(300)
                            dotScale = 0.4f
                            delay(300)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(WhatsAppGreenPrimary.copy(alpha = dotScale))
                    )
                }
            }
        }
    }
}

@Composable
fun ChatInputBar(
    textInput: String,
    onValueChange: (String) -> Unit,
    onSendText: () -> Unit,
    onTriggerSelfie: () -> Unit,
    onSendVoiceMessage: (Int) -> Unit
) {
    val WhatsAppGreenPrimary = LocalWhatsAppColors.current.greenPrimary
    val WhatsAppDoubleTickGray = LocalWhatsAppColors.current.headerIcon
    val cardBg = LocalWhatsAppColors.current.cardBg
    val headerText = LocalWhatsAppColors.current.headerText

    var isRecordingMode by remember { mutableStateOf(false) }
    var recordingTimer by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    // Recording duration counting
    LaunchedEffect(isRecordingMode) {
        if (isRecordingMode) {
            recordingTimer = 0
            while (isRecordingMode) {
                delay(1000)
                recordingTimer++
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Main input card holder shape
        Row(
            modifier = Modifier
                .weight(1f)
                .background(cardBg, CircleShape)
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Emoji smile symbol button
            IconButton(
                onClick = {}, // Decorative emoji launcher
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SentimentSatisfied,
                    contentDescription = "Emoji picker attachment",
                    tint = WhatsAppDoubleTickGray
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            if (isRecordingMode) {
                // Display user feedback recording
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color.Red)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = String.format("REC 0:%02d", recordingTimer),
                        color = Color.Red,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "(Tap Mic to save clip)",
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                }
            } else {
                // Standard editable input field
                TextField(
                    value = textInput,
                    onValueChange = onValueChange,
                    placeholder = {
                        Text(
                            text = "Message",
                            color = WhatsAppDoubleTickGray,
                            fontSize = 15.sp
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = headerText,
                        unfocusedTextColor = headerText,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Default
                    )
                )

                // Attach file option
                IconButton(
                    onClick = onTriggerSelfie,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AttachFile,
                        contentDescription = "Trigger Selfie attachment share",
                        tint = WhatsAppDoubleTickGray
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Camera selfie prompt option
                IconButton(
                    onClick = onTriggerSelfie,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = "Trigger Quick selfie capture",
                        tint = WhatsAppDoubleTickGray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Float Green Round action button: Voice microphone OR Send arrow
        val hasContentToTranslate = textInput.trim().isNotEmpty()
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(WhatsAppGreenPrimary)
                .clickable {
                    if (hasContentToTranslate) {
                        onSendText()
                    } else {
                        if (isRecordingMode) {
                            // Turn off recording and compile
                            isRecordingMode = false
                            val duration = if (recordingTimer <= 0) 3 else recordingTimer
                            onSendVoiceMessage(duration)
                        } else {
                            // Start mock recording interaction
                            isRecordingMode = true
                        }
                    }
                }
                .testTag("action_mic_send_button")
        ) {
            Icon(
                imageVector = if (hasContentToTranslate) {
                    Icons.AutoMirrored.Filled.Send
                } else {
                    if (isRecordingMode) Icons.Default.Stop else Icons.Default.Mic
                },
                contentDescription = if (hasContentToTranslate) "Send Text Message button" else "Voice audio record trigger",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun PocketPalEnginePanel(
    viewModel: ChatViewModel,
    uploadedLlmModelName: String?,
    uploadedVoiceModelName: String?,
    isLlmToVoiceConnecting: Boolean,
    systemPrompt: String,
    onUpdateSystemPrompt: (String) -> Unit,
    personaName: String,
    onUpdatePersonaName: (String) -> Unit,
    personaProfileImageUri: String?,
    onLaunchProfileImagePicker: () -> Unit,
    customGalleryPhotosCount: Int,
    onLaunchGalleryPicker: () -> Unit,
    onLaunchLlmPicker: () -> Unit,
    onLaunchVoicePicker: () -> Unit,
    onSelectLlm: (String?) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onToggleConnection: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var customLlmInput by remember { mutableStateOf("") }
    var customVoiceInput by remember { mutableStateOf("") }

    val WhatsAppGreenPrimary = LocalWhatsAppColors.current.greenPrimary
    val cardBg = LocalWhatsAppColors.current.cardBg
    val screenBg = LocalWhatsAppColors.current.screenBg
    val headerText = LocalWhatsAppColors.current.headerText
    val secondaryText = LocalWhatsAppColors.current.secondaryText

    val bitmapCache by viewModel.bitmapCache.collectAsState()

    // Upload simulation states
    var isSimulatingUpload by remember { mutableStateOf(false) }
    var uploadTargetType by remember { mutableStateOf("") } // "LLM" or "Voice"
    var uploadStatusMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (!isSimulatingUpload) onDismiss() }
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = screenBg),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("pocketpal_config_card"),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WhatsAppGreenPrimary.copy(alpha = 0.15f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "PocketPal Settings Icon",
                            tint = WhatsAppGreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PocketPal Core Engine",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111827)
                        )
                        Text(
                            text = "Bind local models on-device",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSimulatingUpload,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss configuration overlay",
                            tint = Color.Gray
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFE5E7EB))

                // Active Simulation Loader Overlay Block
                if (isSimulatingUpload) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = WhatsAppGreenPrimary.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "OFFLINE COMPILER ACTIVE ⚡",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = WhatsAppGreenPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            CircularProgressIndicator(
                                color = WhatsAppGreenPrimary,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = uploadStatusMessage,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = secondaryText
                            )
                        }
                    }
                }

                // 00. IDENTITY CONFIG CARD
                val panelAvatarBitmap = remember(personaProfileImageUri, bitmapCache) {
                    personaProfileImageUri?.let { bitmapCache[it] }
                }
                LaunchedEffect(personaProfileImageUri) {
                    personaProfileImageUri?.let { uri ->
                        if (!bitmapCache.containsKey(uri)) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                viewModel.getOrLoadSelfieBitmap(uri)
                            }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "IDENTITY CONFIGURATION",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = WhatsAppGreenPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Change the avatar photo and direct chat display name.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 14.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Avatar on Left
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF3F4F6))
                                    .clickable { onLaunchProfileImagePicker() }
                                    .testTag("avatar_profile_uploader_box")
                            ) {
                                if (panelAvatarBitmap != null) {
                                    androidx.compose.foundation.Image(
                                        bitmap = panelAvatarBitmap.asImageBitmap(),
                                        contentDescription = "Configured Avatar Image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    // Subtle camera icon overlay
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoCamera,
                                            contentDescription = "Edit photo icon overlay",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoCamera,
                                            contentDescription = "Default setup photo icon",
                                            tint = WhatsAppGreenPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "TAP CHG",
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WhatsAppGreenPrimary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            // Name field on Right
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "DISPLAY NAME",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Gray
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedTextField(
                                    value = personaName,
                                    onValueChange = { onUpdatePersonaName(it) },
                                    placeholder = { Text("Offline AI", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("persona_name_input"),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = WhatsAppGreenPrimary,
                                        unfocusedBorderColor = Color(0xFFE5E7EB)
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Fast Persona Presets row
                        Text(
                            text = "NAME QUICK PRESETS",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("🤖 Jarvis", "🧜‍♀️ PocketPal", "🦸‍♂️ Alpha", "🕵️‍♂️ Sherlock").forEach { namePreset ->
                                Button(
                                    onClick = { onUpdatePersonaName(namePreset) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(28.dp)
                                ) {
                                    Text(namePreset, fontSize = 9.sp, color = secondaryText)
                                }
                            }
                        }
                    }
                }

                // 0. SYSTEM PROMPT DESIGN CONFIG CARD
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "SYSTEM PROMPT CONFIGURATION",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = WhatsAppGreenPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Updates real-time local intelligence tone parameters.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 14.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = systemPrompt,
                            onValueChange = { onUpdateSystemPrompt(it) },
                            placeholder = { Text("You are a supportive voice assistant...", fontSize = 12.sp) },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("system_prompt_input"),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = WhatsAppGreenPrimary,
                                unfocusedBorderColor = Color(0xFFE5E7EB)
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("😊 Sweet", "🏴‍☠️ Pirate", "😠 Angry", "🤓 Genius").forEach { preset ->
                                Button(
                                    onClick = {
                                        val mapping = when (preset) {
                                            "😊 Sweet" -> "You are an extremely sweet and friendly, loving local virtual assistant."
                                            "🏴‍☠️ Pirate" -> "You are a funny, high-spirited virtual pirate assistant. Talk like a real sea captain!"
                                            "😠 Angry" -> "You are a sassy, extremely angry and grumpy assistant. Express extreme annoyance."
                                            "🤓 Genius" -> "You are an absolute genius developer assistant. Talk logically using compiler jargon."
                                            else -> "You are a helpful assistant."
                                        }
                                        onUpdateSystemPrompt(mapping)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(28.dp)
                                ) {
                                    Text(preset, fontSize = 9.sp, color = secondaryText)
                                }
                            }
                        }
                    }
                }

                // 1. Current Active Hardware Pipeline Badges Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "ACTIVE INTEGRATION CONFIG",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = WhatsAppGreenPrimary
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))

                        // GGUF LLM Row Badge
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = "Active model CPU",
                                tint = Color.Gray,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "LLM Engine (GGUF):",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.Gray
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = uploadedLlmModelName ?: "Simulated Default",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uploadedLlmModelName != null) WhatsAppGreenPrimary else Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("status_llm_badge")
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Voice ONNX Row Badge
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.KeyboardVoice,
                                contentDescription = "Active speech synthesizer",
                                tint = Color.Gray,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Voice Synth (ONNX):",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.Gray
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = uploadedVoiceModelName ?: "Simulated Default",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uploadedVoiceModelName != null) WhatsAppGreenPrimary else Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("status_voice_badge")
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Pipeline state Row Badge
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = "Piping connected status bar",
                                tint = Color.Gray,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Piping Connection Status:",
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = if (isLlmToVoiceConnecting) "CONNECTED 🔗" else "MANUAL DISPATCH 🔓",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isLlmToVoiceConnecting) WhatsAppGreenPrimary else Color(0xFFDC2626)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. Direct Pipeline Connection Control Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connect LLM ➡️ Voice",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = headerText
                            )
                            Text(
                                text = "Pipes generated LLM text responses directly into acoustic ONNX voice speech.",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                lineHeight = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isLlmToVoiceConnecting,
                            onCheckedChange = { onToggleConnection(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = WhatsAppGreenPrimary,
                                uncheckedThumbColor = Color.Gray,
                                uncheckedTrackColor = Color(0xFFE5E7EB)
                            ),
                            modifier = Modifier.testTag("pocketpal_pipeline_switch")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. LLM Uploader Card (.gguf)
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "UPLOAD LLM MODEL (.GGUF)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = headerText
                        )
                        Text(
                            text = "Pre-loaded high-speed presets available:",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        // LLM Preset Chips Group
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Llama-3-8B.gguf", "Phi-3-Mini.gguf", "Mistral-7B.gguf").forEach { modelName ->
                                val isSelected = uploadedLlmModelName == modelName
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isSimulatingUpload = true
                                            uploadTargetType = "LLM"
                                            uploadStatusMessage = "Mapping memory segment indices of $modelName..."
                                            delay(700)
                                            uploadStatusMessage = "Unpacking GGUF weights into safe memory pools..."
                                            delay(600)
                                            uploadStatusMessage = "Initializing compute shaders..."
                                            delay(500)
                                            onSelectLlm(modelName)
                                            isSimulatingUpload = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) WhatsAppGreenPrimary else Color(0xFFF3F4F6)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                ) {
                                    Text(
                                        text = modelName.substringBefore(".gguf"),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF4B5563)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Custom Upload Input Panel
                        Text(
                            text = "Or upload custom binary from storage:",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = customLlmInput,
                                onValueChange = { customLlmInput = it },
                                placeholder = { Text("llama-custom-chat.gguf", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("custom_llm_input_field"),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = WhatsAppGreenPrimary,
                                    unfocusedBorderColor = Color(0xFFE5E7EB)
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    val input = customLlmInput.trim()
                                    if (input.isNotEmpty()) {
                                        val finalName = if (input.endsWith(".gguf")) input else "$input.gguf"
                                        scope.launch {
                                            isSimulatingUpload = true
                                            uploadTargetType = "LLM"
                                            uploadStatusMessage = "Connecting to storage provider path..."
                                            delay(650)
                                            uploadStatusMessage = "Transferring $finalName (10% ... 45% ... 90%)"
                                            delay(800)
                                            uploadStatusMessage = "Validating binary checksum signatures..."
                                            delay(500)
                                            onSelectLlm(finalName)
                                            customLlmInput = ""
                                            isSimulatingUpload = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isSimulatingUpload && customLlmInput.trim().isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("custom_llm_submit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Upload,
                                    contentDescription = "Upload Llm file button",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onLaunchLlmPicker,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, WhatsAppGreenPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("select_llm_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = "Folder Pick Icon",
                                tint = WhatsAppGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Select .gguf model from File Manager 📂",
                                fontSize = 11.sp,
                                color = WhatsAppGreenPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 4. Voice Model Uploader Card (.onnx)
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "UPLOAD VOICE ACOUSTIC MODEL (.ONNX)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = headerText
                        )
                        Text(
                            text = "Pre-loaded physical synthesized voices:",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        // Voice Preset Chips Group
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Jenny-tts.onnx", "Ryan-tts.onnx", "LJSpeech-tts.onnx").forEach { voiceName ->
                                val isSelected = uploadedVoiceModelName == voiceName
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isSimulatingUpload = true
                                            uploadTargetType = "Voice"
                                            uploadStatusMessage = "Reading acoustic waveform parameters for $voiceName..."
                                            delay(700)
                                            uploadStatusMessage = "Mapping token vocalization matrices..."
                                            delay(600)
                                            uploadStatusMessage = "Acoustics ready!"
                                            delay(300)
                                            onSelectVoice(voiceName)
                                            isSimulatingUpload = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) WhatsAppGreenPrimary else Color(0xFFF3F4F6)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                ) {
                                    Text(
                                        text = voiceName.substringBefore("-tts"),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF4B5563)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Custom Voice Input Panel
                        Text(
                            text = "Or upload custom vocal profiles:",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = customVoiceInput,
                                onValueChange = { customVoiceInput = it },
                                placeholder = { Text("custom-cloned-voice.onnx", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("custom_voice_input_field"),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = WhatsAppGreenPrimary,
                                    unfocusedBorderColor = Color(0xFFE5E7EB)
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    val input = customVoiceInput.trim()
                                    if (input.isNotEmpty()) {
                                        val finalName = if (input.endsWith(".onnx")) input else "$input.onnx"
                                        scope.launch {
                                            isSimulatingUpload = true
                                            uploadTargetType = "Voice"
                                            uploadStatusMessage = "Decompressing sound wave package..."
                                            delay(650)
                                            uploadStatusMessage = "Registering acoustic weights for $finalName..."
                                            delay(800)
                                            uploadStatusMessage = "Phoneme token map loaded successfully!"
                                            delay(400)
                                            onSelectVoice(finalName)
                                            customVoiceInput = ""
                                            isSimulatingUpload = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isSimulatingUpload && customVoiceInput.trim().isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("custom_voice_submit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Upload,
                                    contentDescription = "Upload Voice file button",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onLaunchVoicePicker,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, WhatsAppGreenPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("select_voice_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = "Folder Pick Icon",
                                tint = WhatsAppGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Select .onnx profile from File Manager 📂",
                                fontSize = 11.sp,
                                color = WhatsAppGreenPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 5. BULK GALLERY PICTURE customize
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "BULK PHOTO GALLERY CUSTOMIZATION",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = WhatsAppGreenPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Import local images directly from your gallery in bulk. Randomly selects among them during '[SEND_SELFIE]' triggers.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 14.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Collections,
                                contentDescription = "Active pool counter icon",
                                tint = WhatsAppGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Registered Selfie Pool Size:",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = if (customGalleryPhotosCount > 0) "$customGalleryPhotosCount photos 🌟" else "0 photos (Using Asset Defaults)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = if (customGalleryPhotosCount > 0) WhatsAppGreenPrimary else Color.Gray,
                                modifier = Modifier.testTag("gallery_pool_counter")
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = onLaunchGalleryPicker,
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("bulk_gallery_upload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Gallery upload icon",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Upload Photos in Bulk from Gallery 📸",
                                fontSize = 12.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Bottom Close button out
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pocketpal_dialog_ok_button")
                ) {
                    Text(
                        text = "Initialize Loaded Engines",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/**
 * Helper to query open content providers or local URI paths and extract
 * the original filename for dynamic displaying to the user.
 */
fun getFileNameFromUri(context: android.content.Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        var cursor: android.database.Cursor? = null
        try {
            cursor = context.contentResolver.query(uri, null, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        } catch (e: Exception) {
            // ignore
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}

@Composable
fun ModelInputSetupScreen(
    uploadedLlmModelName: String?,
    uploadedVoiceModelName: String?,
    personaName: String,
    systemPromptState: String,
    palette: WhatsAppColorPalette,
    onSubmit: (String, String, String, String) -> Unit
) {
    var llmTemp by remember { mutableStateOf(uploadedLlmModelName ?: "Meta-Llama-3-8B-Instruct-Q4_K_M.gguf") }
    var voiceTemp by remember { mutableStateOf(uploadedVoiceModelName ?: "vits-sherpa-en.onnx") }
    var personaTemp by remember { mutableStateOf(personaName) }
    var promptTemp by remember { mutableStateOf(systemPromptState) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.cardBg),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .padding(vertical = 16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Group
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Model Setup Icon",
                        tint = palette.greenPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                    Column {
                        Text(
                            text = "Model Setup Core",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.headerText
                        )
                        Text(
                            text = "Initialize local LLM & Speech Synthesis Parameters",
                            fontSize = 11.sp,
                            color = palette.secondaryText
                        )
                    }
                }

                HorizontalDivider(color = Color(0x15000000), thickness = 1.dp)

                // LLM Input View
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Local LLM File Name (.gguf)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.headerText
                    )
                    OutlinedTextField(
                        value = llmTemp,
                        onValueChange = { llmTemp = it },
                        modifier = Modifier.fillMaxWidth().testTag("setup_llm_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.headerText,
                            unfocusedTextColor = palette.headerText,
                            focusedBorderColor = palette.greenPrimary,
                            unfocusedBorderColor = Color(0x30000000)
                        ),
                        singleLine = true
                    )
                }

                // Voice ONNX Input View
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Voice ONNX File Name (.onnx)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.headerText
                    )
                    OutlinedTextField(
                        value = voiceTemp,
                        onValueChange = { voiceTemp = it },
                        modifier = Modifier.fillMaxWidth().testTag("setup_voice_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.headerText,
                            unfocusedTextColor = palette.headerText,
                            focusedBorderColor = palette.greenPrimary,
                            unfocusedBorderColor = Color(0x30000000)
                        ),
                        singleLine = true
                    )
                }

                // Persona Input View
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Assistant Persona Name",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.headerText
                    )
                    OutlinedTextField(
                        value = personaTemp,
                        onValueChange = { personaTemp = it },
                        modifier = Modifier.fillMaxWidth().testTag("setup_persona_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.headerText,
                            unfocusedTextColor = palette.headerText,
                            focusedBorderColor = palette.greenPrimary,
                            unfocusedBorderColor = Color(0x30000000)
                        ),
                        singleLine = true
                    )
                }

                // System Prompt Input View
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "System Instruction Prompt",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.headerText
                    )
                    OutlinedTextField(
                        value = promptTemp,
                        onValueChange = { promptTemp = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp)
                            .testTag("setup_prompt_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.headerText,
                            unfocusedTextColor = palette.headerText,
                            focusedBorderColor = palette.greenPrimary,
                            unfocusedBorderColor = Color(0x30000000)
                        ),
                        maxLines = 4
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        if (llmTemp.isNotBlank() && voiceTemp.isNotBlank()) {
                            onSubmit(llmTemp, voiceTemp, personaTemp, promptTemp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("setup_submit_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.greenPrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "Initialize Model & Open Chat",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
