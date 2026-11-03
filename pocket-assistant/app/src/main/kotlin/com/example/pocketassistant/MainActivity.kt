package com.example.pocketassistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.pocketassistant.ui.AssistantScreen
import com.example.pocketassistant.ui.AssistantViewModel
import com.example.pocketassistant.ui.AvatarScreen
import com.example.pocketassistant.ui.theme.PocketAssistantTheme
import com.example.pocketassistant.voice.VoiceManager

class MainActivity : ComponentActivity() {

    private lateinit var voiceManager: VoiceManager
    private val viewModel: AssistantViewModel by viewModels()

    private val requestAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voiceManager = VoiceManager(this)
        checkAndRequestAudioPermission()

        // Match system bar colors to dark cosmic theme
        window.statusBarColor = android.graphics.Color.parseColor("#0F0C20")
        window.navigationBarColor = android.graphics.Color.parseColor("#090714")

        setContent {
            PocketAssistantTheme {
                var selectedTab by remember { mutableStateOf(0) }

                Scaffold(
                    bottomBar = {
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
                                    onClick = { selectedTab = 0 },
                                    icon = {
                                        Icon(
                                            Icons.Default.ChatBubble,
                                            contentDescription = "Studio Feed",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            "Studio Feed",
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
                                    onClick = { selectedTab = 1 },
                                    icon = {
                                        Icon(
                                            Icons.Default.AutoAwesome,
                                            contentDescription = "AI Avatar",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            "AI Avatar",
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
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (selectedTab == 0) {
                            AssistantScreen(
                                viewModel = viewModel,
                                voiceManager = voiceManager
                            )
                        } else {
                            AvatarScreen(
                                viewModel = viewModel,
                                voiceManager = voiceManager
                            )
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

    override fun onDestroy() {
        super.onDestroy()
        voiceManager.destroy()
    }
}
