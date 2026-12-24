package com.adrian.assistant.ui

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.adrian.assistant.R

data class ThemePalette(
    val id: String,
    val name: String,
    val subtitle: String,
    val isLight: Boolean,
    val bg: Color,
    val bgTop: Color,
    val panel: Color,
    val panelElevated: Color,
    val panelHigh: Color,
    val hairline: Color,
    val textPrimary: Color,
    val muted: Color,
    val subtle: Color,
    val accent: Color,
    val accentDeep: Color,
    val secondary: Color,
    val secondaryLight: Color,
    val glowSecondary: Color,
    val onAccent: Color
)

val AdrianPalettes = listOf(
    ThemePalette(
        id = "obsidian",
        name = "Obsidian Teal",
        subtitle = "Dark carbon & glacier teal",
        isLight = false,
        bg = Color(0xFF090B0E),
        bgTop = Color(0xFF10161E),
        panel = Color(0xFF131820),
        panelElevated = Color(0xFF1A212C),
        panelHigh = Color(0xFF212936),
        hairline = Color(0xFF283240),
        textPrimary = Color(0xFFF3F6FA),
        muted = Color(0xFF8E9BAE),
        subtle = Color(0xFF5D687A),
        accent = Color(0xFF2DD4BF),
        accentDeep = Color(0xFF0F766E),
        secondary = Color(0xFF60A5FA),
        secondaryLight = Color(0xFF7DD3FC),
        glowSecondary = Color(0xFF1E3A5F),
        onAccent = Color(0xFF042F2E)
    ),
    ThemePalette(
        id = "sapphire",
        name = "Midnight Sapphire",
        subtitle = "Deep navy & electric blue",
        isLight = false,
        bg = Color(0xFF060A13),
        bgTop = Color(0xFF0D1528),
        panel = Color(0xFF10192D),
        panelElevated = Color(0xFF17223B),
        panelHigh = Color(0xFF1E2D4C),
        hairline = Color(0xFF293B61),
        textPrimary = Color(0xFFF1F5FF),
        muted = Color(0xFF8DA2C5),
        subtle = Color(0xFF5C7094),
        accent = Color(0xFF60A5FA),
        accentDeep = Color(0xFF1D4ED8),
        secondary = Color(0xFFA78BFA),
        secondaryLight = Color(0xFFC4B5FD),
        glowSecondary = Color(0xFF2E1A5F),
        onAccent = Color(0xFF071A38)
    ),
    ThemePalette(
        id = "emerald",
        name = "Emerald Luxe",
        subtitle = "Forest slate & vivid jade",
        isLight = false,
        bg = Color(0xFF070F0C),
        bgTop = Color(0xFF0D1D17),
        panel = Color(0xFF101F19),
        panelElevated = Color(0xFF172B23),
        panelHigh = Color(0xFF20382E),
        hairline = Color(0xFF2B4A3D),
        textPrimary = Color(0xFFF1FAF6),
        muted = Color(0xFF8AB0A0),
        subtle = Color(0xFF5B7D6F),
        accent = Color(0xFF34D399),
        accentDeep = Color(0xFF047857),
        secondary = Color(0xFFFBBF24),
        secondaryLight = Color(0xFFFDE68A),
        glowSecondary = Color(0xFF114B36),
        onAccent = Color(0xFF042F1F)
    ),
    ThemePalette(
        id = "crimson",
        name = "Crimson Noir",
        subtitle = "Charcoal & ruby coral",
        isLight = false,
        bg = Color(0xFF0C080B),
        bgTop = Color(0xFF1A1016),
        panel = Color(0xFF181116),
        panelElevated = Color(0xFF231820),
        panelHigh = Color(0xFF2E202A),
        hairline = Color(0xFF422C3B),
        textPrimary = Color(0xFFFBF3F6),
        muted = Color(0xFFB394A2),
        subtle = Color(0xFF7C626F),
        accent = Color(0xFFFB7185),
        accentDeep = Color(0xFFBE123C),
        secondary = Color(0xFFF5B971),
        secondaryLight = Color(0xFFFED7AA),
        glowSecondary = Color(0xFF4A1931),
        onAccent = Color(0xFF3B0814)
    ),
    ThemePalette(
        id = "daylight",
        name = "Soft Daylight",
        subtitle = "Crisp light alabaster & teal",
        isLight = true,
        bg = Color(0xFFF3F6FA),
        bgTop = Color(0xFFE7EEF6),
        panel = Color(0xFFFFFFFF),
        panelElevated = Color(0xFFF1F5F9),
        panelHigh = Color(0xFFE2E8F0),
        hairline = Color(0xFFCBD5E1),
        textPrimary = Color(0xFF0F172A),
        muted = Color(0xFF475569),
        subtle = Color(0xFF64748B),
        accent = Color(0xFF0D9488),
        accentDeep = Color(0xFF115E59),
        secondary = Color(0xFF2563EB),
        secondaryLight = Color(0xFF3B82F6),
        glowSecondary = Color(0xFFBAE6FD),
        onAccent = Color(0xFFFFFFFF)
    )
)

/** Quick accent swatch options layered on top of any theme palette. */
val AccentSwatches = listOf(
    "default" to Color.Unspecified,
    "teal" to Color(0xFF2DD4BF),
    "blue" to Color(0xFF60A5FA),
    "emerald" to Color(0xFF34D399),
    "amber" to Color(0xFFF5B971),
    "rose" to Color(0xFFFB7185),
    "violet" to Color(0xFFA78BFA)
)

/** Reactive appearance controller persisted in SharedPreferences. */
object AdrianAppearance {
    private const val PREFS = "adrian_appearance"
    var themeId by mutableStateOf("obsidian")
    var accentId by mutableStateOf("default")
    var cornerStyle by mutableStateOf("balanced") // sharp, balanced, soft
    var density by mutableStateOf("standard")     // compact, standard, spacious

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        themeId = p.getString("theme_id", "obsidian") ?: "obsidian"
        accentId = p.getString("accent_id", "default") ?: "default"
        cornerStyle = p.getString("corner_style", "balanced") ?: "balanced"
        density = p.getString("density", "standard") ?: "standard"
    }

    fun setTheme(context: Context, id: String) {
        themeId = id
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("theme_id", id).apply()
    }

    fun setAccent(context: Context, id: String) {
        accentId = id
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("accent_id", id).apply()
    }

    fun setCorners(context: Context, style: String) {
        cornerStyle = style
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("corner_style", style).apply()
    }

    fun setDensityMode(context: Context, mode: String) {
        density = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("density", mode).apply()
    }

    val palette: ThemePalette
        get() = AdrianPalettes.firstOrNull { it.id == themeId } ?: AdrianPalettes.first()

    val effectiveAccent: Color
        get() {
            val base = palette.accent
            if (accentId == "default") return base
            val swatch = AccentSwatches.firstOrNull { it.first == accentId }?.second ?: return base
            return if (swatch == Color.Unspecified) base else swatch
        }

    val radiusScale: Float
        get() = when (cornerStyle) {
            "sharp" -> 0.6f
            "soft" -> 1.25f
            else -> 1f
        }

    val paddingBonus: Dp
        get() = when (density) {
            "compact" -> (-2).dp
            "spacious" -> 4.dp
            else -> 0.dp
        }
}

/**
 * Dynamic design tokens backed by [AdrianAppearance] so switching theme, accent,
 * or light/dark mode re-colors the entire app immediately.
 */
object AdColors {
    val Bg: Color get() = AdrianAppearance.palette.bg
    val BgTop: Color get() = AdrianAppearance.palette.bgTop
    val Panel: Color get() = AdrianAppearance.palette.panel
    val PanelElevated: Color get() = AdrianAppearance.palette.panelElevated
    val PanelHigh: Color get() = AdrianAppearance.palette.panelHigh
    val Hairline: Color get() = AdrianAppearance.palette.hairline
    val TextPrimary: Color get() = AdrianAppearance.palette.textPrimary

    val Teal: Color get() = AdrianAppearance.effectiveAccent
    val TealDeep: Color get() = AdrianAppearance.palette.accentDeep
    val Cyan: Color get() = AdrianAppearance.effectiveAccent
    val Violet: Color get() = AdrianAppearance.palette.secondary
    val VioletDeep: Color get() = AdrianAppearance.palette.accentDeep
    val VioletLight: Color get() = AdrianAppearance.palette.secondaryLight
    val Blue: Color get() = AdrianAppearance.palette.secondary
    val Muted: Color get() = AdrianAppearance.palette.muted
    val Subtle: Color get() = AdrianAppearance.palette.subtle
    val Mint: Color get() = Color(0xFF34D399)
    val Amber: Color get() = Color(0xFFF5B971)
    val Danger: Color get() = Color(0xFFFB7185)
    val OnAccent: Color get() = AdrianAppearance.palette.onAccent
    val IsLight: Boolean get() = AdrianAppearance.palette.isLight
}

val DisplayFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val BodyFont = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val MonoFont = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val AdrianTypography = Typography(
    displayLarge = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.8).sp),
    displayMedium = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = MonoFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = MonoFont, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.5.sp)
)

@Composable
fun AdrianTheme(content: @Composable () -> Unit) {
    val pal = AdrianAppearance.palette
    val accent = AdrianAppearance.effectiveAccent
    val scheme = if (pal.isLight) {
        lightColorScheme(
            primary = accent,
            onPrimary = pal.onAccent,
            secondary = pal.secondary,
            onSecondary = Color.White,
            background = pal.bg,
            onBackground = pal.textPrimary,
            surface = pal.panel,
            onSurface = pal.textPrimary,
            surfaceVariant = pal.panelElevated,
            onSurfaceVariant = pal.muted,
            outline = pal.hairline,
            error = AdColors.Danger
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = pal.onAccent,
            secondary = pal.secondary,
            onSecondary = pal.bg,
            background = pal.bg,
            onBackground = pal.textPrimary,
            surface = pal.panel,
            onSurface = pal.textPrimary,
            surfaceVariant = pal.panelElevated,
            onSurfaceVariant = pal.muted,
            outline = pal.hairline,
            error = AdColors.Danger
        )
    }
    val rs = AdrianAppearance.radiusScale
    val shapes = Shapes(
        small = RoundedCornerShape((10 * rs).dp),
        medium = RoundedCornerShape((16 * rs).dp),
        large = RoundedCornerShape((22 * rs).dp),
        extraLarge = RoundedCornerShape((28 * rs).dp)
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = AdrianTypography,
        shapes = shapes,
        content = content
    )
}

/** Adaptive glass/card surface with dynamic theme colors and corner radius. */
fun Modifier.neon(radius: Dp = 20.dp, alpha: Float = 0.5f): Modifier {
    val scaled = radius * AdrianAppearance.radiusScale
    val shape = RoundedCornerShape(scaled)
    val pal = AdrianAppearance.palette
    val borderColor = if (alpha >= 0.78f) {
        Brush.linearGradient(listOf(AdColors.Teal.copy(alpha = 0.55f), pal.hairline))
    } else {
        Brush.linearGradient(listOf(pal.hairline.copy(alpha = if (pal.isLight) 0.9f else 0.75f), pal.hairline.copy(alpha = 0.35f)))
    }
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(pal.panelElevated.copy(alpha = if (pal.isLight) 1f else 0.85f), pal.panel)))
        .border(0.9.dp, borderColor, shape)
}

/** Subtle highlighted surface for active/featured elements. */
fun Modifier.obsidianSurface(radius: Dp = 20.dp, highlighted: Boolean = false): Modifier {
    val scaled = radius * AdrianAppearance.radiusScale
    val shape = RoundedCornerShape(scaled)
    val pal = AdrianAppearance.palette
    val bgBrush = if (highlighted) {
        Brush.linearGradient(listOf(AdColors.Teal.copy(alpha = if (pal.isLight) 0.12f else 0.16f), pal.panel))
    } else {
        Brush.verticalGradient(listOf(pal.panelElevated.copy(alpha = if (pal.isLight) 1f else 0.65f), pal.panel))
    }
    return this
        .clip(shape)
        .background(bgBrush)
        .border(
            1.dp,
            if (highlighted) AdColors.Teal.copy(alpha = 0.52f) else pal.hairline.copy(alpha = if (pal.isLight) 0.9f else 0.55f),
            shape
        )
}

@Composable
fun AdrianBackground(content: @Composable BoxScope.() -> Unit) {
    val pal = AdrianAppearance.palette
    val accent = AdColors.Teal
    Box(Modifier.fillMaxSize().background(pal.bg)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (pal.isLight) 0.08f else 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.06f),
                    radius = size.width * 0.92f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.06f),
                radius = size.width * 0.92f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(pal.glowSecondary.copy(alpha = if (pal.isLight) 0.25f else 0.15f), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.28f),
                    radius = size.width * 0.72f
                ),
                center = Offset(size.width * 0.92f, size.height * 0.28f),
                radius = size.width * 0.72f
            )
        }
        content()
    }
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = AdColors.TextPrimary
                    )
                }
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = AdColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center
        )
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { trailing() }
    }
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val accent = AdColors.Teal
    val shape = RoundedCornerShape(16.dp * AdrianAppearance.radiusScale)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(accent, AdColors.TealDeep.copy(alpha = 0.85f).let { if (AdColors.IsLight) accent else it })))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = (12.dp + AdrianAppearance.paddingBonus).coerceAtLeast(10.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = AdColors.OnAccent, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            fontFamily = BodyFont,
            color = AdColors.OnAccent,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(16.dp * AdrianAppearance.radiusScale)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(AdColors.PanelElevated)
            .border(1.dp, AdColors.Hairline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = (12.dp + AdrianAppearance.paddingBonus).coerceAtLeast(10.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = AdColors.Teal, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            fontFamily = BodyFont,
            color = AdColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = AdColors.Subtle,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    tint: Color = AdColors.Teal,
    onClick: (() -> Unit)? = null
) {
    val padV = (12.dp + AdrianAppearance.paddingBonus).coerceAtLeast(8.dp)
    val base = Modifier
        .fillMaxWidth()
        .heightIn(min = 58.dp)
        .obsidianSurface(18.dp)
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(horizontal = 14.dp, vertical = padV),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp * AdrianAppearance.radiusScale))
                .background(tint.copy(alpha = 0.14f))
                .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(12.dp * AdrianAppearance.radiusScale)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, null, tint = AdColors.Subtle, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChecked: (Boolean) -> Unit) {
    val padV = (10.dp + AdrianAppearance.paddingBonus).coerceAtLeast(7.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .obsidianSurface(18.dp, highlighted = checked)
            .clickable { onChecked(!checked) }
            .padding(horizontal = 14.dp, vertical = padV),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AdColors.OnAccent,
                checkedTrackColor = AdColors.Teal,
                uncheckedThumbColor = AdColors.Muted,
                uncheckedTrackColor = AdColors.PanelHigh,
                uncheckedBorderColor = AdColors.Hairline
            )
        )
    }
}

@Composable
fun LogoMark(mark: Dp) {
    val accent = AdColors.Teal
    val sec = AdColors.VioletLight
    Canvas(Modifier.size(mark)) {
        val w = this.size.width
        val h = this.size.height
        val brush = Brush.linearGradient(listOf(accent, sec), Offset(0f, 0f), Offset(w, h))
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.90f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.88f, h * 0.90f)
        }
        drawPath(path, brush, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(
            brush = Brush.horizontalGradient(listOf(AdColors.Amber, accent)),
            start = Offset(w * 0.30f, h * 0.65f),
            end = Offset(w * 0.70f, h * 0.65f),
            strokeWidth = w * 0.10f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun AdrianCoreOrb(
    size: Dp,
    active: Boolean,
    listening: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "adrian_core")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (listening) 5000 else 14000, easing = LinearEasing)),
        label = "spin"
    )
    val pulse by transition.animateFloat(
        initialValue = if (listening) 0.94f else 0.97f,
        targetValue = if (listening) 1.07f else 1.03f,
        animationSpec = infiniteRepeatable(tween(if (listening) 750 else 2600), RepeatMode.Reverse),
        label = "pulse"
    )
    val ringColor = when {
        listening -> AdColors.Teal
        active -> AdColors.Mint
        else -> AdColors.Subtle
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(ringColor.copy(alpha = if (listening) 0.36f else 0.18f), Color.Transparent)
                ),
                radius = r * pulse
            )
            rotate(spin) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(ringColor.copy(alpha = 0.75f), Color.Transparent, Color.White.copy(alpha = 0.16f), ringColor.copy(alpha = 0.75f))
                    ),
                    radius = r * 0.88f,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            rotate(-spin * 0.65f) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(AdColors.Amber.copy(alpha = if (active || listening) 0.42f else 0.12f), Color.Transparent, Color.Transparent)
                    ),
                    radius = r * 0.76f,
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        Image(
            painter = painterResource(id = R.drawable.img_hero_orb),
            contentDescription = "Assistant core orb",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size * 0.68f)
                .scale(pulse)
                .clip(CircleShape)
                .border(1.dp, ringColor.copy(alpha = 0.55f), CircleShape)
                .alpha(if (active || listening) 1f else 0.86f)
        )
    }
}

@Composable
fun AppIcon(pkg: String, size: Dp = 44.dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) {
        runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    val shape = RoundedCornerShape(12.dp * AdrianAppearance.radiusScale)
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(AdColors.PanelElevated)
                .border(1.dp, AdColors.Hairline, shape)
        )
    }
}

@Composable
fun StatusDot(color: Color, size: Dp = 9.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}
