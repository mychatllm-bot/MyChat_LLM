package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.ThemeMode

@Immutable
data class KeyChatExtendedColors(
  val sidebar: Color,
  val composer: Color,
  val userBubble: Color,
  val border: Color,
  val mutedInk: Color,
  val accentSoft: Color,
  val codeBg: Color,
  val codeHeader: Color,
  val codeText: Color,
  val inlineCodeBg: Color,
  val success: Color,
  val successSoft: Color,
  val errorSoft: Color,
  val isDark: Boolean
)

private val LightExtendedColors = KeyChatExtendedColors(
  sidebar = LightSidebar,
  composer = LightComposer,
  userBubble = LightUserBubble,
  border = LightBorder,
  mutedInk = LightMutedInk,
  accentSoft = LightAccentSoft,
  codeBg = LightCodeBg,
  codeHeader = LightCodeHeader,
  codeText = LightCodeText,
  inlineCodeBg = LightInlineCodeBg,
  success = LightSuccess,
  successSoft = LightSuccessSoft,
  errorSoft = LightErrorSoft,
  isDark = false
)

private val DarkExtendedColors = KeyChatExtendedColors(
  sidebar = DarkSidebar,
  composer = DarkComposer,
  userBubble = DarkUserBubble,
  border = DarkBorder,
  mutedInk = DarkMutedInk,
  accentSoft = DarkAccentSoft,
  codeBg = DarkCodeBg,
  codeHeader = DarkCodeHeader,
  codeText = DarkCodeText,
  inlineCodeBg = DarkInlineCodeBg,
  success = DarkSuccess,
  successSoft = DarkSuccessSoft,
  errorSoft = DarkErrorSoft,
  isDark = true
)

private val LightColorScheme = lightColorScheme(
  primary = LightAccent,
  onPrimary = Color.White,
  primaryContainer = LightAccentSoft,
  onPrimaryContainer = LightInk,
  secondary = LightMutedInk,
  onSecondary = Color.White,
  secondaryContainer = LightUserBubble,
  onSecondaryContainer = LightInk,
  background = LightBackground,
  onBackground = LightInk,
  surface = LightSurface,
  onSurface = LightInk,
  surfaceVariant = LightSidebar,
  onSurfaceVariant = LightMutedInk,
  outline = LightBorder,
  outlineVariant = LightBorder,
  error = LightError,
  onError = Color.White,
  errorContainer = LightErrorSoft,
  onErrorContainer = LightError
)

private val DarkColorScheme = darkColorScheme(
  primary = DarkAccent,
  onPrimary = Color(0xFF041C1E),
  primaryContainer = DarkAccentSoft,
  onPrimaryContainer = DarkInk,
  secondary = DarkMutedInk,
  onSecondary = DarkBackground,
  secondaryContainer = DarkUserBubble,
  onSecondaryContainer = DarkInk,
  background = DarkBackground,
  onBackground = DarkInk,
  surface = DarkSurface,
  onSurface = DarkInk,
  surfaceVariant = DarkSidebar,
  onSurfaceVariant = DarkMutedInk,
  outline = DarkBorder,
  outlineVariant = DarkBorder,
  error = DarkError,
  onError = Color(0xFF2B0E0B),
  errorContainer = DarkErrorSoft,
  onErrorContainer = DarkError
)

private val KeyChatShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp)
)

val LocalKeyChatColors = staticCompositionLocalOf { LightExtendedColors }

val MaterialTheme.keyChatColors: KeyChatExtendedColors
  @Composable
  @ReadOnlyComposable
  get() = LocalKeyChatColors.current

@Composable
fun KeyChatTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit
) {
  val darkTheme = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !darkTheme
      controller.isAppearanceLightNavigationBars = !darkTheme
    }
  }

  CompositionLocalProvider(LocalKeyChatColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = KeyChatTypography,
      shapes = KeyChatShapes,
      content = content
    )
  }
}
