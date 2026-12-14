package com.mounthua.ttsreader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PlumCrimson = Color(0xFFE04F73)
val PlumDeep = Color(0xFFB83358)
val AgedGold = Color(0xFFE3B86A)
val InkBlack = Color(0xFF100F14)
val InkSurface = Color(0xFF1A1822)
val InkSurfaceHigh = Color(0xFF252230)
val InkOutline = Color(0xFF3A3548)

val HanjiBg = Color(0xFFF7F2E9)
val HanjiSurface = Color(0xFFFFFDF8)
val HanjiSurfaceHigh = Color(0xFFEDE4D5)

private val DarkColors = darkColorScheme(
    primary = PlumCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A1A2B),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = AgedGold,
    onSecondary = Color(0xFF261A05),
    secondaryContainer = Color(0xFF3E2F14),
    onSecondaryContainer = Color(0xFFFDE3B1),
    background = InkBlack,
    onBackground = Color(0xFFF2EFF6),
    surface = InkSurface,
    onSurface = Color(0xFFF2EFF6),
    surfaceVariant = InkSurfaceHigh,
    onSurfaceVariant = Color(0xFFC0BACB),
    outline = InkOutline,
    error = Color(0xFFFF6B6B)
)

private val LightColors = lightColorScheme(
    primary = PlumDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCE5),
    onPrimaryContainer = Color(0xFF40081A),
    secondary = Color(0xFF8C6420),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5E3BE),
    onSecondaryContainer = Color(0xFF2C1D04),
    background = HanjiBg,
    onBackground = Color(0xFF1E1A18),
    surface = HanjiSurface,
    onSurface = Color(0xFF1E1A18),
    surfaceVariant = HanjiSurfaceHigh,
    onSurfaceVariant = Color(0xFF5A5149),
    outline = Color(0xFFD2C6B4),
    error = Color(0xFFC62828)
)

@Composable
fun MountHuaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
