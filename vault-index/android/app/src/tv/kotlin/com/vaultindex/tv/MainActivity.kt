package com.vaultindex.tv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vaultindex.tv.ui.MainTvApp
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
    super.onCreate(savedInstanceState)
    setContent {
      val ui by viewModel.ui.collectAsStateWithLifecycle()
      VaultTVTheme(themeMode = ui.persisted.settings.themeMode) {
        MainTvApp(
          viewModel = viewModel,
          onVoiceSearch = { triggerVoiceSearch() },
          onShareM3u8File = { path -> sharePlaylistFile(path) },
          onExitApp = { finish() },
        )
      }
    }
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (keyCode == KeyEvent.KEYCODE_SEARCH || keyCode == KeyEvent.KEYCODE_VOICE_ASSIST) {
      triggerVoiceSearch()
      return true
    }
    return super.onKeyDown(keyCode, event)
  }

  private fun triggerVoiceSearch() {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak movie, video, or audio keywords")
    }
    runCatching { voiceLauncher.launch(intent) }
      .onFailure {
        viewModel.setSection(TvNavSection.SEARCH)
        Toast.makeText(this, "Voice mic service unavailable — use remote keyboard", Toast.LENGTH_SHORT).show()
      }
  }

  private fun sharePlaylistFile(path: String) {
    val file = File(path)
    if (!file.exists()) return
    // Export is already saved internally; open/send if a FileProvider or viewer is present
    Toast.makeText(this, "Exported ${file.name} (${file.length()} bytes)", Toast.LENGTH_LONG).show()
  }
}
