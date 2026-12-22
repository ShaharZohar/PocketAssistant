package com.example.pocketassistant

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.example.pocketassistant.service.AppLifecycleTracker
import com.example.pocketassistant.service.TaskMonitorService
import com.example.pocketassistant.ui.AssistantMode
import com.example.pocketassistant.ui.AssistantScreen
import com.example.pocketassistant.ui.AssistantViewModel
import com.example.pocketassistant.ui.AvatarScreen
import com.example.pocketassistant.ui.ChatSessionsScreen
import com.example.pocketassistant.ui.SystemStatsScreen
import com.example.pocketassistant.ui.theme.PocketAssistantTheme
import com.example.pocketassistant.voice.VoiceManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var voiceManager: VoiceManager
    private val viewModel: AssistantViewModel by viewModels()

    private val requestAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean -> }

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voiceManager = VoiceManager(this)
        lifecycleScope.launch {
            viewModel.hostIp.collect { ip ->
                voiceManager.setRelayHost(ip)
            }
        }
        checkAndRequestAudioPermission()
        checkAndRequestNotificationPermission()

        // Match system bar colors to dark cosmic theme and ensure status icons are light (white)
        window.statusBarColor = android.graphics.Color.parseColor("#0F0C20")
        window.navigationBarColor = android.graphics.Color.parseColor("#090714")
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        setContent {
            PocketAssistantTheme {
                val configuration = LocalConfiguration.current
                val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val isTablet = configuration.screenWidthDp >= 600
                val useNavigationRail = isTablet || isLandscape
                val assistantName by viewModel.assistantName.collectAsState()
                var selectedTab by remember { mutableStateOf(1) }
                val continuousMode by voiceManager.isContinuousMode.collectAsState()
                val systemProcesses by viewModel.systemProcesses.collectAsState()
                val coroutineScope = rememberCoroutineScope()

                // Auto-refresh host telemetry while viewing the Stats tab
                LaunchedEffect(selectedTab) {
                    if (selectedTab == 4) {
                        while (true) {
                            viewModel.fetchSystemProcesses()
                            delay(5000L)
                        }
                    }
                }

                // Speech completion listener: only restarts listening if continuous mode is enabled
                // AND the last message was a voice input (replying to a voice message).
                // If a message was typed manually, manual flow continues without opening the mic.
                DisposableEffect(voiceManager, continuousMode) {
                    voiceManager.onSpeechCompletedListener = {
                        if (continuousMode && !viewModel.isProcessing.value) {
                            coroutineScope.launch {
                                delay(500)
                                if (voiceManager.isContinuousModeEnabled &&
                                    !viewModel.isProcessing.value &&
                                    !voiceManager.isListening.value &&
                                    viewModel.lastInputSource.value == com.example.pocketassistant.ui.InputSource.VOICE) {
                                    voiceManager.startListening(inactivityTimeoutMillis = 8000L)
                                }
                            }
                        }
                    }
                    onDispose {
                        voiceManager.onSpeechCompletedListener = null
                    }
                }

                Scaffold(
                    containerColor = Color(0xFF0F0C20),
                    bottomBar = {
                        if (!useNavigationRail) {
                            Surface(
                                color = Color(0xFF090714),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                NavigationBar(
                                    modifier = Modifier
                                        .navigationBarsPadding()
                                        .height(54.dp),
                                    containerColor = Color.Transparent,
                                    tonalElevation = 0.dp
                                ) {
                                    NavigationBarItem(
                                        selected = selectedTab == 0,
                                        onClick = {
                                            selectedTab = 0
                                            viewModel.ensureModeSession(AssistantMode.OLLAMA_CHAT, voiceManager)
                                        },
                                        icon = {
                                            Icon(
                                                Icons.Default.ChatBubble,
                                                contentDescription = "Chat",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                "Chat",
                                                fontSize = 11.sp,
                                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color(0xFF00E5FF),
                                            selectedTextColor = Color(0xFF00E5FF),
                                            unselectedIconColor = Color(0x77FFFFFF),
                                            unselectedTextColor = Color(0x77FFFFFF),
                                            indicatorColor = Color(0x2E00E5FF)
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 1,
                                        onClick = {
                                            selectedTab = 1
                                            viewModel.ensureModeSession(AssistantMode.OLLAMA_CHAT, voiceManager)
                                        },
                                        icon = {
                                            Icon(
                                                Icons.Default.AutoAwesome,
                                                contentDescription = assistantName,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                assistantName,
                                                fontSize = 11.sp,
                                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color(0xFF00E5FF),
                                            selectedTextColor = Color(0xFF00E5FF),
                                            unselectedIconColor = Color(0x77FFFFFF),
                                            unselectedTextColor = Color(0x77FFFFFF),
                                            indicatorColor = Color(0x2E00E5FF)
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 2,
                                        onClick = {
                                            selectedTab = 2
                                            viewModel.ensureModeSession(AssistantMode.CLAUDE_CODE, voiceManager)
                                        },
                                        icon = {
                                            Icon(
                                                Icons.Default.Terminal,
                                                contentDescription = "Controller",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                "Controller",
                                                fontSize = 11.sp,
                                                fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color(0xFF00FF7F),
                                            selectedTextColor = Color(0xFF00FF7F),
                                            unselectedIconColor = Color(0x77FFFFFF),
                                            unselectedTextColor = Color(0x77FFFFFF),
                                            indicatorColor = Color(0x2E00FF7F)
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 3,
                                        onClick = { selectedTab = 3 },
                                        icon = {
                                            Icon(
                                                Icons.Default.Forum,
                                                contentDescription = "Sessions",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                "Sessions",
                                                fontSize = 11.sp,
                                                fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color(0xFF00E5FF),
                                            selectedTextColor = Color(0xFF00E5FF),
                                            unselectedIconColor = Color(0x77FFFFFF),
                                            unselectedTextColor = Color(0x77FFFFFF),
                                            indicatorColor = Color(0x2E00E5FF)
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 4,
                                        onClick = {
                                            selectedTab = 4
                                            viewModel.fetchSystemProcesses()
                                        },
                                        icon = {
                                            Icon(
                                                Icons.Default.Memory,
                                                contentDescription = "Stats",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                "Stats",
                                                fontSize = 11.sp,
                                                fontWeight = if (selectedTab == 4) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color(0xFF00FFC2),
                                            selectedTextColor = Color(0xFF00FFC2),
                                            unselectedIconColor = Color(0x77FFFFFF),
                                            unselectedTextColor = Color(0x77FFFFFF),
                                            indicatorColor = Color(0x2E00FFC2)
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = Color(0xFF090714),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .width(if (isTablet) 76.dp else 64.dp)
                            ) {
                                Spacer(modifier = Modifier.height(8.dp))
                                NavigationRailItem(
                                    selected = selectedTab == 0,
                                    onClick = {
                                        selectedTab = 0
                                        viewModel.ensureModeSession(AssistantMode.OLLAMA_CHAT, voiceManager)
                                    },
                                    icon = { Icon(Icons.Default.ChatBubble, contentDescription = "Chat", modifier = Modifier.size(20.dp)) },
                                    label = { Text("Chat", fontSize = 10.sp, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0x77FFFFFF),
                                        unselectedTextColor = Color(0x77FFFFFF),
                                        indicatorColor = Color(0x2E00E5FF)
                                    )
                                )
                                NavigationRailItem(
                                    selected = selectedTab == 1,
                                    onClick = {
                                        selectedTab = 1
                                        viewModel.ensureModeSession(AssistantMode.OLLAMA_CHAT, voiceManager)
                                    },
                                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = assistantName, modifier = Modifier.size(20.dp)) },
                                    label = { Text("Avatar", fontSize = 10.sp, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0x77FFFFFF),
                                        unselectedTextColor = Color(0x77FFFFFF),
                                        indicatorColor = Color(0x2E00E5FF)
                                    )
                                )
                                NavigationRailItem(
                                    selected = selectedTab == 2,
                                    onClick = {
                                        selectedTab = 2
                                        viewModel.ensureModeSession(AssistantMode.CLAUDE_CODE, voiceManager)
                                    },
                                    icon = { Icon(Icons.Default.Terminal, contentDescription = "Controller", modifier = Modifier.size(20.dp)) },
                                    label = { Text("Claude", fontSize = 10.sp, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00FF7F),
                                        selectedTextColor = Color(0xFF00FF7F),
                                        unselectedIconColor = Color(0x77FFFFFF),
                                        unselectedTextColor = Color(0x77FFFFFF),
                                        indicatorColor = Color(0x2E00FF7F)
                                    )
                                )
                                NavigationRailItem(
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 },
                                    icon = { Icon(Icons.Default.Forum, contentDescription = "Sessions", modifier = Modifier.size(20.dp)) },
                                    label = { Text("Sessions", fontSize = 10.sp, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0x77FFFFFF),
                                        unselectedTextColor = Color(0x77FFFFFF),
                                        indicatorColor = Color(0x2E00E5FF)
                                    )
                                )
                                NavigationRailItem(
                                    selected = selectedTab == 4,
                                    onClick = {
                                        selectedTab = 4
                                        viewModel.fetchSystemProcesses()
                                    },
                                    icon = { Icon(Icons.Default.Memory, contentDescription = "Stats", modifier = Modifier.size(20.dp)) },
                                    label = { Text("Stats", fontSize = 10.sp, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00FFC2),
                                        selectedTextColor = Color(0xFF00FFC2),
                                        unselectedIconColor = Color(0x77FFFFFF),
                                        unselectedTextColor = Color(0x77FFFFFF),
                                        indicatorColor = Color(0x2E00FFC2)
                                    )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(Color(0x1EFFFFFF))
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            when (selectedTab) {
                                0 -> AssistantScreen(
                                    viewModel = viewModel,
                                    voiceManager = voiceManager,
                                    isLandscape = isLandscape,
                                    isControllerMode = false
                                )
                                1 -> AvatarScreen(
                                    viewModel = viewModel,
                                    voiceManager = voiceManager,
                                    isLandscape = isLandscape
                                )
                                2 -> AssistantScreen(
                                    viewModel = viewModel,
                                    voiceManager = voiceManager,
                                    isLandscape = isLandscape,
                                    isControllerMode = true
                                )
                                3 -> ChatSessionsScreen(
                                    viewModel = viewModel,
                                    onSelectSession = { sessionId ->
                                        viewModel.switchSession(sessionId, voiceManager)
                                        selectedTab = if (viewModel.mode.value == AssistantMode.CLAUDE_CODE) 2 else 0
                                    },
                                    onNewChat = {
                                        viewModel.createNewSession("New Chat", voiceManager, AssistantMode.OLLAMA_CHAT)
                                        selectedTab = 0
                                    },
                                    isLandscape = isLandscape
                                )
                                4 -> SystemStatsScreen(
                                    stats = systemProcesses,
                                    onRefresh = { viewModel.fetchSystemProcesses() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkAndRequestAudioPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun checkAndRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLifecycleTracker.isAppInForeground = true
        TaskMonitorService.cancelAllNotifications(this)
    }

    override fun onResume() {
        super.onResume()
        AppLifecycleTracker.isAppInForeground = true
        TaskMonitorService.cancelAllNotifications(this)
    }

    override fun onStop() {
        super.onStop()
        AppLifecycleTracker.isAppInForeground = false
        if (viewModel.isProcessing.value) {
            val prompt = viewModel.messages.value.lastOrNull { it.sender == "You" }?.content ?: "Running Task"
            val model = if (viewModel.mode.value == AssistantMode.CLAUDE_CODE) "Claude Code" else "${viewModel.assistantName.value} (${viewModel.selectedOllamaModel.value})"
            TaskMonitorService.startTask(this, prompt, model, viewModel.currentSessionId.value)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voiceManager.destroy()
    }
}
