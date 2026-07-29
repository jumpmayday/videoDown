package com.videoplay.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val LpBg = Color(0xFF0E1116)
val LpBgElevated = Color(0xFF151A22)
val LpSurface = Color(0xFF1A212B)
val LpSurface2 = Color(0xFF222B38)
val LpThumb = Color(0xFF374151)
val LpPrimary = Color(0xFF2DD4BF)
val LpOnPrimary = Color(0xFF042F2E)
val LpSuccess = Color(0xFF34D399)
val LpDanger = Color(0xFFF87171)
val LpText = Color(0xFFF3F4F6)
val LpText2 = Color(0xFF9CA3AF)
val LpText3 = Color(0xFF6B7280)

/** 本地库列表（首页/文件夹）参考 MX 风格浅色 */
val ListBg = Color(0xFFFFFFFF)
val ListText = Color(0xFF212121)
val ListTextSecondary = Color(0xFF757575)
val ListIcon = Color(0xFF616161)
val ListThumb = Color(0xFFE0E0E0)
val ListFab = Color(0xFF4CAF50)
val ListDivider = Color(0xFFF0F0F0)

private val DarkColors = darkColorScheme(
    primary = LpPrimary,
    onPrimary = LpOnPrimary,
    primaryContainer = Color(0xFF134E4A),
    onPrimaryContainer = LpPrimary,
    secondary = LpPrimary,
    onSecondary = LpOnPrimary,
    background = LpBg,
    onBackground = LpText,
    surface = LpSurface,
    onSurface = LpText,
    surfaceVariant = LpSurface2,
    onSurfaceVariant = LpText2,
    error = LpDanger,
    onError = Color.White,
    outline = Color(0x14FFFFFF)
)

@Composable
fun VideoPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
