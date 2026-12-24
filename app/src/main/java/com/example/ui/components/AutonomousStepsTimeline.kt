package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutonomousStep
import com.example.data.TimelineBlock
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurfaceHighlight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Renders chronological interleaved blocks for an autonomous turn:
 * individual step accordions, AI in-between commentary, and a distinct Final Summary.
 */
@Composable
fun ChronologicalTimelineBlocks(
    blocks: List<TimelineBlock>,
    textColor: Color,
    accentColor: Color,
    isLightSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (blocks.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block.kind) {
                TimelineBlock.KIND_STEP -> {
                    block.step?.let { step ->
                        AutonomousStepAccordionItem(
                            step = step,
                            isLightSurface = isLightSurface
                        )
                    }
                }
                TimelineBlock.KIND_TEXT -> {
                    if (block.text.isNotBlank()) {
                        FormattedMessageText(
                            text = block.text,
                            textColor = textColor,
                            accentColor = accentColor,
                            isLightSurface = isLightSurface,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
                TimelineBlock.KIND_SUMMARY -> {
                    if (block.text.isNotBlank()) {
                        val summaryBg = if (isLightSurface) {
                            Color(0xFFEEF2FF).copy(alpha = 0.72f)
                        } else {
                            CyanPrimary.copy(alpha = 0.08f)
                        }
                        val summaryBorder = if (isLightSurface) {
                            accentColor.copy(alpha = 0.28f)
                        } else {
                            CyanPrimary.copy(alpha = 0.32f)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(summaryBg)
                                .border(0.9.dp, summaryBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "FINAL SUMMARY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = accentColor
                                )
                            }
                            FormattedMessageText(
                                text = block.text,
                                textColor = textColor,
                                accentColor = accentColor,
                                isLightSurface = isLightSurface,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders an AI turn's live multi-step autonomous timeline as individual
 * collapsible accordions (Observe -> Think -> Act -> Wait -> Ask -> Done).
 * Supports both dark Dashboard cards and light HUD overlay cards.
 */
@Composable
fun AutonomousStepsTimeline(
    steps: List<AutonomousStep>,
    isLightSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (steps.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        steps.forEach { step ->
            AutonomousStepAccordionItem(
                step = step,
                isLightSurface = isLightSurface
            )
        }
    }
}

@Composable
private fun AutonomousStepAccordionItem(
    step: AutonomousStep,
    isLightSurface: Boolean
) {
    val isLive = step.status == AutonomousStep.STATUS_RUNNING || step.status == AutonomousStep.STATUS_WAITING
    val hasDetail = step.detail.isNotBlank()
    var expanded by remember(step.id) { mutableStateOf(false) }

    val phaseColor = phaseAccentColor(step.phase, step.status, isLightSurface)
    val phaseIcon = phaseIconFor(step.phase)

    val containerBg = if (isLightSurface) {
        if (isLive) phaseColor.copy(alpha = 0.08f) else Color(0xFFF1F5F9)
    } else {
        if (isLive) phaseColor.copy(alpha = 0.12f) else DarkSurfaceHighlight.copy(alpha = 0.72f)
    }

    val borderColor = if (isLightSurface) {
        if (isLive) phaseColor.copy(alpha = 0.38f) else Color(0xFFE2E8F0)
    } else {
        if (isLive) phaseColor.copy(alpha = 0.45f) else DarkBorder.copy(alpha = 0.8f)
    }

    val titleColor = if (isLightSurface) Color(0xFF1E293B) else TextPrimary
    val detailColor = if (isLightSurface) Color(0xFF475569) else TextSecondary
    val detailBg = if (isLightSurface) Color.White.copy(alpha = 0.85f) else DarkBackground.copy(alpha = 0.65f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(containerBg)
            .border(0.8.dp, borderColor, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (hasDetail) Modifier.clickable { expanded = !expanded } else Modifier
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(phaseColor.copy(alpha = if (isLightSurface) 0.14f else 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = phaseIcon,
                    contentDescription = step.phase,
                    tint = phaseColor,
                    modifier = Modifier.size(12.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = step.title.ifBlank { phaseDefaultLabel(step.phase) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = if (isLive) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = titleColor,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(6.dp))

            when (step.status) {
                AutonomousStep.STATUS_RUNNING,
                AutonomousStep.STATUS_WAITING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.6.dp,
                        color = phaseColor
                    )
                }
                AutonomousStep.STATUS_FAILED -> {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Failed",
                        tint = RoseDanger,
                        modifier = Modifier.size(14.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Done",
                        tint = if (isLightSurface) Color(0xFF16A34A) else EmeraldSuccess,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            if (hasDetail) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse step" else "Expand step",
                    tint = detailColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded && hasDetail,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(detailBg)
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = detailColor
                )
            }
        }
    }
}

private fun phaseIconFor(phase: String): ImageVector = when (phase.uppercase()) {
    AutonomousStep.PHASE_OBSERVE -> Icons.Default.Visibility
    AutonomousStep.PHASE_ACT -> Icons.Default.Bolt
    AutonomousStep.PHASE_WAIT -> Icons.Default.Schedule
    AutonomousStep.PHASE_ASK -> Icons.Default.HelpOutline
    AutonomousStep.PHASE_OFFLINE -> Icons.Default.CloudOff
    else -> Icons.Default.AutoAwesome
}

private fun phaseDefaultLabel(phase: String): String = when (phase.uppercase()) {
    AutonomousStep.PHASE_OBSERVE -> "Observed device state"
    AutonomousStep.PHASE_ACT -> "Executed action"
    AutonomousStep.PHASE_WAIT -> "Waited"
    AutonomousStep.PHASE_ASK -> "Waiting for your input"
    AutonomousStep.PHASE_OFFLINE -> "Offline action"
    else -> "Reasoning step"
}

private fun phaseAccentColor(phase: String, status: String, isLightSurface: Boolean): Color {
    if (status == AutonomousStep.STATUS_FAILED) return RoseDanger
    return when (phase.uppercase()) {
        AutonomousStep.PHASE_OBSERVE -> if (isLightSurface) Color(0xFF0284C7) else CyanPrimary
        AutonomousStep.PHASE_ACT -> if (isLightSurface) Color(0xFF16A34A) else EmeraldSuccess
        AutonomousStep.PHASE_WAIT -> if (isLightSurface) Color(0xFFD97706) else AmberWarning
        AutonomousStep.PHASE_ASK -> if (isLightSurface) Color(0xFF7C3AED) else PurpleAccent
        AutonomousStep.PHASE_OFFLINE -> if (isLightSurface) Color(0xFF0D9488) else CyanPrimary
        else -> if (isLightSurface) Color(0xFF4F46E5) else PurpleAccent
    }
}
