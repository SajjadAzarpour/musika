package ir.musika.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ui/design_tokens.json — charcoal + green music-first identity of موزیکا.
val Background = Color(0xFF101310)
val SurfaceColor = Color(0xFF191D19)
val SurfaceElevated = Color(0xFF222822)
val SurfaceHighlight = Color(0xFF2C332E)
val Accent = Color(0xFF1ED760)
val AccentDeep = Color(0xFF173B2A)
val OnAccent = Color(0xFF081A0E)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFB3B3B3)
val TextMuted = Color(0xFF8C8C8C)
val Border = Color(0xFF343C36)
val Warning = Color(0xFFF2C47B)
val Danger = Color(0xFFFF808C)

val CardShape = RoundedCornerShape(16.dp)
val ButtonShape = RoundedCornerShape(50)
val InputShape = RoundedCornerShape(14.dp)
val ArtworkShape = RoundedCornerShape(10.dp)

fun persianNumber(value: Int): String {
    val digits = "۰۱۲۳۴۵۶۷۸۹"
    return buildString {
        for (c in value.toString()) append(if (c.isDigit()) digits[c - '0'] else c)
    }
}

@Composable
fun MusikaTheme(content: @Composable () -> Unit) {
    // The product identity is dark-first; light scheme is intentionally not derived.
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            secondary = Accent,
            onSecondary = OnAccent,
            secondaryContainer = AccentDeep,
            onSecondaryContainer = Accent,
            tertiary = Warning,
            onTertiary = Background,
            background = Background,
            surface = SurfaceColor,
            surfaceVariant = SurfaceElevated,
            surfaceTint = Accent,
            onBackground = TextPrimary,
            onSurface = TextPrimary,
            onSurfaceVariant = TextSecondary,
            outline = Border,
            outlineVariant = Border.copy(alpha = 0.72f),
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
