package com.expfal.yunayu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Yunayu 品牌形状：大圆角主卡（20dp）、轻圆角小控件（12dp）。 */
internal val YUNAYU_SHAPES: Shapes = Shapes(
    large = RoundedCornerShape(24.dp),
    medium = RoundedCornerShape(18.dp),
    small = RoundedCornerShape(12.dp),
)

/** Yunayu 品牌排版：金额专用 style 启用粗体与等宽数字 `tnum`。 */
internal val YUNAYU_TYPOGRAPHY: Typography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        ),
        displayLarge = base.displayLarge.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        ),
        headlineMedium = base.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        ),
        titleLarge = base.titleLarge.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        ),
    )
}

/**
 * Yunayu Material3 主题：奶油画布 + 纯白主卡 + 克制樱粉点缀；深色自动反转为暖炭底 + 提亮樱粉。
 */
@Composable
fun YunayuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            background = DARK_BACKGROUND,
            surface = DARK_SURFACE,
            surfaceContainer = DARK_SURFACE_CONTAINER,
            surfaceContainerLow = DARK_SURFACE_CONTAINER_LOW,
            surfaceContainerHigh = DARK_SURFACE_CONTAINER_HIGH,
            surfaceVariant = DARK_SURFACE_VARIANT,
            primary = DARK_PRIMARY,
            onPrimary = DARK_ON_PRIMARY,
            primaryContainer = DARK_PRIMARY_CONTAINER,
            onPrimaryContainer = DARK_ON_PRIMARY_CONTAINER,
            secondary = DARK_SECONDARY,
            onSecondary = DARK_ON_SECONDARY,
            secondaryContainer = DARK_SECONDARY_CONTAINER,
            onSecondaryContainer = DARK_ON_SECONDARY_CONTAINER,
            tertiary = DARK_TERTIARY,
            tertiaryContainer = DARK_TERTIARY_CONTAINER,
            onSurface = DARK_ON_SURFACE,
            onSurfaceVariant = DARK_ON_SURFACE_VARIANT,
            outline = DARK_OUTLINE,
            outlineVariant = DARK_OUTLINE_VARIANT,
        )
    } else {
        lightColorScheme(
            background = LIGHT_BACKGROUND,
            surface = LIGHT_SURFACE,
            surfaceContainer = LIGHT_SURFACE_CONTAINER,
            surfaceContainerLow = LIGHT_SURFACE_CONTAINER_LOW,
            surfaceContainerHigh = LIGHT_SURFACE_CONTAINER_HIGH,
            surfaceVariant = LIGHT_SURFACE_VARIANT,
            primary = LIGHT_PRIMARY,
            onPrimary = LIGHT_ON_PRIMARY,
            primaryContainer = LIGHT_PRIMARY_CONTAINER,
            onPrimaryContainer = LIGHT_ON_PRIMARY_CONTAINER,
            secondary = LIGHT_SECONDARY,
            onSecondary = LIGHT_ON_SECONDARY,
            secondaryContainer = LIGHT_SECONDARY_CONTAINER,
            onSecondaryContainer = LIGHT_ON_SECONDARY_CONTAINER,
            tertiary = LIGHT_TERTIARY,
            tertiaryContainer = LIGHT_TERTIARY_CONTAINER,
            onSurface = LIGHT_ON_SURFACE,
            onSurfaceVariant = LIGHT_ON_SURFACE_VARIANT,
            outline = LIGHT_OUTLINE,
            outlineVariant = LIGHT_OUTLINE_VARIANT,
        )
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = YUNAYU_SHAPES,
        typography = YUNAYU_TYPOGRAPHY,
        content = content,
    )
}
