package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.FacialLandmarkPoint

// Triangulation mesh edges between the 9 landmark indices:
// 0:LeftEye, 1:RightEye, 2:NoseTip, 3:MouthLeft, 4:MouthRight, 5:Chin, 6:LeftCheek, 7:RightCheek, 8:Forehead
private val MESH_EDGES = listOf(
    8 to 0, 8 to 1, 0 to 1,
    0 to 2, 1 to 2, 8 to 2,
    6 to 0, 6 to 2, 6 to 3, 6 to 5,
    7 to 1, 7 to 2, 7 to 4, 7 to 5,
    2 to 3, 2 to 4, 3 to 4,
    3 to 5, 4 to 5, 2 to 5,
)

@Composable
fun FacialLandmarkOverlay(
    landmarks: List<FacialLandmarkPoint>,
    isScanning: Boolean,
    accentPrimary: Color,
    accentSecondary: Color,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "landmark_overlay_anim")
    val scanSweep by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scan_sweep",
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "node_pulse",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Corner viewfinder brackets
        val inset = w * 0.06f
        val arm = w * 0.08f
        val bracketColor = Color.White.copy(alpha = 0.75f)
        val strokeW = 3f
        // Top-left
        drawLine(bracketColor, Offset(inset, inset), Offset(inset + arm, inset), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + arm), strokeW, StrokeCap.Round)
        // Top-right
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset - arm, inset), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + arm), strokeW, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + arm, h - inset), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset, h - inset - arm), strokeW, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - arm, h - inset), strokeW, StrokeCap.Round)
        drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), strokeW, StrokeCap.Round)

        if (isScanning) {
            val y = h * scanSweep
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentSecondary.copy(alpha = 0.28f),
                        accentPrimary.copy(alpha = 0.08f),
                    ),
                    startY = (y - h * 0.14f).coerceAtLeast(0f),
                    endY = y,
                ),
                topLeft = Offset(0f, (y - h * 0.14f).coerceAtLeast(0f)),
                size = androidx.compose.ui.geometry.Size(w, h * 0.14f),
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, accentSecondary, Color.White, accentPrimary, Color.Transparent),
                ),
                start = Offset(inset, y),
                end = Offset(w - inset, y),
                strokeWidth = 4f,
            )
        }

        if (landmarks.size >= 9) {
            val points = landmarks.map { Offset(it.x * w, it.y * h) }

            // Draw triangulation constellation lines
            MESH_EDGES.forEach { (startIdx, endIdx) ->
                val a = points[startIdx]
                val b = points[endIdx]
                drawLine(
                    color = accentSecondary.copy(alpha = 0.65f),
                    start = a,
                    end = b,
                    strokeWidth = 2.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                )
            }

            // Draw vertical symmetry axis (Forehead -> Nose -> Chin)
            drawLine(
                color = accentPrimary.copy(alpha = 0.8f),
                start = points[8],
                end = points[5],
                strokeWidth = 2.6f,
            )

            // Draw landmark nodes
            points.forEachIndexed { index, center ->
                val nodeColor = if (index == 0 || index == 1 || index == 2) accentPrimary else accentSecondary
                drawCircle(
                    color = nodeColor.copy(alpha = 0.25f),
                    radius = 16f * pulse,
                    center = center,
                )
                drawCircle(
                    color = nodeColor,
                    radius = 9f,
                    center = center,
                    style = Stroke(width = 2.5f),
                )
                drawCircle(
                    color = Color.White,
                    radius = 4f,
                    center = center,
                )
            }
        }
    }
}
