package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ml.FACE_3D_MAX_PITCH_DEG
import com.example.ml.FACE_3D_MAX_YAW_DEG
import com.example.ml.Face3DExportFormat
import com.example.ml.Face3DMaterial
import com.example.ml.Face3DPrintPreset
import com.example.ml.Face3DPrintSize
import com.example.ml.Face3DSymmetryAnalysis
import com.example.ml.Face3DSymmetryMode
import com.example.ml.FaceMesh3DData
import com.example.ml.FaceMesh3DExporter
import com.example.ml.FaceMesh3DMediaExporter
import com.example.ml.FaceMesh3DPrintExporter
import com.example.ml.FaceMesh3DRenderScratch
import com.example.ml.FaceMesh3DRenderer
import com.example.ml.FaceSymmetry3DEngine
import com.example.ml.Studio3DShareConfig
import com.example.ui.icons.AutoAwesome
import com.example.ui.icons.GridOn
import com.example.ui.theme.LocalSosiaDesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive 60fps 3D Face Studio displaying:
 * - Photorealistic textured 3D mask + 4 studio sculpture materials (Marble, Gold, Hologram, Clay)
 * - 3D Facial Symmetry Lab (Original vs Double Left 3D vs Double Right 3D) with zone breakdown
 * - Viral 3D Spin Video (.MP4) & Studio Poster Card (.PNG) social sharing (100% on-device)
 * - Standard 3D interchange export (.GLB & .OBJ) for Blender, Unity, Unreal Engine, and 3D viewers
 */
@Composable
fun FaceMask3DCard(
    mesh: FaceMesh3DData,
    textureBitmap: Bitmap,
    modifier: Modifier = Modifier,
    archetypeTitle: String? = null,
    initialAutoOrbit: Boolean = true,
    onExportNotice: ((String) -> Unit)? = null,
) {
    if (textureBitmap.isRecycled || mesh.vertexCount < 3 || mesh.triangleCount < 1) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val tokens = LocalSosiaDesignTokens.current

    // Compute 3D symmetry score & watertight Double Left / Double Right 3D variants once per scan
    val symmetryVariants = remember(mesh) { FaceSymmetry3DEngine.analyzeAndBuild(mesh) }
    var selectedMaterial by remember(mesh) { mutableStateOf(Face3DMaterial.PHOTO) }
    var selectedSymmetry by remember(mesh) { mutableStateOf(Face3DSymmetryMode.ORIGINAL) }
    var showSymmetryDetails by remember(mesh) { mutableStateOf(false) }

    val activeMesh = when (selectedSymmetry) {
        Face3DSymmetryMode.ORIGINAL -> mesh
        Face3DSymmetryMode.DOUBLE_LEFT -> symmetryVariants.doubleLeftMesh
        Face3DSymmetryMode.DOUBLE_RIGHT -> symmetryVariants.doubleRightMesh
    }

    var targetYawDeg by remember(mesh) { mutableFloatStateOf(0f) }
    var targetPitchDeg by remember(mesh) { mutableFloatStateOf(0f) }
    var autoOrbit by remember(mesh, initialAutoOrbit) { mutableStateOf(initialAutoOrbit) }
    var isDragging by remember { mutableStateOf(false) }
    var showWireframe by remember { mutableStateOf(false) }

    var showExportDialog by remember { mutableStateOf(false) }
    var selectedExportFormat by remember { mutableStateOf(Face3DExportFormat.STL) }
    var selectedPrintPreset by remember { mutableStateOf(Face3DPrintPreset.RELIEF_MEDALLION) }
    var selectedPrintSize by remember { mutableStateOf(Face3DPrintSize.STANDARD) }
    var isExporting by remember { mutableStateOf(false) }

    val printSummary = remember(
        showExportDialog,
        selectedExportFormat,
        activeMesh,
        selectedPrintPreset,
        selectedPrintSize,
    ) {
        if (showExportDialog && selectedExportFormat == Face3DExportFormat.STL) {
            runCatching {
                FaceMesh3DPrintExporter.estimateSummary(
                    mesh = activeMesh,
                    preset = selectedPrintPreset,
                    size = selectedPrintSize,
                )
            }.getOrNull()
        } else {
            null
        }
    }

    var showShareMediaDialog by remember { mutableStateOf(false) }
    var isRenderingVideo by remember { mutableStateOf(false) }
    var isRenderingCard by remember { mutableStateOf(false) }
    var videoRenderProgress by remember { mutableFloatStateOf(0f) }

    fun snapshotTextureIfNeeded(needsTexture: Boolean): Bitmap? {
        if (!needsTexture || textureBitmap.isRecycled) return null
        return runCatching { textureBitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    }

    fun launchChooserSafely(chooser: Intent) {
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
    }

    fun materialLabel(material: Face3DMaterial): String = when (material) {
        Face3DMaterial.PHOTO -> context.getString(R.string.face3d_material_photo)
        Face3DMaterial.MARBLE -> context.getString(R.string.face3d_material_marble)
        Face3DMaterial.GOLD -> context.getString(R.string.face3d_material_gold)
        Face3DMaterial.HOLOGRAM -> context.getString(R.string.face3d_material_hologram)
        Face3DMaterial.CLAY -> context.getString(R.string.face3d_material_clay)
    }

    fun buildShareConfig(textureSnapshot: Bitmap?): Studio3DShareConfig {
        val matName = materialLabel(selectedMaterial)
        val symModeName = when (selectedSymmetry) {
            Face3DSymmetryMode.ORIGINAL -> null
            Face3DSymmetryMode.DOUBLE_LEFT -> context.getString(R.string.face3d_symmetry_left)
            Face3DSymmetryMode.DOUBLE_RIGHT -> context.getString(R.string.face3d_symmetry_right)
        }
        val modeBadge = if (symModeName != null) "$matName · $symModeName" else matName
        return Studio3DShareConfig(
            mesh = activeMesh,
            textureBitmap = textureSnapshot,
            material = selectedMaterial,
            symmetryMode = selectedSymmetry,
            symmetryPercent = symmetryVariants.analysis.overallPercent,
            archetypeTitle = archetypeTitle,
            brandHeaderText = context.getString(R.string.face3d_share_brand_header),
            modeBadgeText = modeBadge,
            symmetryBadgeText = context.getString(
                R.string.face3d_symmetry_badge,
                symmetryVariants.analysis.overallPercent,
            ),
            footerTagline = context.getString(
                if (mesh.isHighDetail468) R.string.face3d_share_footer_468
                else R.string.face3d_share_footer_relief,
            ),
            accentColorArgb = tokens.canvasAccent.toArgb(),
            showWireframe = showWireframe,
        )
    }

    fun saveExportedMeshToUri(uri: android.net.Uri, format: Face3DExportFormat) {
        isExporting = true
        val textureSnapshot = snapshotTextureIfNeeded(
            format == Face3DExportFormat.GLB && selectedMaterial.usesPortraitTexture,
        )
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = FaceMesh3DExporter.exportBytes(
                            mesh = activeMesh,
                            textureBitmap = textureSnapshot,
                            format = format,
                            material = selectedMaterial,
                            printPreset = selectedPrintPreset,
                            printSize = selectedPrintSize,
                        )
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

    val saveStlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(Face3DExportFormat.STL.mimeType),
    ) { uri ->
        if (uri != null) saveExportedMeshToUri(uri, Face3DExportFormat.STL)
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

    fun launchShareModelExport(format: Face3DExportFormat) {
        isExporting = true
        val textureSnapshot = snapshotTextureIfNeeded(
            format == Face3DExportFormat.GLB && selectedMaterial.usesPortraitTexture,
        )
        coroutineScope.launch {
            val fileName = FaceMesh3DExporter.suggestedFileName(
                format = format,
                printPreset = selectedPrintPreset,
                printSize = selectedPrintSize,
            )
            val chooserTitle = context.getString(R.string.face3d_export_dialog_title)
            val intentResult = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = FaceMesh3DExporter.exportBytes(
                            mesh = activeMesh,
                            textureBitmap = textureSnapshot,
                            format = format,
                            material = selectedMaterial,
                            printPreset = selectedPrintPreset,
                            printSize = selectedPrintSize,
                        )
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
            intentResult.onSuccess { chooser -> launchChooserSafely(chooser) }
                .onFailure { onExportNotice?.invoke(context.getString(R.string.face3d_export_failed)) }
        }
    }

    fun launchShareStudioCard() {
        isRenderingCard = true
        val textureSnapshot = snapshotTextureIfNeeded(selectedMaterial.usesPortraitTexture)
        val config = buildShareConfig(textureSnapshot)
        val captureYaw = if (kotlin.math.abs(targetYawDeg) > 4f) targetYawDeg else 18f
        val capturePitch = if (kotlin.math.abs(targetPitchDeg) > 2f) targetPitchDeg else -4f
        val chooserTitle = context.getString(R.string.face3d_share_dialog_title)

        coroutineScope.launch {
            val result = withContext(Dispatchers.Default) {
                try {
                    FaceMesh3DMediaExporter.createPosterShareIntent(
                        context = context,
                        config = config,
                        yawDeg = captureYaw,
                        pitchDeg = capturePitch,
                        chooserTitle = chooserTitle,
                    )
                } finally {
                    if (textureSnapshot != null && !textureSnapshot.isRecycled) {
                        textureSnapshot.recycle()
                    }
                }
            }
            isRenderingCard = false
            showShareMediaDialog = false
            result.onSuccess { chooser -> launchChooserSafely(chooser) }
                .onFailure { onExportNotice?.invoke(context.getString(R.string.face3d_export_failed)) }
        }
    }

    fun launchShareSpinVideo() {
        isRenderingVideo = true
        videoRenderProgress = 0.05f
        val textureSnapshot = snapshotTextureIfNeeded(selectedMaterial.usesPortraitTexture)
        val config = buildShareConfig(textureSnapshot)
        val chooserTitle = context.getString(R.string.face3d_share_dialog_title)

        coroutineScope.launch {
            val result = withContext(Dispatchers.Default) {
                try {
                    val videoRes = FaceMesh3DMediaExporter.createSpinVideoShareIntent(
                        context = context,
                        config = config,
                        chooserTitle = chooserTitle,
                        onProgress = { progress ->
                            coroutineScope.launch(Dispatchers.Main.immediate) {
                                videoRenderProgress = progress
                            }
                        },
                    )
                    if (videoRes.isSuccess) {
                        videoRes to false
                    } else {
                        // Graceful fallback to high-res 3D Studio Card if device lacks AVC Surface encoder
                        val cardFallback = FaceMesh3DMediaExporter.createPosterShareIntent(
                            context = context,
                            config = config,
                            yawDeg = 18f,
                            pitchDeg = -4f,
                            chooserTitle = chooserTitle,
                        )
                        cardFallback to true
                    }
                } finally {
                    if (textureSnapshot != null && !textureSnapshot.isRecycled) {
                        textureSnapshot.recycle()
                    }
                }
            }
            isRenderingVideo = false
            showShareMediaDialog = false
            val (intentRes, fellBackToCard) = result
            intentRes.onSuccess { chooser ->
                if (fellBackToCard) {
                    onExportNotice?.invoke(context.getString(R.string.face3d_share_video_fallback_card))
                }
                launchChooserSafely(chooser)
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

    val scratch = remember(activeMesh) { FaceMesh3DRenderScratch(activeMesh) }
    val texturePaint = remember(textureBitmap) { FaceMesh3DRenderer.createTexturePaint(textureBitmap) }
    remember(activeMesh, textureBitmap) {
        scratch.updateTextureUVs(activeMesh, textureBitmap.width, textureBitmap.height)
        true
    }
    val accentArgb = tokens.canvasAccent.toArgb()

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
                    .pointerInput(activeMesh) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                autoOrbit = false
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                targetYawDeg = (targetYawDeg + dragAmount.x * 0.34f)
                                    .coerceIn(-FACE_3D_MAX_YAW_DEG, FACE_3D_MAX_YAW_DEG)
                                targetPitchDeg = (targetPitchDeg - dragAmount.y * 0.24f)
                                    .coerceIn(-FACE_3D_MAX_PITCH_DEG, FACE_3D_MAX_PITCH_DEG)
                            },
                        )
                    }
                    .testTag("face_mask_3d_viewport"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (textureBitmap.isRecycled) return@Canvas
                    val w = size.width
                    val h = size.height
                    if (w < 16f || h < 16f) return@Canvas

                    drawIntoCanvas { composeCanvas ->
                        FaceMesh3DRenderer.drawFaceMesh(
                            canvas = composeCanvas.nativeCanvas,
                            centerX = w * 0.5f,
                            centerY = h * 0.495f,
                            viewportSize = min(w, h),
                            mesh = activeMesh,
                            scratch = scratch,
                            texturePaint = texturePaint,
                            material = selectedMaterial,
                            yawDeg = yawDeg,
                            pitchDeg = pitchDeg,
                            showWireframe = showWireframe,
                            accentColorArgb = accentArgb,
                            pedestalCenterY = h * 0.885f,
                            density = density,
                        )
                    }
                }

                // Live telemetry angle pill (top-start)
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

                // Tappable 3D Symmetry Score pill (top-end)
                Surface(
                    color = tokens.darkOverlaySurface.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .border(
                            width = 1.dp,
                            color = tokens.canvasAccent.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(50),
                        )
                        .clickable { showSymmetryDetails = !showSymmetryDetails }
                        .testTag("face_3d_symmetry_badge"),
                ) {
                    Text(
                        text = stringResource(
                            R.string.face3d_symmetry_badge,
                            symmetryVariants.analysis.overallPercent,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.canvasAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                // Bottom hint pill (reflects active 3D symmetry mirror mode or drag hint)
                Surface(
                    color = tokens.darkOverlaySurface.copy(alpha = 0.74f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    Text(
                        text = when (selectedSymmetry) {
                            Face3DSymmetryMode.ORIGINAL -> stringResource(R.string.face3d_drag_hint)
                            Face3DSymmetryMode.DOUBLE_LEFT -> stringResource(R.string.face3d_symmetry_mirror_hint_left)
                            Face3DSymmetryMode.DOUBLE_RIGHT -> stringResource(R.string.face3d_symmetry_mirror_hint_right)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.darkCardInk,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            // 1. 3D Studio Materials Strip (Photo, Marble, Gold, Hologram, Clay)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.face3d_materials_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("face_3d_materials_row"),
                ) {
                    items(Face3DMaterial.entries, key = { it.id }) { mat ->
                        MaterialStyleChip(
                            label = materialLabel(mat),
                            swatchColor = Color(mat.swatchArgb),
                            selected = selectedMaterial == mat,
                            onClick = { selectedMaterial = mat },
                            modifier = Modifier.testTag("face_3d_material_${mat.id}"),
                        )
                    }
                }
            }

            // 2. 3D Facial Symmetry Lab (Original | Left x 2 | Right x 2 + Regional Breakdown)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.face3d_symmetry_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            R.string.face3d_symmetry_badge,
                            symmetryVariants.analysis.overallPercent,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SymmetryModePill(
                        label = stringResource(R.string.face3d_symmetry_original),
                        selected = selectedSymmetry == Face3DSymmetryMode.ORIGINAL,
                        onClick = { selectedSymmetry = Face3DSymmetryMode.ORIGINAL },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("face_3d_symmetry_original"),
                    )
                    SymmetryModePill(
                        label = stringResource(R.string.face3d_symmetry_left),
                        selected = selectedSymmetry == Face3DSymmetryMode.DOUBLE_LEFT,
                        onClick = {
                            selectedSymmetry = Face3DSymmetryMode.DOUBLE_LEFT
                            showSymmetryDetails = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("face_3d_symmetry_left"),
                    )
                    SymmetryModePill(
                        label = stringResource(R.string.face3d_symmetry_right),
                        selected = selectedSymmetry == Face3DSymmetryMode.DOUBLE_RIGHT,
                        onClick = {
                            selectedSymmetry = Face3DSymmetryMode.DOUBLE_RIGHT
                            showSymmetryDetails = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("face_3d_symmetry_right"),
                    )
                }

                AnimatedVisibility(visible = showSymmetryDetails || selectedSymmetry != Face3DSymmetryMode.ORIGINAL) {
                    SymmetryBreakdownPanel(analysis = symmetryVariants.analysis)
                }
            }

            // 3. Compact Viewport Controls Bar (Wireframe, Auto Orbit, Reset)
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

            // 4. Primary Viral Share CTA (3D Spin Video MP4 / Studio Poster Card PNG)
            Button(
                onClick = { showShareMediaDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("face_3d_share_media_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.face3d_share_media_cta),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 5. Secondary 3D Interchange Export CTA (.GLB / .OBJ)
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

    if (showShareMediaDialog) {
        Face3DShareMediaDialog(
            isRenderingVideo = isRenderingVideo,
            isRenderingCard = isRenderingCard,
            videoProgress = videoRenderProgress,
            onShareSpinVideo = { launchShareSpinVideo() },
            onShareStudioCard = { launchShareStudioCard() },
            onDismiss = { if (!isRenderingVideo && !isRenderingCard) showShareMediaDialog = false },
        )
    }

    if (showExportDialog) {
        Face3DExportDialog(
            selectedFormat = selectedExportFormat,
            selectedPrintPreset = selectedPrintPreset,
            selectedPrintSize = selectedPrintSize,
            printSummary = printSummary,
            isExporting = isExporting,
            onSelectFormat = { selectedExportFormat = it },
            onSelectPrintPreset = { selectedPrintPreset = it },
            onSelectPrintSize = { selectedPrintSize = it },
            onSaveToDevice = {
                val fileName = FaceMesh3DExporter.suggestedFileName(
                    format = selectedExportFormat,
                    printPreset = selectedPrintPreset,
                    printSize = selectedPrintSize,
                )
                runCatching {
                    when (selectedExportFormat) {
                        Face3DExportFormat.STL -> saveStlLauncher.launch(fileName)
                        Face3DExportFormat.GLB -> saveGlbLauncher.launch(fileName)
                        Face3DExportFormat.OBJ -> saveObjLauncher.launch(fileName)
                    }
                }.onFailure {
                    showExportDialog = false
                    onExportNotice?.invoke(context.getString(R.string.face3d_export_failed))
                }
            },
            onShareFile = { launchShareModelExport(selectedExportFormat) },
            onDismiss = { if (!isExporting) showExportDialog = false },
        )
    }
}

@Composable
private fun MaterialStyleChip(
    label: String,
    swatchColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        shape = CircleShape,
                    ),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SymmetryModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 1.2.dp else 0.dp,
                color = if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 11.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SymmetryBreakdownPanel(
    analysis: Face3DSymmetryAnalysis,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("face_3d_symmetry_breakdown"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SymmetryZoneRow(
                label = stringResource(R.string.face3d_symmetry_zone_eyes),
                percent = analysis.eyesPercent,
            )
            SymmetryZoneRow(
                label = stringResource(R.string.face3d_symmetry_zone_cheekbones),
                percent = analysis.cheekbonesPercent,
            )
            SymmetryZoneRow(
                label = stringResource(R.string.face3d_symmetry_zone_nose_mouth),
                percent = analysis.noseMouthPercent,
            )
            SymmetryZoneRow(
                label = stringResource(R.string.face3d_symmetry_zone_jawline),
                percent = analysis.jawlinePercent,
            )
        }
    }
}

@Composable
private fun SymmetryZoneRow(
    label: String,
    percent: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        LinearProgressIndicator(
            progress = { (percent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(50)),
        )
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
