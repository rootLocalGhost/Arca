package com.arca.expressive.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dynamic, Material-color-matched animated Arca logo.
 * Combines the strapped archive folder emblem with rotating sweep-gradient orbitals,
 * a breathing peeking sheet, inward/outward chevron compression motion, and clasp pulse.
 */
@Composable
fun ArcaDynamicLogo(
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    animating: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "arca_dynamic_logo")

    val outerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(6400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outerRotation"
    )

    val innerRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(4600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "innerRotation"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val sheetOffset by infiniteTransition.animateFloat(
        initialValue = -7f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sheetOffset"
    )

    val chevronShift by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "chevronShift"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val containerColor = MaterialTheme.colorScheme.primaryContainer
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    // Use the bright lime accent for the folder face in both modes when available
    val accentBase = if (containerColor.luminance() > 0.5f) containerColor else primaryColor
    val backTop = lerp(accentBase, Color(0xFF3B6300), 0.35f)
    val backBottom = lerp(lerp(accentBase, secondaryColor, 0.25f), Color.Black, if (isDark) 0.45f else 0.38f)
    val frontTop = lerp(accentBase, Color.White, if (isDark) 0.22f else 0.16f)
    val frontBottom = lerp(accentBase, primaryColor, if (isDark) 0.12f else 0.08f)
    val sheetColor = lerp(containerColor, Color.White, 0.72f).copy(alpha = 0.94f)
    val strapTop = Color(0xFF1F2918)
    val strapBottom = Color(0xFF0D110A)
    val inkDark = Color(0xFF0D110A)
    val buckleTop = Color(0xFFF1F6EA)
    val buckleBottom = lerp(accentBase, Color.White, 0.25f)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val s = this.size.minDimension / 512f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            val rotOuter = if (animating) outerRotation else 0f
            val rotInner = if (animating) innerRotation else 45f
            val folderPulse = if (animating) pulseScale else 1f
            val sheetDy = if (animating) sheetOffset else 0f
            val chevDx = if (animating) chevronShift else 0f

            // 1. Outer Sweep Gradient Orbit Ring
            val outerRadius = 232f * s * (0.98f + (folderPulse - 1f) * 0.6f)
            val strokeW = 18f * s
            val orbitLead = if (isDark) primaryColor else Color(0xFF3B6300)
            val orbitTrail = if (isDark) accentBase else Color(0xFF1E7E34)
            rotate(rotOuter, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(orbitLead, orbitTrail, accentBase, orbitLead),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 280f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2f, outerRadius * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }

            // 2. Counter-Rotating Subtle Inner Energy Arc
            val innerOrbitRadius = 204f * s
            rotate(rotInner, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(secondaryColor.copy(alpha = 0.55f), orbitLead.copy(alpha = 0.75f), orbitTrail.copy(alpha = 0.6f), secondaryColor.copy(alpha = 0.55f)),
                        center = center
                    ),
                    startAngle = 35f,
                    sweepAngle = 190f,
                    useCenter = false,
                    topLeft = Offset(center.x - innerOrbitRadius, center.y - innerOrbitRadius),
                    size = Size(innerOrbitRadius * 2f, innerOrbitRadius * 2f),
                    style = Stroke(width = strokeW * 0.65f, cap = StrokeCap.Round)
                )
            }

            // 3. Revolving Orbital Satellite Node
            val angleRad = Math.toRadians(rotOuter.toDouble())
            drawCircle(
                color = orbitLead,
                radius = 14f * s,
                center = Offset(
                    center.x + (outerRadius * cos(angleRad)).toFloat(),
                    center.y + (outerRadius * sin(angleRad)).toFloat()
                )
            )

            // 4. Layered Strapped Folder Emblem (scaled cleanly inside orbital rings)
            scale(scaleX = 0.86f * folderPulse, scaleY = 0.86f * folderPulse, pivot = center) {
                // 4a. Folder Back
                val folderBackPath = Path().apply {
                    moveTo(108f * s, 176f * s)
                    cubicTo(108f * s, 153.9f * s, 125.9f * s, 136f * s, 148f * s, 136f * s)
                    lineTo(214f * s, 136f * s)
                    cubicTo(226.4f * s, 136f * s, 238.1f * s, 141.7f * s, 245.7f * s, 151.5f * s)
                    lineTo(262f * s, 172f * s)
                    lineTo(364f * s, 172f * s)
                    cubicTo(386.1f * s, 172f * s, 404f * s, 189.9f * s, 404f * s, 212f * s)
                    lineTo(404f * s, 344f * s)
                    cubicTo(404f * s, 366.1f * s, 386.1f * s, 384f * s, 364f * s, 384f * s)
                    lineTo(148f * s, 384f * s)
                    cubicTo(125.9f * s, 384f * s, 108f * s, 366.1f * s, 108f * s, 344f * s)
                    close()
                }
                drawPath(
                    path = folderBackPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(backTop, backBottom),
                        startY = 136f * s,
                        endY = 384f * s
                    )
                )

                // 4b. Peeking Inner Document Sheet (breathing vertically)
                drawRoundRect(
                    color = sheetColor,
                    topLeft = Offset(136f * s, (182f + sheetDy) * s),
                    size = Size(240f * s, 44f * s),
                    cornerRadius = CornerRadius(14f * s, 14f * s)
                )

                // 4c. Folder Front Pocket
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(frontTop, frontBottom),
                        start = Offset(108f * s, 204f * s),
                        end = Offset(404f * s, 384f * s)
                    ),
                    topLeft = Offset(108f * s, 204f * s),
                    size = Size(296f * s, 180f * s),
                    cornerRadius = CornerRadius(36f * s, 36f * s)
                )

                // 4d. Vertical Compression Strap
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(strapTop, strapBottom),
                        startY = 204f * s,
                        endY = 384f * s
                    ),
                    topLeft = Offset(234f * s, 204f * s),
                    size = Size(44f * s, 180f * s)
                )

                // 4e. Left & Right Chevrons (> <) pulsing inward & outward
                val leftChevron = Path().apply {
                    moveTo((168f + chevDx) * s, 272f * s)
                    lineTo((192f + chevDx) * s, 294f * s)
                    lineTo((168f + chevDx) * s, 316f * s)
                }
                val rightChevron = Path().apply {
                    moveTo((344f - chevDx) * s, 272f * s)
                    lineTo((320f - chevDx) * s, 294f * s)
                    lineTo((344f - chevDx) * s, 316f * s)
                }
                val chevronStroke = Stroke(
                    width = 14f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                drawPath(path = leftChevron, color = inkDark, style = chevronStroke)
                drawPath(path = rightChevron, color = inkDark, style = chevronStroke)

                // 4f. Center Buckle Outer + Inner Cutout
                val buckleScale = 1f + (folderPulse - 1f) * 1.1f
                val bucklePivot = Offset(256f * s, 294f * s)
                scale(scaleX = buckleScale, scaleY = buckleScale, pivot = bucklePivot) {
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(buckleTop, buckleBottom),
                            start = Offset(224f * s, 262f * s),
                            end = Offset(288f * s, 326f * s)
                        ),
                        topLeft = Offset(224f * s, 262f * s),
                        size = Size(64f * s, 64f * s),
                        cornerRadius = CornerRadius(18f * s, 18f * s)
                    )
                    drawRoundRect(
                        color = inkDark,
                        topLeft = Offset(242f * s, 280f * s),
                        size = Size(28f * s, 28f * s),
                        cornerRadius = CornerRadius(8f * s, 8f * s)
                    )
                }
            }
        }
    }
}
