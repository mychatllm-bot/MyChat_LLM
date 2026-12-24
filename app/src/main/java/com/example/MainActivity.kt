package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.ui.ChatViewModel
import com.example.ui.KeyChatRoot

class MainActivity : ComponentActivity() {
  private lateinit var viewModel: ChatViewModel

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    enableEdgeToEdge()
    val app = application as KeyChatApp
    viewModel = ViewModelProvider(
      this,
      ChatViewModel.Factory(app.chatRepository, app.workspaceRepository)
    )[ChatViewModel::class.java]

    handleIncomingTextIntent(intent)

    setContent {
      KeyChatRoot(viewModel = viewModel)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (::viewModel.isInitialized) {
      handleIncomingTextIntent(intent)
    }
  }

  private fun handleIncomingTextIntent(intent: Intent?) {
    if (intent == null) return
    val text = when (intent.action) {
      Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
      Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
      else -> null
    }
    if (!text.isNullOrBlank()) {
      viewModel.receiveExternalText(text)
    }
  }
}
