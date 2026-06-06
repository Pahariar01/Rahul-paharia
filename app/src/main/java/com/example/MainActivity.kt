package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.CarromMusicManager
import com.example.ui.CarromGameScreen
import com.example.ui.CarromViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    
    // Automatically start ambient synthesizer music
    CarromMusicManager.startDefaultMusic(applicationContext)

    setContent {
      MyApplicationTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
        ) {
          val carromViewModel: CarromViewModel = viewModel()
          CarromGameScreen(viewModel = carromViewModel)
        }
      }
    }
  }

  override fun onPause() {
    super.onPause()
    // Suspend playback while minimized to respect systems
    CarromMusicManager.pauseAll()
  }

  override fun onDestroy() {
    super.onDestroy()
    CarromMusicManager.releaseAll()
  }
}
