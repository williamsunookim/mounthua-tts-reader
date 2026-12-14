package com.mounthua.ttsreader.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Apple iOS System Palette blended with Mount Hua Plum Blossom Crimson
val IosPinkCrimsonDark = Color(0xFFFF375F)
val IosPinkCrimsonLight = Color(0xFFD70040)
val IosBlueDark = Color(0xFF0A84FF)
val IosBlueLight = Color(0xFF007AFF)
val IosGreenDark = Color(0xFF30D158)
val IosGreenLight = Color(0xFF34C759)
val IosOrangeDark = Color(0xFFFF9F0A)

val IosBlack = Color(0xFF000000)
val IosDarkSurface = Color(0xFF1C1C1E)
val IosDarkSurfaceSecondary = Color(0xFF2C2C2E)
val IosDarkSeparator = Color(0xFF38383A)
val IosDarkLabelSecondary = Color(0xFF98989F)

val IosLightGroupedBg = Color(0xFFF2F2F7)
val IosLightSurface = Color(0xFFFFFFFF)
val IosLightSurfaceSecondary = Color(0xFFE5E5EA)
val IosLightSeparator = Color(0xFFC6C6C8)
val IosLightLabelSecondary = Color(0xFF6C6C70)

private val IosDarkColors = darkColorScheme(
    primary = IosPinkCrimsonDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A121D),
    onPrimaryContainer = Color(0xFFFFD9E1),
    secondary = IosBlueDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF122844),
    onSecondaryContainer = Color(0xFFD1E7FF),
    tertiary = IosGreenDark,
    background = IosBlack,
    onBackground = Color.White,
    surface = IosDarkSurface,
    onSurface = Color.White,
    surfaceVariant = IosDarkSurfaceSecondary,
    onSurfaceVariant = IosDarkLabelSecondary,
    outline = IosDarkSeparator,
    outlineVariant = IosDarkSeparator,
    error = Color(0xFFFF453A)
)

private val IosLightColors = lightColorScheme(
    primary = IosPinkCrimsonLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5EC),
    onPrimaryContainer = Color(0xFF470016),
    secondary = IosBlueLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1F0FF),
    onSecondaryContainer = Color(0xFF002B59),
    tertiary = IosGreenLight,
    background = IosLightGroupedBg,
    onBackground = Color(0xFF000000),
    surface = IosLightSurface,
    onSurface = Color(0xFF000000),
    surfaceVariant = IosLightSurfaceSecondary,
    onSurfaceVariant = IosLightLabelSecondary,
    outline = IosLightSeparator,
    outlineVariant = IosLightSeparator,
    error = Color(0xFFFF3B30)
)

@Composable
fun MountHuaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) IosDarkColors else IosLightColors,
        content = content
    )
}

/**
 * iOS-style Large Navigation Title header (Apple Books / Apple Settings aesthetic).
 */
@Composable
fun IosLargeTitleHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.6).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * iOS Inset Grouped Section container with clean rounded corners and optional header/footer.
 */
@Composable
fun IosInsetSection(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 7.dp, end = 16.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 7.dp, end = 16.dp)
            )
        }
    }
}

@Composable
fun IosHairlineDivider(insetStart: Boolean = true) {
    HorizontalDivider(
        modifier = Modifier.padding(start = if (insetStart) 16.dp else 0.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    )
}

/**
 * iOS Segmented Control (UISegmentedControl style).
 */
@Composable
fun <T> IosSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent
                    )
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
