package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VoiceSynthesizerDots(
    isListening: Boolean,
    modifier: Modifier = Modifier,
    dotCount: Int = 9,
    baseDotSize: Dp = 6.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "synthesizer_wave")

    val dotColors = listOf(
        Color(0xFF60A5FA), // Light Blue
        Color(0xFF38BDF8), // Sky Blue
        Color(0xFF818CF8), // Indigo
        Color(0xFFA78BFA), // Purple
        Color(0xFFC084FC), // Violet
        Color(0xFFE879F9), // Fuchsia
        Color(0xFFA78BFA), // Purple
        Color(0xFF818CF8), // Indigo
        Color(0xFF60A5FA)  // Light Blue
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until dotCount) {
            val color = dotColors[i % dotColors.size]
            val duration = if (isListening) 450 + (i * 90) % 400 else 900
            val delayMillis = (i * 75) % 350

            val scaleAnim by infiniteTransition.animateFloat(
                initialValue = if (isListening) 0.6f else 0.8f,
                targetValue = if (isListening) 1.5f else 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(duration, delayMillis = delayMillis, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_scale_$i"
            )

            val offsetYAnim by infiniteTransition.animateFloat(
                initialValue = if (isListening) 2f else 0f,
                targetValue = if (isListening) -3f else 0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(duration, delayMillis = delayMillis, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_offset_$i"
            )

            Box(
                modifier = Modifier
                    .offset(y = offsetYAnim.dp)
                    .size(baseDotSize)
                    .scale(scaleAnim)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Clickable vertical equalizer bars ("|||||") shown by default when the HUD opens.
 * Tapping anywhere on the waveform stops voice listening and returns to text input.
 */
@Composable
fun ListeningWaveformBars(
    isListening: Boolean,
    rmsDb: Float,
    statusLabel: String = "Tap bars to type",
    onStopToText: () -> Unit,
    modifier: Modifier = Modifier,
    barCount: Int = 12
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice_bars_wave")
    val barColors = remember {
        listOf(
            Color(0xFF60A5FA),
            Color(0xFF38BDF8),
            Color(0xFF818CF8),
            Color(0xFFA78BFA),
            Color(0xFFC084FC),
            Color(0xFFE879F9)
        )
    }
    val energy = (rmsDb / 10f).coerceIn(0f, 1f)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onStopToText
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag("hud_voice_waveform_bars"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(26.dp)
        ) {
            val center = (barCount - 1) / 2f
            for (i in 0 until barCount) {
                val distFromCenter = kotlin.math.abs(i - center) / center
                val envelope = (1f - distFromCenter * 0.55f).coerceIn(0.35f, 1f)
                val duration = 380 + (i * 67) % 340
                val delayMs = (i * 55) % 260

                val breath by infiniteTransition.animateFloat(
                    initialValue = if (isListening) 0.28f else 0.18f,
                    targetValue = if (isListening) 0.92f else 0.32f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(duration, delayMillis = delayMs, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "bar_$i"
                )

                val targetHeightDp = (7f + (19f * envelope * ((breath * 0.65f) + (energy * 0.75f)).coerceIn(0.15f, 1.0f))).dp
                val animatedHeight by animateDpAsState(
                    targetValue = targetHeightDp,
                    animationSpec = tween(durationMillis = 90),
                    label = "bar_h_$i"
                )

                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(animatedHeight)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barColors[i % barColors.size])
                )
            }
        }

        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color(0xFF64748B),
            maxLines = 1
        )
    }
}
