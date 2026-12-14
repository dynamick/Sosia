package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GlobalSosiaMatch
import com.example.data.SosiaProfile
import com.example.ui.theme.LocalSosiaDesignTokens
import kotlin.math.hypot

// Stylized simplified landmass polygons in normalized equirectangular (0..1, 0..1) space
private val CONTINENT_POLYGONS: List<List<Pair<Float, Float>>> = listOf(
    // North America
    listOf(0.08f to 0.22f, 0.24f to 0.16f, 0.31f to 0.29f, 0.25f to 0.44f, 0.19f to 0.47f, 0.13f to 0.36f),
    // South America
    listOf(0.25f to 0.50f, 0.34f to 0.55f, 0.37f to 0.67f, 0.30f to 0.85f, 0.26f to 0.72f, 0.23f to 0.58f),
    // Europe
    listOf(0.45f to 0.19f, 0.57f to 0.16f, 0.60f to 0.27f, 0.54f to 0.35f, 0.45f to 0.34f, 0.44f to 0.26f),
    // Africa
    listOf(0.45f to 0.38f, 0.57f to 0.39f, 0.62f to 0.50f, 0.58f to 0.68f, 0.53f to 0.75f, 0.47f to 0.62f, 0.43f to 0.48f),
    // Asia
    listOf(0.58f to 0.16f, 0.84f to 0.19f, 0.89f to 0.35f, 0.81f to 0.49f, 0.72f to 0.50f, 0.62f to 0.42f, 0.59f to 0.29f),
    // Oceania
    listOf(0.79f to 0.62f, 0.89f to 0.64f, 0.91f to 0.76f, 0.82f to 0.79f, 0.77f to 0.71f),
)

@Composable
fun WorldAtlasMapCard(
    ownProfile: SosiaProfile?,
    publicProfiles: List<SosiaProfile>,
    rankedMatches: List<GlobalSosiaMatch>,
    selectedProfileId: String?,
    onSelectProfile: (SosiaProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSosiaDesignTokens.current
    val accentPrimary = MaterialTheme.colorScheme.primary
    val accentSecondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(tokens.darkCardStart, tokens.darkCardEnd, tokens.darkOverlaySurface),
                ),
            )
            .semantics { contentDescription = "Global Sosia Atlas map showing ${publicProfiles.size} indexed profiles" },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(publicProfiles) {
                    detectTapGestures { tapOffset ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val nearest = publicProfiles.minByOrNull { profile ->
                            val pt = latLngToOffset(profile.latitude, profile.longitude, w, h)
                            hypot((pt.x - tapOffset.x).toDouble(), (pt.y - tapOffset.y).toDouble())
                        }
                        if (nearest != null) {
                            val pt = latLngToOffset(nearest.latitude, nearest.longitude, w, h)
                            if (hypot((pt.x - tapOffset.x).toDouble(), (pt.y - tapOffset.y).toDouble()) <= 56.0) {
                                onSelectProfile(nearest)
                            }
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Graticule grid
            val gridColor = Color.White.copy(alpha = 0.06f)
            for (i in 1..5) {
                val y = h * (i / 6f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f)
            }
            for (i in 1..7) {
                val x = w * (i / 8f)
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), 1f)
            }

            // Continents
            CONTINENT_POLYGONS.forEach { polygon ->
                val path = Path().apply {
                    polygon.forEachIndexed { idx, (nx, ny) ->
                        val px = nx * w
                        val py = ny * h
                        if (idx == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(path = path, color = tokens.canvasLandFill.copy(alpha = 0.72f))
                drawPath(
                    path = path,
                    color = tokens.canvasLandStroke.copy(alpha = 0.45f),
                    style = Stroke(width = 1.5f),
                )
            }

            // Connection arcs from user's location (or origin hub) to top 3 matches
            val origin = ownProfile?.let {
                latLngToOffset(it.latitude, it.longitude, w, h)
            } ?: Offset(w * 0.50f, h * 0.34f)

            rankedMatches.take(4).forEachIndexed { index, match ->
                val target = latLngToOffset(match.profile.latitude, match.profile.longitude, w, h)
                val midX = (origin.x + target.x) / 2f
                val midY = minOf(origin.y, target.y) - (h * 0.14f)
                val arcPath = Path().apply {
                    moveTo(origin.x, origin.y)
                    quadraticTo(midX, midY.coerceAtLeast(12f), target.x, target.y)
                }
                val gradientEnd = if (origin == target) target + Offset(1f, 1f) else target
                drawPath(
                    path = arcPath,
                    brush = Brush.linearGradient(
                        listOf(
                            accentPrimary.copy(alpha = if (index == 0) 0.9f else 0.45f),
                            accentSecondary.copy(alpha = if (index == 0) 0.95f else 0.55f),
                        ),
                        start = origin,
                        end = gradientEnd,
                    ),
                    style = Stroke(width = if (index == 0) 3.2f else 1.8f, cap = StrokeCap.Round),
                )
            }

            // Plot all public community pins (sleeker density when 35+ profiles are active)
            val denseAtlas = publicProfiles.size > 35
            val topMatchIds = rankedMatches.take(5).map { it.profile.userId }.toSet()
            publicProfiles.forEach { profile ->
                val pt = latLngToOffset(profile.latitude, profile.longitude, w, h)
                val isOwn = ownProfile?.userId == profile.userId
                val isSelected = selectedProfileId == profile.userId
                val isTopMatch = profile.userId in topMatchIds
                val pinColor = when {
                    isOwn -> accentPrimary
                    isSelected -> tokens.canvasSecondaryAccent
                    isTopMatch -> tokens.canvasAccent
                    else -> accentSecondary
                }
                val haloRadius = when {
                    isSelected -> 17f
                    isOwn || isTopMatch -> 12f
                    denseAtlas -> 7.5f
                    else -> 12f
                }
                val bodyRadius = when {
                    isSelected -> 7.5f
                    isOwn || isTopMatch -> 5.5f
                    denseAtlas -> 3.6f
                    else -> 5.5f
                }
                val dotRadius = if (denseAtlas && !isOwn && !isSelected && !isTopMatch) 1.5f else 2.4f
                drawCircle(
                    color = pinColor.copy(alpha = if (isSelected) 0.36f else if (denseAtlas && !isTopMatch && !isOwn) 0.16f else 0.22f),
                    radius = haloRadius,
                    center = pt,
                )
                drawCircle(
                    color = pinColor,
                    radius = bodyRadius,
                    center = pt,
                )
                drawCircle(
                    color = Color.White,
                    radius = dotRadius,
                    center = pt,
                )
            }
        }

        // Top-left Atlas Badge
        Surface(
            color = tokens.darkOverlaySurface.copy(alpha = 0.78f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp),
        ) {
            Text(
                text = stringResource(R.string.global_profiles_badge, publicProfiles.size),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.darkCardInk,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        // Bottom-right legend
        Surface(
            color = tokens.darkOverlaySurface.copy(alpha = 0.75f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
        ) {
            Text(
                text = if (rankedMatches.isNotEmpty()) {
                    stringResource(R.string.global_top_match_badge, rankedMatches.first().similarityPercent)
                } else {
                    stringResource(R.string.global_tap_pin_badge)
                },
                style = MaterialTheme.typography.labelSmall,
                color = tokens.canvasAccent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

private fun latLngToOffset(lat: Double, lng: Double, width: Float, height: Float): Offset {
    val normX = ((lng + 180.0) / 360.0).toFloat().coerceIn(0.04f, 0.96f)
    val normY = ((90.0 - lat) / 180.0).toFloat().coerceIn(0.08f, 0.92f)
    return Offset(normX * width, normY * height)
}
