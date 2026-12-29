package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ml.Face3DExportFormat
import com.example.ml.FaceMesh3DData
import com.example.ml.FaceMesh3DExporter
import com.example.ui.icons.AutoAwesome
import com.example.ui.icons.GridOn
import com.example.ui.theme.LocalSosiaDesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val MAX_YAW_DEG = 60f
private const val MAX_PITCH_DEG = 32f

/**
 * Reusable zero-allocation scratch buffers for 60 FPS 3D triangle projection, painter sorting,
 * Gouraud studio lighting, and Skia `Canvas.drawVertices` rendering.
 */
private class FaceMesh3DRenderScratch(mesh: FaceMesh3DData) {
    val vCount: Int = mesh.vertexCount
    val triCount: Int = mesh.triangleCount

    val rotZ = FloatArray(vCount)
    val screenXY = FloatArray(vCount * 2)
    val texUVPx = FloatArray(vCount * 2)
    val diffuseColors = IntArray(vCount)
    val specularColors = IntArray(vCount)

    val visibleTriIdx = IntArray(triCount)
    val triDepth = FloatArray(triCount)
    val sortedIndices = ShortArray(triCount * 3)
    val wireLines = FloatArray(triCount * 12)

    // Pre-normalized 3-point studio lighting vectors (+X right, +Y down, +Z forward)
    val keyX: Float
    val keyY: Float
    val keyZ: Float
    val fillX: Float
    val fillY: Float
    val fillZ: Float
    val halfX: Float
    val halfY: Float
    val halfZ: Float

    init {
        val kLen = sqrt(0.32f * 0.32f + 0.30f * 0.30f + 0.90f * 0.90f)
        keyX = -0.32f / kLen
        keyY = -0.30f / kLen
        keyZ = 0.90f / kLen

        val fLen = sqrt(0.55f * 0.55f + 0.14f * 0.14f + 0.78f * 0.78f)
        fillX = 0.55f / fLen
        fillY = 0.14f / fLen
        fillZ = 0.78f / fLen

        // Blinn-Phong half-vector between Key Light and Viewer (0, 0, 1)
        val hx = keyX
        val hy = keyY
        val hz = keyZ + 1f
        val hLen = sqrt(hx * hx + hy * hy + hz * hz)
        halfX = hx / hLen
        halfY = hy / hLen
        halfZ = hz / hLen
    }

    /**
     * Insertion/quicksort hybrid on `visibleTriIdx[0 until count]` ordered ascending by `triDepth`
     * (farthest/backmost triangles first, nose/foreground triangles last).
     */
    fun sortVisibleTriangles(count: Int) {
        if (count <= 1) return
        quickSort(0, count - 1)
    }

    private fun quickSort(low: Int, high: Int) {
        if (high - low < 16) {
            for (i in low + 1..high) {
                val keyIdx = visibleTriIdx[i]
                val keyDepth = triDepth[keyIdx]
                var j = i - 1
                while (j >= low && triDepth[visibleTriIdx[j]] > keyDepth) {
                    visibleTriIdx[j + 1] = visibleTriIdx[j]
                    j--
                }
                visibleTriIdx[j + 1] = keyIdx
            }
            return
        }
        val mid = (low + high) ushr 1
        val pivotDepth = triDepth[visibleTriIdx[mid]]
        var i = low
        var j = high
        while (i <= j) {
            while (triDepth[visibleTriIdx[i]] < pivotDepth) i++
            while (triDepth[visibleTriIdx[j]] > pivotDepth) j--
            if (i <= j) {
                val tmp = visibleTriIdx[i]
                visibleTriIdx[i] = visibleTriIdx[j]
                visibleTriIdx[j] = tmp
                i++
                j--
            }
        }
        if (low < j) quickSort(low, j)
        if (i < high) quickSort(i, high)
    }
}

/**
 * Interactive photorealistic 3D face mask card displayed in the Scan result screen.
 *
 * Uses the user's real portrait bitmap mapped onto the 468-vertex 3D landmark mesh via
 * hardware-accelerated `Canvas.drawVertices` (`BitmapShader` + per-vertex 3-point studio lighting
 * + specular highlight pass). Users can freely drag to orbit the 3D mask in yaw and pitch,
 * toggle the biometric wireframe overlay, or reset/resume gentle auto-orbit.
 */
@Composable
fun FaceMask3DCard(
    mesh: FaceMesh3DData,
    textureBitmap: Bitmap,
    modifier: Modifier = Modifier,
    initialAutoOrbit: Boolean = true,
    onExportNotice: ((String) -> Unit)? = null,
) {
    if (textureBitmap.isRecycled || mesh.vertexCount < 3 || mesh.triangleCount < 1) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val tokens = LocalSosiaDesignTokens.current
    var targetYawDeg by remember(mesh) { mutableFloatStateOf(0f) }
    var targetPitchDeg by remember(mesh) { mutableFloatStateOf(0f) }
    var autoOrbit by remember(mesh, initialAutoOrbit) { mutableStateOf(initialAutoOrbit) }
    var isDragging by remember { mutableStateOf(false) }
    var showWireframe by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var selectedExportFormat by remember { mutableStateOf(Face3DExportFormat.GLB) }
    var isExporting by remember { mutableStateOf(false) }

    fun snapshotExportTexture(format: Face3DExportFormat): Bitmap? {
        if (format != Face3DExportFormat.GLB || textureBitmap.isRecycled) return null
        return runCatching { textureBitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    }

    fun saveExportedMeshToUri(uri: android.net.Uri, format: Face3DExportFormat) {
        isExporting = true
        val textureSnapshot = snapshotExportTexture(format)
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = FaceMesh3DExporter.exportBytes(mesh, textureSnapshot, format)
                        FaceMesh3DExporter.writeBytesToUri(context, uri, bytes).getOrThrow()
                    }
                } finally {
                    if (textureSnapshot != null && !textureSnapshot.isRecycled) {
                        textureSnapshot.recycle()
                    }
                }
            }
            isExporting = false
            showExportDialog = false
            val notice = if (result.isSuccess) {
                context.getString(R.string.face3d_export_saved, format.extension.uppercase())
            } else {
                context.getString(R.string.face3d_export_failed)
            }
            onExportNotice?.invoke(notice)
        }
    }

    val saveGlbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(Face3DExportFormat.GLB.mimeType),
    ) { uri ->
        if (uri != null) saveExportedMeshToUri(uri, Face3DExportFormat.GLB)
    }

    val saveObjLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(Face3DExportFormat.OBJ.mimeType),
    ) { uri ->
        if (uri != null) saveExportedMeshToUri(uri, Face3DExportFormat.OBJ)
    }

    fun launchShareExport(format: Face3DExportFormat) {
        isExporting = true
        val textureSnapshot = snapshotExportTexture(format)
        coroutineScope.launch {
            val fileName = FaceMesh3DExporter.suggestedFileName(format)
            val chooserTitle = context.getString(R.string.face3d_export_dialog_title)
            val intentResult = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = FaceMesh3DExporter.exportBytes(mesh, textureSnapshot, format)
                        FaceMesh3DExporter.createShareableIntent(
                            context = context,
                            fileName = fileName,
                            format = format,
                            bytes = bytes,
                            chooserTitle = chooserTitle,
                        ).getOrThrow()
                    }
                } finally {
                    if (textureSnapshot != null && !textureSnapshot.isRecycled) {
                        textureSnapshot.recycle()
                    }
                }
            }
            isExporting = false
            showExportDialog = false
            intentResult.onSuccess { chooser ->
                val activity = context.findHostActivity()
                val launchIntent = if (activity == null) {
                    Intent(chooser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } else {
                    chooser
                }
                runCatching { (activity ?: context).startActivity(launchIntent) }
                    .onFailure {
                        onExportNotice?.invoke(context.getString(R.string.face3d_export_failed))
                    }
            }.onFailure {
                onExportNotice?.invoke(context.getString(R.string.face3d_export_failed))
            }
        }
    }

    // Smooth organic studio turntable sway when not dragging
    LaunchedEffect(autoOrbit, isDragging, mesh) {
        if (!autoOrbit || isDragging) return@LaunchedEffect
        var startNanos = 0L
        val baseYaw = targetYawDeg
        val basePitch = targetPitchDeg
        while (autoOrbit && !isDragging) {
            withFrameNanos { frameTime ->
                if (startNanos == 0L) startNanos = frameTime
                val elapsedSec = (frameTime - startNanos) / 1_000_000_000f
                val blendIn = (elapsedSec / 0.8f).coerceIn(0f, 1f)
                val orbitYaw = sin(elapsedSec * 0.95f) * 24f
                val orbitPitch = sin(elapsedSec * 0.62f + 0.5f) * 5.5f
                targetYawDeg = baseYaw * (1f - blendIn) + orbitYaw * blendIn
                targetPitchDeg = basePitch * (1f - blendIn) + orbitPitch * blendIn
            }
        }
    }

    val yawDeg by animateFloatAsState(
        targetValue = targetYawDeg,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "face3dYaw",
    )
    val pitchDeg by animateFloatAsState(
        targetValue = targetPitchDeg,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "face3dPitch",
    )

    val scratch = remember(mesh) { FaceMesh3DRenderScratch(mesh) }
    val texturePaint = remember(textureBitmap) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
            isDither = true
            shader = BitmapShader(
                textureBitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        }
    }
    val specularPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            isDither = true
        }
    }
    val wirePaint = remember(tokens.canvasAccent) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeWidth = 1.4f
            color = tokens.canvasAccent.copy(alpha = 0.28f).toArgb()
        }
    }

    // Precompute pixel-space UV texture coordinates whenever mesh or bitmap changes
    remember(mesh, textureBitmap) {
        val bw = textureBitmap.width.toFloat().coerceAtLeast(1f)
        val bh = textureBitmap.height.toFloat().coerceAtLeast(1f)
        for (i in 0 until mesh.vertexCount) {
            scratch.texUVPx[i * 2] = (mesh.uvX[i] * bw).coerceIn(0f, bw)
            scratch.texUVPx[i * 2 + 1] = (mesh.uvY[i] * bh).coerceIn(0f, bh)
        }
        true
    }

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier
            .fillMaxWidth()
            .testTag("face_mask_3d_card"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.face3d_eyebrow),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = stringResource(
                            if (mesh.isHighDetail468) R.string.face3d_badge_468
                            else R.string.face3d_badge_relief,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.face3d_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.face3d_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Interactive 3D Studio Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f / 1.06f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                tokens.darkCardStart.copy(alpha = 0.96f),
                                tokens.darkCardEnd,
                                Color(0xFF07090F),
                            ),
                        ),
                    )
                    .pointerInput(mesh) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                autoOrbit = false
                            },
                            onDragEnd = {
                                isDragging = false
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                targetYawDeg = (targetYawDeg + dragAmount.x * 0.34f)
                                    .coerceIn(-MAX_YAW_DEG, MAX_YAW_DEG)
                                targetPitchDeg = (targetPitchDeg - dragAmount.y * 0.24f)
                                    .coerceIn(-MAX_PITCH_DEG, MAX_PITCH_DEG)
                            },
                        )
                    }
                    .testTag("face_mask_3d_viewport"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w < 16f || h < 16f || textureBitmap.isRecycled) return@Canvas

                    val cx = w * 0.5f
                    val cy = h * 0.47f
                    val radius = min(w, h) * 0.415f

                    // Subtle studio spotlight aura behind the floating 3D mask
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tokens.canvasAccent.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = radius * 1.38f,
                        ),
                        radius = radius * 1.38f,
                        center = Offset(cx, cy),
                    )

                    // Subtle spatial pedestal ring & shadow below the chin
                    val shadowShiftX = (yawDeg / MAX_YAW_DEG) * radius * 0.12f
                    val pedestalCenterY = h * 0.885f
                    drawOval(
                        color = Color.Black.copy(alpha = 0.42f),
                        topLeft = Offset(cx - radius * 0.62f + shadowShiftX, pedestalCenterY - radius * 0.11f),
                        size = Size(radius * 1.24f, radius * 0.22f),
                    )
                    drawOval(
                        color = tokens.canvasAccent.copy(alpha = 0.18f),
                        topLeft = Offset(cx - radius * 0.74f, pedestalCenterY - radius * 0.15f),
                        size = Size(radius * 1.48f, radius * 0.30f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )

                    // Compute live 3D rotation matrices (Yaw around Y, Pitch around X)
                    val yawRad = (yawDeg * PI / 180.0).toFloat()
                    val pitchRad = (pitchDeg * PI / 180.0).toFloat()
                    val cosY = cos(yawRad)
                    val sinY = sin(yawRad)
                    val cosP = cos(pitchRad)
                    val sinP = sin(pitchRad)
                    val cameraDist = 3.25f

                    val vCount = mesh.vertexCount
                    for (i in 0 until vCount) {
                        val px = mesh.posX[i]
                        val py = mesh.posY[i]
                        val pz = mesh.posZ[i]

                        val x1 = px * cosY + pz * sinY
                        val z1 = -px * sinY + pz * cosY
                        val y2 = py * cosP - z1 * sinP
                        val z2 = py * sinP + z1 * cosP

                        scratch.rotZ[i] = z2
                        val persp = cameraDist / (cameraDist - z2).coerceAtLeast(1.1f)
                        scratch.screenXY[i * 2] = cx + x1 * radius * persp
                        scratch.screenXY[i * 2 + 1] = cy + y2 * radius * persp

                        // Rotate smooth vertex normal for real-time 3-point studio lighting
                        val nx0 = mesh.normalX[i]
                        val ny0 = mesh.normalY[i]
                        val nz0 = mesh.normalZ[i]
                        val rnx = nx0 * cosY + nz0 * sinY
                        val rnz1 = -nx0 * sinY + nz0 * cosY
                        val rny = ny0 * cosP - rnz1 * sinP
                        val rnz = ny0 * sinP + rnz1 * cosP

                        val nDotKey = (rnx * scratch.keyX + rny * scratch.keyY + rnz * scratch.keyZ)
                            .coerceIn(0f, 1f)
                        val nDotFill = (rnx * scratch.fillX + rny * scratch.fillY + rnz * scratch.fillZ)
                            .coerceIn(0f, 1f)
                        val rim = (1f - rnz.coerceIn(0f, 1f)).pow(2.3f)

                        // Natural photorealistic studio shading (keeps true skin colors vivid while
                        // sculpting deep volumetric relief on nose, eyes, cheekbones, and jaw)
                        val rMod = (0.58f + 0.35f * nDotKey + 0.09f * nDotFill + 0.04f * rim)
                            .coerceIn(0.55f, 1.0f)
                        val gMod = (0.56f + 0.35f * nDotKey + 0.10f * nDotFill + 0.05f * rim)
                            .coerceIn(0.53f, 1.0f)
                        val bMod = (0.57f + 0.33f * nDotKey + 0.12f * nDotFill + 0.06f * rim)
                            .coerceIn(0.54f, 1.0f)

                        scratch.diffuseColors[i] = AndroidColor.argb(
                            255,
                            (rMod * 255f).roundToInt(),
                            (gMod * 255f).roundToInt(),
                            (bMod * 255f).roundToInt(),
                        )

                        // Subtle Blinn-Phong studio specular highlight gliding over nose & cheekbones
                        val nDotHalf = (rnx * scratch.halfX + rny * scratch.halfY + rnz * scratch.halfZ)
                            .coerceIn(0f, 1f)
                        val spec = nDotHalf.pow(18f)
                        val specAlpha = (spec * 42f + rim * 16f).roundToInt().coerceIn(0, 58)
                        scratch.specularColors[i] = AndroidColor.argb(specAlpha, 255, 248, 242)
                    }

                    // Backface culling + Painter's depth sorting
                    val tris = mesh.triangles
                    val triCount = mesh.triangleCount
                    var visibleCount = 0
                    for (t in 0 until triCount) {
                        val base = t * 3
                        val a = tris[base].toInt()
                        val b = tris[base + 1].toInt()
                        val c = tris[base + 2].toInt()

                        val ax = scratch.screenXY[a * 2]
                        val ay = scratch.screenXY[a * 2 + 1]
                        val bx = scratch.screenXY[b * 2]
                        val by = scratch.screenXY[b * 2 + 1]
                        val cx2 = scratch.screenXY[c * 2]
                        val cy2 = scratch.screenXY[c * 2 + 1]

                        // Cull triangles facing away from the viewer at steep yaw angles
                        val cross2d = (bx - ax) * (cy2 - ay) - (by - ay) * (cx2 - ax)
                        if (cross2d < -0.5f) continue

                        scratch.triDepth[t] = (scratch.rotZ[a] + scratch.rotZ[b] + scratch.rotZ[c]) * 0.3333f
                        scratch.visibleTriIdx[visibleCount++] = t
                    }

                    if (visibleCount <= 0) return@Canvas
                    scratch.sortVisibleTriangles(visibleCount)

                    var outIdx = 0
                    for (k in 0 until visibleCount) {
                        val base = scratch.visibleTriIdx[k] * 3
                        scratch.sortedIndices[outIdx++] = tris[base]
                        scratch.sortedIndices[outIdx++] = tris[base + 1]
                        scratch.sortedIndices[outIdx++] = tris[base + 2]
                    }

                    drawIntoCanvas { composeCanvas ->
                        val nativeCanvas = composeCanvas.nativeCanvas
                        runCatching {
                            // Pass 1: Photorealistic textured 3D face mask with studio Gouraud shading
                            nativeCanvas.drawVertices(
                                AndroidCanvas.VertexMode.TRIANGLES,
                                vCount * 2,
                                scratch.screenXY,
                                0,
                                scratch.texUVPx,
                                0,
                                scratch.diffuseColors,
                                0,
                                scratch.sortedIndices,
                                0,
                                outIdx,
                                texturePaint,
                            )
                            // Pass 2: Soft studio specular sheen across nose bridge, brow & cheeks
                            nativeCanvas.drawVertices(
                                AndroidCanvas.VertexMode.TRIANGLES,
                                vCount * 2,
                                scratch.screenXY,
                                0,
                                null,
                                0,
                                scratch.specularColors,
                                0,
                                scratch.sortedIndices,
                                0,
                                outIdx,
                                specularPaint,
                            )
                            // Optional biometric wireframe overlay (single batched drawLines call)
                            if (showWireframe) {
                                var idx = 0
                                var lineOffset = 0
                                val lines = scratch.wireLines
                                while (idx + 2 < outIdx && lineOffset + 12 <= lines.size) {
                                    val ia = scratch.sortedIndices[idx].toInt() * 2
                                    val ib = scratch.sortedIndices[idx + 1].toInt() * 2
                                    val ic = scratch.sortedIndices[idx + 2].toInt() * 2
                                    val x0 = scratch.screenXY[ia]
                                    val y0 = scratch.screenXY[ia + 1]
                                    val x1 = scratch.screenXY[ib]
                                    val y1 = scratch.screenXY[ib + 1]
                                    val x2 = scratch.screenXY[ic]
                                    val y2 = scratch.screenXY[ic + 1]
                                    lines[lineOffset++] = x0; lines[lineOffset++] = y0
                                    lines[lineOffset++] = x1; lines[lineOffset++] = y1
                                    lines[lineOffset++] = x1; lines[lineOffset++] = y1
                                    lines[lineOffset++] = x2; lines[lineOffset++] = y2
                                    lines[lineOffset++] = x2; lines[lineOffset++] = y2
                                    lines[lineOffset++] = x0; lines[lineOffset++] = y0
                                    idx += 3
                                }
                                if (lineOffset >= 4) {
                                    nativeCanvas.drawLines(lines, 0, lineOffset, wirePaint)
                                }
                            }
                        }
                    }
                }

                // Subtle live telemetry angle pill (top-start)
                Surface(
                    color = tokens.darkOverlaySurface.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = "${if (yawDeg >= 0) "+" else ""}${yawDeg.roundToInt()}° · ${if (pitchDeg >= 0) "+" else ""}${pitchDeg.roundToInt()}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.darkCardInkMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                // Interactive drag hint pill (bottom-center)
                Surface(
                    color = tokens.darkOverlaySurface.copy(alpha = 0.70f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.face3d_drag_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.darkCardInk,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            // Compact Studio Controls Bar (48.dp touch targets enforced)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioControlPill(
                    label = stringResource(
                        if (showWireframe) R.string.face3d_wireframe_on else R.string.face3d_wireframe_off,
                    ),
                    icon = Icons.Default.GridOn,
                    active = showWireframe,
                    onClick = { showWireframe = !showWireframe },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("face_3d_wireframe_toggle"),
                )

                StudioControlPill(
                    label = stringResource(
                        if (autoOrbit) R.string.face3d_orbit_on else R.string.face3d_orbit_off,
                    ),
                    icon = Icons.Default.PlayArrow,
                    active = autoOrbit,
                    onClick = { autoOrbit = !autoOrbit },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("face_3d_orbit_toggle"),
                )

                StudioControlPill(
                    label = stringResource(R.string.face3d_reset_view),
                    icon = Icons.Default.Refresh,
                    active = false,
                    onClick = {
                        autoOrbit = false
                        targetYawDeg = 0f
                        targetPitchDeg = 0f
                    },
                    modifier = Modifier.testTag("face_3d_reset_button"),
                )
            }

            // Export 3D Model CTA (standard .GLB with embedded texture or .OBJ)
            FilledTonalButton(
                onClick = { showExportDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("face_3d_export_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.face3d_export_cta),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showExportDialog) {
        Face3DExportDialog(
            selectedFormat = selectedExportFormat,
            isExporting = isExporting,
            onSelectFormat = { selectedExportFormat = it },
            onSaveToDevice = {
                val fileName = FaceMesh3DExporter.suggestedFileName(selectedExportFormat)
                runCatching {
                    when (selectedExportFormat) {
                        Face3DExportFormat.GLB -> saveGlbLauncher.launch(fileName)
                        Face3DExportFormat.OBJ -> saveObjLauncher.launch(fileName)
                    }
                }.onFailure {
                    showExportDialog = false
                    onExportNotice?.invoke(context.getString(R.string.face3d_export_failed))
                }
            },
            onShareFile = { launchShareExport(selectedExportFormat) },
            onDismiss = { if (!isExporting) showExportDialog = false },
        )
    }
}

@Composable
private fun Face3DExportDialog(
    selectedFormat: Face3DExportFormat,
    isExporting: Boolean,
    onSelectFormat: (Face3DExportFormat) -> Unit,
    onSaveToDevice: () -> Unit,
    onShareFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.face3d_export_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.face3d_export_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                ExportFormatOptionCard(
                    title = stringResource(R.string.face3d_export_glb_title),
                    subtitle = stringResource(R.string.face3d_export_glb_desc),
                    selected = selectedFormat == Face3DExportFormat.GLB,
                    onClick = { onSelectFormat(Face3DExportFormat.GLB) },
                    modifier = Modifier.testTag("face_3d_format_glb"),
                )

                ExportFormatOptionCard(
                    title = stringResource(R.string.face3d_export_obj_title),
                    subtitle = stringResource(R.string.face3d_export_obj_desc),
                    selected = selectedFormat == Face3DExportFormat.OBJ,
                    onClick = { onSelectFormat(Face3DExportFormat.OBJ) },
                    modifier = Modifier.testTag("face_3d_format_obj"),
                )

                if (isExporting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.face3d_export_working),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSaveToDevice,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("face_3d_save_device_button"),
                        ) {
                            Text(text = stringResource(R.string.face3d_export_save_device))
                        }

                        OutlinedButton(
                            onClick = onShareFile,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("face_3d_share_file_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.face3d_export_share_file))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting,
                modifier = Modifier.testTag("face_3d_export_cancel_button"),
            ) {
                Text(text = stringResource(R.string.publish_cancel))
            }
        },
    )
}

@Composable
private fun ExportFormatOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun StudioControlPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

