package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.syncaudio.app.ui.SyncAudioApp
import com.syncaudio.app.ui.theme.SyncAudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0A0D12")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#11161F"))
        )
        setContent {
            SyncAudioTheme {
                SyncAudioApp()
            }
        }
    }
}
