package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

/**
 * Reliable Android system clipboard helpers that work consistently across
 * phones, emulators, and modal bottom sheets.
 */
object ClipboardHelper {
  fun copyText(context: Context, label: String, text: String, showToast: Boolean = true): Boolean {
    if (text.isEmpty()) return false
    return runCatching {
      val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return false
      manager.setPrimaryClip(ClipData.newPlainText(label, text))
      if (showToast) {
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
      }
      true
    }.getOrDefault(false)
  }

  fun readText(context: Context): String? {
    return runCatching {
      val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
      val clip = manager.primaryClip ?: return null
      if (clip.itemCount == 0) return null
      clip.getItemAt(0).coerceToText(context)?.toString()
    }.getOrNull()
  }
}
