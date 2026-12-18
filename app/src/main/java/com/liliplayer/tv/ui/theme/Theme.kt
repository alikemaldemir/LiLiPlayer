package com.liliplayer.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

object LiLiColors {
    val Background = Color(0xFF07090F)
    val Surface = Color(0xFF121725)
    val Turquoise = Color(0xFF22D3C5)
    val Purple = Color(0xFF8B5CF6)
    val Blue = Color(0xFF3B82F6)
    val Text = Color(0xFFF4F6FB)
    val Muted = Color(0xFFA3ACC2)
}

object LiLiDimens {
    /** TV ekranlarında taşmayı (overscan) önleyen güvenli boşluklar. */
    val SafeHorizontal = 48.dp
    val SafeVertical = 27.dp
    val RailCollapsed = 80.dp
    val RailExpanded = 232.dp
}

private val scheme = darkColorScheme(
    primary = LiLiColors.Turquoise,
    secondary = LiLiColors.Purple,
    tertiary = LiLiColors.Blue,
    background = LiLiColors.Background,
    surface = LiLiColors.Surface,
    onBackground = LiLiColors.Text,
    onSurface = LiLiColors.Text,
)

private val typography = Typography(
    displayMedium = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
)

@Composable
fun LiLiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography) {
        // Surface dışındaki yazılar varsayılan olarak siyah çizilir; açık renge sabitle.
        CompositionLocalProvider(LocalContentColor provides LiLiColors.Text, content = content)
    }
}
