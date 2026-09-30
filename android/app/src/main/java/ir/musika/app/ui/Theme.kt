package ir.musika.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ui/design_tokens.json — dark navy + teal identity of موزیکا.
val Background = Color(0xFF091221)
val SurfaceColor = Color(0xFF132235)
val SurfaceElevated = Color(0xFF1B2D43)
val Accent = Color(0xFF43E6C5)
val OnAccent = Color(0xFF062720)
val TextPrimary = Color(0xFFEDF4FA)
val TextSecondary = Color(0xFFA3B2C6)
val Border = Color(0xFF24374C)
val Warning = Color(0xFFF2C47B)
val Danger = Color(0xFFE57373)

val CardShape = RoundedCornerShape(20.dp)
val ButtonShape = RoundedCornerShape(16.dp)
val InputShape = RoundedCornerShape(16.dp)

fun persianNumber(value: Int): String {
    val digits = "۰۱۲۳۴۵۶۷۸۹"
    return buildString {
        for (c in value.toString()) append(if (c.isDigit()) digits[c - '0'] else c)
    }
}

fun persianPriceToman(): String = "۹۰٬۰۰۰ تومان"

@Composable
fun MusikaTheme(content: @Composable () -> Unit) {
    // The product identity is dark-first; light scheme is intentionally not derived.
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            background = Background,
            surface = SurfaceColor,
            surfaceVariant = SurfaceElevated,
            onBackground = TextPrimary,
            onSurface = TextPrimary,
            onSurfaceVariant = TextSecondary,
            outline = Border,
            error = Danger,
        ),
        typography = MaterialTheme.typography.copy(
            headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp),
            titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp),
            titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
            labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp),
        ),
        shapes = MaterialTheme.shapes.copy(
            small = RoundedCornerShape(8.dp),
            medium = CardShape,
            large = CardShape,
        ),
        content = content,
    )
}
