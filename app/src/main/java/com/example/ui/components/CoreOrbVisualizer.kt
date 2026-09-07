package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PurpleAccent
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CoreOrbVisualizer(
    isListening: Boolean,
    isExecuting: Boolean,
    isSpeaking: Boolean,
    amplitude: Float = 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_anim")

    // Rotation angle for outer cybernetic ring
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rot"
    )

    // Reverse rotation for inner ring
    val innerRingRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(5000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ring_rot"
    )

    // Pulsing core scale
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val activeColor = when {
        isSpeaking -> EmeraldSuccess
        isListening -> CyanPrimary
        isExecuting -> PurpleAccent
        else -> CyanPrimary
    }

    val dynamicScale = if (isListening || isSpeaking || isExecuting) {
        pulseScale + (amplitude * 0.02f).coerceAtMost(0.2f)
    } else {
        1f
    }

    Box(
        modifier = modifier
            .size(200.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Background Glow and Rotating HUD Rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension / 2 - 10f

            // Outer Dashed Orbit Ring
            drawCircle(
                color = activeColor.copy(alpha = 0.35f),
                radius = radius,
                center = center,
                style = Stroke(
                    width = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f), ringRotation)
                )
            )

            // Inner Segmented HUD Ring
            drawCircle(
                color = PurpleAccent.copy(alpha = 0.25f),
                radius = radius * 0.82f,
                center = center,
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(30f, 20f), innerRingRotation)
                )
            )

            // Dynamic Audio Ray Points
            if (isListening || isSpeaking) {
                val numRays = 16
                for (i in 0 until numRays) {
                    val angle = (i * (360f / numRays) + ringRotation) * (Math.PI / 180f).toFloat()
                    val rayLen = 8f + (amplitude * 2.5f)
                    val startX = center.x + (radius * 0.92f) * cos(angle)
                    val startY = center.y + (radius * 0.92f) * sin(angle)
                    val endX = center.x + ((radius * 0.92f) + rayLen) * cos(angle)
                    val endY = center.y + ((radius * 0.92f) + rayLen) * sin(angle)

                    drawLine(
                        color = activeColor.copy(alpha = 0.7f),
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Glowing Holographic Core Sphere
        Box(
            modifier = Modifier
                .size(110.dp)
                .scale(dynamicScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            activeColor,
                            activeColor.copy(alpha = 0.8f),
                            PurpleAccent.copy(alpha = 0.4f),
                            DarkBackground.copy(alpha = 0.9f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = "Autonomous Voice Core",
                tint = DarkBackground,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}
