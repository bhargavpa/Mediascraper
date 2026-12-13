package com.vaultindex.tv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vaultindex.tv.data.AppThemeMode
import com.vaultindex.tv.ui.MainMobileApp
import com.vaultindex.tv.ui.TvNavSection
import com.vaultindex.tv.ui.VaultViewModel
import com.vaultindex.tv.ui.theme.VaultTVTheme
import java.io.File

class MainActivity : ComponentActivity() {

  private val viewModel: VaultViewModel by viewModels()

  private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
    if (res.resultCode == Activity.RESULT_OK) {
      val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
      if (!spoken.isNullOrBlank()) {
        viewModel.updateQuery(spoken)
        viewModel.runSearch(spoken)
      }
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    setContent {
      val ui by viewModel.ui.collectAsStateWithLifecycle()
      val settings = ui.persisted.settings
      val isDark = when (settings.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
      }

      LaunchedEffect(isDark) {
        val barStyle = if (isDark) {
          SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
          SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
      }

      VaultTVTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.dynamicColor,
      ) {
        MainMobileApp(
          viewModel = viewModel,
          onVoiceSearch = { triggerVoiceSearch() },
          onShareM3u8File = { path -> sharePlaylistFile(path) },
          onExitApp = { finish() },
        )
      }
    }
  }

  private fun triggerVoiceSearch() {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak movie, video, or audio keywords")
    }
    runCatching { voiceLauncher.launch(intent) }
      .onFailure {
        viewModel.setSection(TvNavSection.SEARCH)
        Toast.makeText(this, "Voice search unavailable — use keyboard", Toast.LENGTH_SHORT).show()
      }
  }

  private fun sharePlaylistFile(path: String) {
    val file = File(path)
    if (!file.exists()) return
    Toast.makeText(this, "Exported ${file.name} (${file.length()} bytes)", Toast.LENGTH_LONG).show()
  }
}
