package com.vittix.drishtivnc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vittix.drishtivnc.data.SettingsStore
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.AboutScreen
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.TestScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = SettingsStore(applicationContext)
        setContent {
            DrishtiTheme {
                val viewModel: SessionViewModel = viewModel(
                    factory = SessionViewModel.Factory(settings),
                )
                var showAbout by rememberSaveable { mutableStateOf(false) }
                if (showAbout) {
                    AboutScreen(onBack = { showAbout = false })
                } else {
                    TestScreen(viewModel = viewModel, onAbout = { showAbout = true })
                }
            }
        }
    }
}
