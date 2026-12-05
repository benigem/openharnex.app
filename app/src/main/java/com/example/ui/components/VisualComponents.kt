package com.example.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AccentMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated Plasma Shader backdrop matching OpenHarnex's Lobby WebGL PlasmaShaderBackground.
 */
@Composable
fun PlasmaShaderBackground(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    if (!enabled) {
        Box(modifier = modifier.fillMaxSize().background(colors.background))
        return
    }

    val transition = rememberInfiniteTransition(label = "plasma")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "plasmaPhase"
    )

    val primaryGlow = if (colors.accent == AccentMode.VIOLET) {
        if (colors.isDark) Color(0x457C4DFF) else Color(0x285A45F2)
    } else {
        if (colors.isDark) Color(0x40E0531A) else Color(0x24C94E17)
    }
    val secondaryGlow = if (colors.isDark) Color(0x302DD4E8) else Color(0x220E9BAB)
    val deepTint = if (colors.isDark) Color(0xFF12102A) else Color(0xFFE7ECFB)

    Canvas(modifier = modifier.fillMaxSize().background(colors.background)) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.background, deepTint, colors.background)
            )
        )

        val cx1 = w * (0.35f + 0.18f * cos(phase))
        val cy1 = h * (0.28f + 0.14f * sin(phase * 0.8f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryGlow, Color.Transparent),
                center = Offset(cx1, cy1),
                radius = w.coerceAtLeast(h) * 0.65f
            ),
            radius = w.coerceAtLeast(h) * 0.65f,
            center = Offset(cx1, cy1)
        )

        val cx2 = w * (0.68f + 0.16f * sin(phase * 1.1f))
        val cy2 = h * (0.58f + 0.15f * cos(phase * 0.9f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryGlow, Color.Transparent),
                center = Offset(cx2, cy2),
                radius = w.coerceAtLeast(h) * 0.58f
            ),
            radius = w.coerceAtLeast(h) * 0.58f,
            center = Offset(cx2, cy2)
        )
    }
}

/**
 * Exact 12x8 PixelMascot from OpenHarnex's PixelMascot.tsx sitting on the composer rim.
 */
@Composable
fun PixelMascot(
    modifier: Modifier = Modifier,
    width: Dp = 44.dp
) {
    val colors = LocalOpenHarnexColors.current
    var blink by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }

    val sparkTransition = rememberInfiniteTransition(label = "mascotSpark")
    val sparkFloat by sparkTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spark"
    )

    LaunchedEffect(Unit) {
        while (true) {
            delay(350)
            step = step xor 1
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(1800L, 4200L))
            blink = true
            delay(140)
            blink = false
        }
    }

    val rows = remember {
        listOf(
            "..LLLLLLLL..",
            ".PPPPPPPPPP.",
            "PPPEPPPPEPPP",
            "PPPEPPPPEPPP",
            "PPPPPPPPPPPP",
            ".DDDDDDDDDD.",
            "..FF....FF..",
            "..FF....FF.."
        )
    }
    val steppedFeet = ".FF......FF."

    val lightShade = if (colors.accent == AccentMode.VIOLET) Color(0xFFC4B5FD) else Color(0xFFFDBA74)
    val mainShade = colors.primary
    val darkShade = if (colors.accent == AccentMode.VIOLET) Color(0xFF4C1D95) else Color(0xFF9A3412)
    val eyeShade = Color(0xFF0A0C12)
    val footShade = darkShade

    val height = width * (8f / 12f)
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val cellW = size.width / 12f
        val cellH = size.height / 8f
        val bobY = if (step == 1) -cellH * 0.25f else 0f

        rows.forEachIndexed { y, row ->
            var line = row
            if (blink && y == 2) line = row.replace('E', 'P')
            if (y >= 6 && step == 1) line = steppedFeet
            line.forEachIndexed { x, ch ->
                val fill = when (ch) {
                    'L' -> lightShade
                    'P' -> mainShade
                    'D' -> darkShade
                    'E' -> eyeShade
                    'F' -> footShade
                    else -> null
                }
                if (fill != null) {
                    drawRect(
                        color = fill,
                        topLeft = Offset(x * cellW, y * cellH + bobY),
                        size = Size(cellW + 0.6f, cellH + 0.6f)
                    )
                }
            }
        }

        // Tiny sparks
        val sparkAlpha = (1f - sparkFloat).coerceIn(0f, 1f)
        drawCircle(
            color = colors.accentCyan.copy(alpha = sparkAlpha * 0.85f),
            radius = cellW * 0.35f,
            center = Offset(size.width * 0.88f, -cellH * (0.4f + sparkFloat * 1.4f))
        )
        drawCircle(
            color = lightShade.copy(alpha = sparkAlpha * 0.7f),
            radius = cellW * 0.26f,
            center = Offset(size.width * 0.14f, -cellH * (0.2f + sparkFloat * 1.1f))
        )
    }
}

@Composable
fun OpenHarnexBrandMark(
    size: Dp = 30.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.ic_openharnex_mark),
        contentDescription = "OpenHarnex Logo",
        modifier = modifier.size(size)
    )
}

@Composable
fun ProviderBrandTile(
    name: String,
    iconKey: String?,
    colorHex: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val parsedColor = remember(colorHex) {
        runCatching {
            val clean = colorHex.trim().removePrefix("#")
            Color(("FF$clean").toLong(16))
        }.getOrElse { Color(0xFF8B7BFF) }
    }
    val monogram = remember(iconKey, name) {
        when (iconKey?.lowercase()) {
            "openai" -> "OA"
            "anthropic" -> "A\\"
            "google", "gemini" -> "G"
            "openrouter" -> "OR"
            "deepseek" -> "DS"
            "groq" -> "GQ"
            "mistral" -> "M"
            "xai" -> "X"
            "together" -> "TG"
            "pollinations" -> "PL"
            "ollama" -> "OL"
            else -> name.trim().split(Regex("\\s+")).take(2)
                .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                .joinToString("")
                .ifEmpty { "AI" }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape((size.value * 0.3f).dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        parsedColor.copy(alpha = 0.28f),
                        parsedColor.copy(alpha = 0.12f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = parsedColor.copy(alpha = 0.45f),
                shape = RoundedCornerShape((size.value * 0.3f).dp)
            )
    ) {
        Text(
            text = monogram,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.34f).sp,
            color = parsedColor
        )
    }
}
