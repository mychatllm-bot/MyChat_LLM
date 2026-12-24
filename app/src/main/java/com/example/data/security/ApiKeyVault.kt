package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed (when available) AES-256-GCM API key vault using Android Keystore.
 * Encrypted blobs are stored in a dedicated SharedPreferences file excluded from
 * Android Auto Backup and device-to-device transfers.
 */
class ApiKeyVault(context: Context) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  @Volatile
  private var cachedSecretKey: SecretKey? = null
  private val keyLock = Any()

  private fun getSecretKeyOrNull(): SecretKey? {
    cachedSecretKey?.let { return it }
    return synchronized(keyLock) {
      cachedSecretKey?.let { return it }
      runCatching { getOrCreateKey() }
        .getOrNull()
        ?.also { cachedSecretKey = it }
    }
  }

  fun saveApiKey(providerId: String, apiKey: String) {
    val trimmed = apiKey.trim()
    if (trimmed.isEmpty()) {
      deleteApiKey(providerId)
      return
    }
    val key = getSecretKeyOrNull() ?: throw IllegalStateException("Device keystore is unavailable.")
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
    val combined = ByteArray(iv.size + ciphertext.size)
    System.arraycopy(iv, 0, combined, 0, iv.size)
    System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
    val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
    prefs.edit().putString(keyFor(providerId), encoded).apply()
  }

  fun getApiKey(providerId: String): String {
    val encoded = runCatching { prefs.getString(keyFor(providerId), null) }.getOrNull() ?: return ""
    val key = getSecretKeyOrNull() ?: return ""
    return runCatching {
      val combined = Base64.decode(encoded, Base64.NO_WRAP)
      if (combined.size <= GCM_IV_LENGTH) return ""
      val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
      val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
      cipher.init(Cipher.DECRYPT_MODE, key, spec)
      String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrDefault("")
  }

  fun hasApiKey(providerId: String): Boolean {
    return runCatching {
      prefs.contains(keyFor(providerId)) && getApiKey(providerId).isNotBlank()
    }.getOrDefault(false)
  }

  fun deleteApiKey(providerId: String) {
    runCatching { prefs.edit().remove(keyFor(providerId)).apply() }
  }

  fun maskedPreview(providerId: String): String {
    val key = getApiKey(providerId)
    if (key.isBlank()) return ""
    return when {
      key.length <= 8 -> "••••••••"
      else -> "${key.take(4)}••••${key.takeLast(4)}"
    }
  }

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
    if (existing != null) return existing.secretKey

    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    generator.init(spec)
    return generator.generateKey()
  }

  private fun keyFor(providerId: String): String = "k_$providerId"

  companion object {
    const val PREFS_NAME = "byok_vault"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "keychat_byok_master_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH_BITS = 128
  }
}
