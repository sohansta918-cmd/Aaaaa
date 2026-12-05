package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RainbowBrandPalette
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun BlinkingRainbowBrandText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineSmall,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    letterSpacing: TextUnit = 1.5.sp,
    textAlign: TextAlign = TextAlign.Center
) {
    val transition = rememberInfiniteTransition(label = "rainbow_blink_transition")

    // Main pulse: smoothly oscillates brightness between light (0f) and deep/vivid (1f)
    val mainPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blink_pulse"
    )

    // Subtle shimmer wave across letters for lively sparkle
    val shimmerPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_wave"
    )

    val lightTintTarget = lerp(MaterialTheme.colorScheme.background, Color.White, 0.5f)
    var colorSlot = 0

    val annotated = buildAnnotatedString {
        text.forEach { ch ->
            if (ch.isWhitespace()) {
                append(ch)
            } else {
                val baseColor = RainbowBrandPalette[colorSlot % RainbowBrandPalette.size]
                val wave = ((sin(shimmerPhase - colorSlot * 0.55f) + 1f) * 0.5f)
                val intensity = (0.72f * mainPulse + 0.28f * wave).coerceIn(0f, 1f)

                // Lighten color on dim phase -> deep saturated hue on bright phase
                val mixedColor = lerp(
                    start = lerp(baseColor, lightTintTarget, 0.45f),
                    stop = baseColor,
                    fraction = intensity
                )
                val finalAlpha = 0.38f + 0.62f * intensity
                val glowRadius = 2f + 16f * intensity

                withStyle(
                    SpanStyle(
                        color = mixedColor.copy(alpha = finalAlpha),
                        fontWeight = fontWeight,
                        letterSpacing = letterSpacing,
                        shadow = Shadow(
                            color = baseColor.copy(alpha = 0.15f + 0.65f * intensity),
                            offset = Offset(0f, 0f),
                            blurRadius = glowRadius
                        )
                    )
                ) {
                    append(ch)
                }
                colorSlot++
            }
        }
    }

    Text(
        text = annotated,
        style = style,
        textAlign = textAlign,
        modifier = modifier
    )
}
