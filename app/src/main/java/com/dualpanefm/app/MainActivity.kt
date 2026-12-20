package com.dualpanefm.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dualpanefm.app.ui.DualPaneScreen
import com.dualpanefm.app.ui.MainViewModel
import com.dualpanefm.app.ui.theme.DualPaneFMTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            DualPaneFMTheme(themeMode = uiState.themeMode) {
                DualPaneScreen(viewModel = viewModel)
            }
        }
    }
}
