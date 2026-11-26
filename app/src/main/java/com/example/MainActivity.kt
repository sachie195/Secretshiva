package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.game.viewmodel.GameViewModel
import com.example.ui.screens.DojoGameScreen
import com.example.ui.theme.DojoSliceTheme

class MainActivity : ComponentActivity() {

    private val gameViewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            DojoSliceTheme {
                DojoGameScreen(viewModel = gameViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        gameViewModel.onHostResume()
    }

    override fun onPause() {
        super.onPause()
        gameViewModel.onHostPause()
    }
}
