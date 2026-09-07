package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
