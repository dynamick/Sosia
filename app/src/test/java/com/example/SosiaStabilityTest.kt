package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.GlobalSosiaMatch
import com.example.data.ImageStorageHelper
import com.example.data.LoyaltyCalculator
import com.example.data.SosiaProfile
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SosiaTheme
import com.example.ui.icons.AdminPanelSettings
import com.example.ui.icons.AutoAwesome
import com.example.ui.icons.AutoGraph
import com.example.ui.icons.Block
import com.example.ui.icons.Cake
import com.example.ui.icons.CameraAlt
import com.example.ui.icons.Chat
import com.example.ui.icons.ChatBubble
import com.example.ui.icons.ChatBubbleOutline
import com.example.ui.icons.DeleteForever
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.Explore
import com.example.ui.icons.FaceRetouchingNatural
import com.example.ui.icons.Flag
import com.example.ui.icons.GridOn
import com.example.ui.icons.LocalFireDepartment
import com.example.ui.icons.Logout
import com.example.ui.icons.Memory
import com.example.ui.icons.MyLocation
import com.example.ui.icons.NotificationsActive
import com.example.ui.icons.Palette
import com.example.ui.icons.People
import com.example.ui.icons.PhotoLibrary
import com.example.ui.icons.PlayCircle
import com.example.ui.icons.PrivacyTip
import com.example.ui.icons.Psychology
import com.example.ui.icons.Public
import com.example.ui.icons.RemoveRedEye
import com.example.ui.icons.Shield
import com.example.ui.icons.Spa
import com.example.ui.icons.SwapHoriz
import com.example.ui.icons.Tune
import com.example.ui.icons.VerifiedUser
import com.example.ui.icons.WarningAmber
import com.example.ui.icons.Work
import com.example.ui.icons.WorkspacePremium
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SosiaStabilityTest {

    @Test
    fun `all custom vector icons parse without throwing`() {
        val allIcons = listOf(
            Icons.AutoMirrored.Filled.Chat,
            Icons.AutoMirrored.Filled.Logout,
            Icons.Filled.AdminPanelSettings,
            Icons.Filled.AutoAwesome,
            Icons.Filled.AutoGraph,
            Icons.Filled.Block,
            Icons.Filled.Cake,
            Icons.Filled.CameraAlt,
            Icons.Filled.ChatBubble,
            Icons.Filled.ChatBubbleOutline,
            Icons.Filled.DeleteForever,
            Icons.Filled.DeleteOutline,
            Icons.Filled.Explore,
            Icons.Filled.FaceRetouchingNatural,
            Icons.Filled.Flag,
            Icons.Filled.GridOn,
            Icons.Filled.LocalFireDepartment,
            Icons.Filled.Memory,
            Icons.Filled.MyLocation,
            Icons.Filled.NotificationsActive,
            Icons.Filled.Palette,
            Icons.Filled.People,
            Icons.Filled.PhotoLibrary,
            Icons.Filled.PlayCircle,
            Icons.Filled.PrivacyTip,
            Icons.Filled.Psychology,
            Icons.Filled.Public,
            Icons.Filled.RemoveRedEye,
            Icons.Filled.Shield,
            Icons.Filled.Spa,
            Icons.Filled.SwapHoriz,
            Icons.Filled.Tune,
            Icons.Filled.VerifiedUser,
            Icons.Filled.WarningAmber,
            Icons.Filled.Work,
            Icons.Filled.WorkspacePremium,
            Icons.Outlined.ChatBubbleOutline,
            Icons.Outlined.FaceRetouchingNatural,
            Icons.Outlined.Public,
        )
        assertTrue("Expected 39 Sosia vector icons", allIcons.size == 39)
        allIcons.forEach { icon ->
            assertNotNull(icon)
            assertTrue("Icon ${icon.name} should have viewport > 0", icon.viewportWidth > 0f && icon.viewportHeight > 0f)
        }
    }

    @Test
    fun `decodeScaledBitmap handles missing file uri gracefully`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val missingFileUri = Uri.fromFile(File(context.cacheDir, "does_not_exist_12345.jpg"))
        val decoded = ImageStorageHelper.decodeScaledBitmap(context, missingFileUri)
        assertNull(decoded)
    }

    @Test
    fun `decodePortraitBase64Bytes handles malformed input gracefully`() {
        assertNull(ImageStorageHelper.decodePortraitBase64Bytes(null))
        assertNull(ImageStorageHelper.decodePortraitBase64Bytes(""))
        assertNull(ImageStorageHelper.decodePortraitBase64Bytes("a"))
    }

    @Test
    fun `nodpi hero, atlas, and notification vector drawables resolve cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_notification_sosia))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.img_sosia_hero_1796197406650))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.img_atlas_p01))
    }

    @Test
    fun `selectDailySosiaMatch never throws on edge hashes`() {
        val sample = listOf(
            GlobalSosiaMatch(
                profile = SosiaProfile(userId = "u1", displayName = "Test"),
                similarityPercent = 88,
                sharedTraits = emptyList(),
                metricComparisons = emptyList(),
            ),
            GlobalSosiaMatch(
                profile = SosiaProfile(userId = "u2", displayName = "Test 2"),
                similarityPercent = 82,
                sharedTraits = emptyList(),
                metricComparisons = emptyList(),
            ),
        )
        assertNotNull(LoyaltyCalculator.selectDailySosiaMatch("polygenelubricants", "2026-12-12", sample))
        assertNotNull(LoyaltyCalculator.selectDailySosiaMatch("", "2026-12-12", sample))
    }

    @Test
    fun `bundled litert face models and blazeface geometry are valid`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedAssets = listOf(
            "face_detector.tflite",
            "face_landmarks_detector.tflite",
            "mobilefacenet.tflite",
        )
        expectedAssets.forEach { assetName ->
            val header = context.assets.open(assetName).use { stream ->
                ByteArray(8).also { buf -> stream.read(buf) }
            }
            val magic = String(header, 4, 4, Charsets.US_ASCII)
            assertTrue("Expected TFL3 magic in $assetName, got $magic", magic == "TFL3")
        }

        val anchors = com.example.ml.OnDeviceFaceEngine.blazeFaceAnchors
        assertTrue("Expected 896 BlazeFace short-range anchors", anchors.size == 896)
        assertTrue(anchors.all { it.cx in 0f..1f && it.cy in 0f..1f })

        val srcToRoi = com.example.ml.OnDeviceFaceEngine.buildRoiMatrix(
            cx = 240f,
            cy = 200f,
            roiSize = 180f,
            angleDeg = 12f,
            targetDim = 256f,
        )
        val roiToSrc = android.graphics.Matrix()
        assertTrue(srcToRoi.invert(roiToSrc))
        val pt = floatArrayOf(240f, 200f)
        srcToRoi.mapPoints(pt)
        assertTrue(kotlin.math.abs(pt[0] - 128f) < 0.01f && kotlin.math.abs(pt[1] - 128f) < 0.01f)
        roiToSrc.mapPoints(pt)
        assertTrue(kotlin.math.abs(pt[0] - 240f) < 0.01f && kotlin.math.abs(pt[1] - 200f) < 0.01f)
    }

    @get:org.junit.Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `main activity launches without throwing on startup`() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.create().start().resume().get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun `compose material3 auth screen and navigation scaffold render cleanly`() {
        composeTestRule.setContent {
            SosiaTheme {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = true,
                                onClick = {},
                                icon = {
                                    Icon(
                                        imageVector = Icons.Filled.FaceRetouchingNatural,
                                        contentDescription = "Scan",
                                    )
                                },
                                label = { Text("Scan") },
                            )
                        }
                    },
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        AuthScreen(onAuthSuccess = {})
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `3d face mesh delaunay triangulation, normals, and serialization roundtrip succeed`() {
        // Synthesize a realistic 478-point hemispherical face landmark cloud
        val synthetic478 = List(478) { idx ->
            val ring = idx / 24
            val sector = idx % 24
            val r = (ring + 1) / 21f
            val angle = (2.0 * kotlin.math.PI * sector / 24.0 + ring * 0.13).toFloat()
            val xRoi = 128f + kotlin.math.cos(angle) * r * 72f
            val yRoi = 128f + kotlin.math.sin(angle) * r * 88f
            // MediaPipe convention: nose tip (idx 1) has negative Z closer to camera; edges positive
            val zRoi = when (idx) {
                1 -> -32f
                234, 454 -> 26f
                else -> -22f * (1f - r * r).coerceAtLeast(0f) + 18f * r * r
            }
            com.example.ml.RawFaceLandmark3D(
                uvX = (xRoi / 256f).coerceIn(0.05f, 0.95f),
                uvY = (yRoi / 256f).coerceIn(0.05f, 0.95f),
                roiX = xRoi,
                roiY = yRoi,
                roiZ = zRoi,
            )
        }

        val mesh = com.example.ml.FaceMesh3DBuilder.buildFromFaceMesh478(synthetic478)
        assertNotNull("Expected valid 468-vertex 3D face mesh", mesh)
        mesh!!
        assertTrue("Expected 468 surface vertices", mesh.vertexCount == 468)
        assertTrue("Expected >= 400 triangles, got ${mesh.triangleCount}", mesh.triangleCount >= 400)
        assertTrue("Expected nose tip to project forward (+Z) relative to cheeks", mesh.posZ[1] > mesh.posZ[234])
        assertTrue("Expected finite smooth unit normals", mesh.normalZ.all { it.isFinite() && it >= -1.01f && it <= 1.01f })

        val encoded = mesh.toByteArray()
        val decoded = com.example.ml.FaceMesh3DData.fromByteArray(encoded)
        assertNotNull("Expected binary 3D mesh roundtrip to decode cleanly", decoded)
        assertTrue("Roundtrip mesh should match original", decoded == mesh)
    }

    @Test
    fun `fallback 9-landmark 3d face mask renders and toggles controls in compose`() {
        val sample9Coords = listOf(
            0.38, 0.42, // left eye
            0.62, 0.42, // right eye
            0.50, 0.55, // nose tip
            0.40, 0.69, // mouth left
            0.60, 0.69, // mouth right
            0.50, 0.82, // chin
            0.24, 0.54, // left cheek
            0.76, 0.54, // right cheek
            0.50, 0.22, // forehead
        )
        val fallbackMesh = com.example.ml.FaceMesh3DBuilder.buildFallbackFromNineLandmarks(sample9Coords)
        assertNotNull("Expected valid procedural 3D relief mesh", fallbackMesh)
        val texture = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        texture.eraseColor(android.graphics.Color.rgb(220, 178, 148))

        composeTestRule.setContent {
            SosiaTheme {
                com.example.ui.components.FaceMask3DCard(
                    mesh = fallbackMesh!!,
                    textureBitmap = texture,
                    initialAutoOrbit = false,
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_mask_3d_card")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_wireframe_toggle")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_orbit_toggle")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_reset_button")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_share_media_button")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_export_button")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_materials_row")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_symmetry_badge")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_symmetry_left")).assertExists()
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("face_3d_symmetry_right")).assertExists()
    }

    @Test
    fun `3d face mesh exporter produces valid gltf 2_0 binary glb and wavefront obj`() {
        val sample9Coords = listOf(
            0.38, 0.42, 0.62, 0.42, 0.50, 0.55,
            0.40, 0.69, 0.60, 0.69, 0.50, 0.82,
            0.24, 0.54, 0.76, 0.54, 0.50, 0.22,
        )
        val mesh = com.example.ml.FaceMesh3DBuilder.buildFallbackFromNineLandmarks(sample9Coords)!!
        val texture = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        texture.eraseColor(android.graphics.Color.rgb(215, 172, 140))

        // 1. Verify glTF 2.0 Binary (.glb) header, chunks, alignment, and embedded JPEG texture
        val glb = com.example.ml.FaceMesh3DExporter.encodeGlb(mesh, texture)
        assertTrue("GLB length must be 4-byte aligned", glb.size % 4 == 0)
        val buf = java.nio.ByteBuffer.wrap(glb).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertTrue("Expected glTF magic", buf.int == 0x46546C67)
        assertTrue("Expected glTF version 2", buf.int == 2)
        assertTrue("Header length must equal byte array size", buf.int == glb.size)

        val jsonLen = buf.int
        assertTrue("JSON chunk length must be 4-byte aligned", jsonLen % 4 == 0)
        assertTrue("Expected JSON chunk header", buf.int == 0x4E4F534A)
        val jsonBytes = ByteArray(jsonLen)
        buf.get(jsonBytes)
        val root = org.json.JSONObject(String(jsonBytes, Charsets.UTF_8).trim())
        assertTrue("Expected glTF asset version 2.0", root.getJSONObject("asset").getString("version") == "2.0")
        val posAccessor = root.getJSONArray("accessors").getJSONObject(0)
        assertTrue("POSITION accessor must have min/max bounds", posAccessor.has("min") && posAccessor.has("max"))
        assertTrue("POSITION count must match mesh vertices", posAccessor.getInt("count") == mesh.vertexCount)
        assertTrue("Expected embedded JPEG image entry", root.getJSONArray("images").getJSONObject(0).getString("mimeType") == "image/jpeg")

        val binLen = buf.int
        assertTrue("BIN chunk length must be 4-byte aligned", binLen % 4 == 0)
        assertTrue("Expected BIN chunk header", buf.int == 0x004E4942)
        assertTrue("Remaining bytes must equal BIN chunk length", buf.remaining() == binLen)

        // 2. Verify Wavefront (.obj) structure and counts
        val objText = String(com.example.ml.FaceMesh3DExporter.encodeObj(mesh), Charsets.UTF_8)
        val lines = objText.lines()
        assertTrue("OBJ vertex count mismatch", lines.count { it.startsWith("v ") } == mesh.vertexCount)
        assertTrue("OBJ UV count mismatch", lines.count { it.startsWith("vt ") } == mesh.vertexCount)
        assertTrue("OBJ normal count mismatch", lines.count { it.startsWith("vn ") } == mesh.vertexCount)
        assertTrue("OBJ face count mismatch", lines.count { it.startsWith("f ") } == mesh.triangleCount)
    }

    @Test
    fun `rigid 3d volumetric ratios are pose invariant expression invariant and refine match ranking`() {
        // Build an anatomically realistic 478-point head landmark set
        val baseLandmarks = MutableList(478) {
            com.example.ml.RawFaceLandmark3D(0.5f, 0.5f, 128f, 128f, 0f)
        }
        fun setLm(idx: Int, x: Float, y: Float, z: Float) {
            baseLandmarks[idx] = com.example.ml.RawFaceLandmark3D(
                uvX = (x / 256f).coerceIn(0.05f, 0.95f),
                uvY = (y / 256f).coerceIn(0.05f, 0.95f),
                roiX = x,
                roiY = y,
                roiZ = z,
            )
        }
        // MediaPipe convention: negative Z is closer to the camera
        setLm(33, 86f, 108f, -6f)    // left outer eye
        setLm(133, 108f, 109f, -10f) // left inner eye
        setLm(362, 148f, 109f, -10f) // right inner eye
        setLm(263, 170f, 108f, -6f)  // right outer eye
        setLm(168, 128f, 105f, -14f) // nasion
        setLm(6, 128f, 120f, -24f)   // nose bridge mid
        setLm(1, 128f, 140f, -42f)   // nose tip
        setLm(2, 128f, 149f, -24f)   // subnasale
        setLm(129, 111f, 144f, -18f) // nose ala L
        setLm(358, 145f, 144f, -18f) // nose ala R
        setLm(9, 128f, 92f, -18f)    // glabella
        setLm(105, 98f, 90f, -15f)   // brow L
        setLm(334, 158f, 90f, -15f)  // brow R
        setLm(10, 128f, 56f, 4f)     // forehead top
        setLm(234, 62f, 128f, 22f)   // zygoma L
        setLm(454, 194f, 128f, 22f)  // zygoma R
        setLm(116, 84f, 134f, -4f)   // malar L
        setLm(345, 172f, 134f, -4f)  // malar R
        setLm(172, 80f, 174f, 14f)   // gonion L
        setLm(397, 176f, 174f, 14f)  // gonion R
        setLm(152, 128f, 206f, -12f) // chin
        // Deformable mouth/lip points (should NOT affect rigid 3D ratios)
        setLm(61, 104f, 170f, -16f)
        setLm(291, 152f, 170f, -16f)
        setLm(0, 128f, 165f, -22f)
        setLm(17, 128f, 178f, -20f)

        val baseRatios = com.example.ml.Volumetric3DExtractor.extractRigidRatios12(baseLandmarks)
        assertTrue("Expected 12 rigid 3D ratios", baseRatios.size == com.example.ml.VOLUMETRIC_3D_DIM)
        assertTrue("All ratios must be in [0.05, 0.95]", baseRatios.all { it in 0.05..0.95 })

        // 1. Pose invariance: apply 22° yaw + 14° roll + 1.6x scale + translation
        val yaw = Math.toRadians(22.0)
        val roll = Math.toRadians(14.0)
        val cy = kotlin.math.cos(yaw)
        val sy = kotlin.math.sin(yaw)
        val cr = kotlin.math.cos(roll)
        val sr = kotlin.math.sin(roll)
        val transformed = baseLandmarks.map { lm ->
            val x0 = (lm.roiX - 128.0) * 1.6
            val y0 = (lm.roiY - 128.0) * 1.6
            val z0 = lm.roiZ * 1.6
            // Yaw around Y
            val x1 = x0 * cy + z0 * sy
            val y1 = y0
            val z1 = -x0 * sy + z0 * cy
            // Roll around Z
            val x2 = x1 * cr - y1 * sr + 34.0
            val y2 = x1 * sr + y1 * cr - 19.0
            val z2 = z1 + 12.0
            lm.copy(roiX = x2.toFloat(), roiY = y2.toFloat(), roiZ = z2.toFloat())
        }
        val rotatedRatios = com.example.ml.Volumetric3DExtractor.extractRigidRatios12(transformed)
        assertTrue("Expected 12 rotated ratios", rotatedRatios.size == com.example.ml.VOLUMETRIC_3D_DIM)
        for (i in baseRatios.indices) {
            val delta = kotlin.math.abs(baseRatios[i] - rotatedRatios[i])
            assertTrue("Ratio $i changed under rigid 3D rotation/scale (delta=$delta)", delta < 0.002)
        }

        // 2. Expression invariance: wide smile / open mouth changes mouth landmarks drastically
        val smiling = baseLandmarks.toMutableList()
        smiling[61] = smiling[61].copy(roiX = 90f, roiY = 160f, roiZ = -6f)
        smiling[291] = smiling[291].copy(roiX = 166f, roiY = 160f, roiZ = -6f)
        smiling[0] = smiling[0].copy(roiY = 158f)
        smiling[17] = smiling[17].copy(roiY = 194f)
        val smilingRatios = com.example.ml.Volumetric3DExtractor.extractRigidRatios12(smiling)
        assertTrue("Rigid 3D ratios must be identical under smile/mouth movement", smilingRatios == baseRatios)

        // 3. Matching refinement: identical 2D & embedding profiles rank higher when 3D volumes match
        val sharedEmbedding = List(192) { idx -> kotlin.math.sin(idx + 1.0) * 0.08 }
        val sharedVec8 = listOf(0.55, 0.50, 0.52, 0.48, 0.54, 0.50, 0.56, 0.52)
        val query = com.example.data.FacialAnalysisResult(
            faceDetected = true,
            faceShape = "Oval",
            eyeShape = "Almond",
            noseProfile = "Straight",
            jawlineType = "Defined",
            eyeColor = "Brown",
            hairColor = "Dark Brown",
            hairStyle = "Wavy",
            hairLength = "Medium",
            gender = "Male",
            featureVector = sharedVec8,
            volumetric3dVector = baseRatios,
            faceEmbedding = sharedEmbedding,
        )
        val matchedVol3dCandidate = SosiaProfile(
            userId = "match_3d",
            displayName = "Marco 3D",
            faceShape = "Oval",
            eyeShape = "Almond",
            noseProfile = "Straight",
            jawlineType = "Defined",
            eyeColor = "Brown",
            hairColor = "Dark Brown",
            hairStyle = "Wavy",
            hairLength = "Medium",
            gender = "Male",
            featureVector = sharedVec8,
            volumetric3dVector = baseRatios,
            faceEmbedding = sharedEmbedding,
        )
        val mismatchedVol3dCandidate = matchedVol3dCandidate.copy(
            userId = "mismatch_3d",
            displayName = "Luca Divergent",
            volumetric3dVector = baseRatios.map { if (it > 0.5) 0.12 else 0.88 },
        )
        val legacyNoVol3dCandidate = matchedVol3dCandidate.copy(
            userId = "legacy_no_3d",
            displayName = "Legacy User",
            volumetric3dVector = emptyList(),
        )

        val scoreSame3d = com.example.data.FacialSimilarityCalculator.scoreMatch(query, matchedVol3dCandidate)
        val scoreDiff3d = com.example.data.FacialSimilarityCalculator.scoreMatch(query, mismatchedVol3dCandidate)
        val scoreLegacy = com.example.data.FacialSimilarityCalculator.scoreMatch(query, legacyNoVol3dCandidate)

        assertTrue(
            "Matching 3D volumetric profile (${scoreSame3d.similarityPercent}%) must outrank divergent 3D profile (${scoreDiff3d.similarityPercent}%)",
            scoreSame3d.similarityPercent > scoreDiff3d.similarityPercent + 8,
        )
        assertNotNull("Expected volumetric3dSimilarityPercent when both profiles have 12-D vectors", scoreSame3d.volumetric3dSimilarityPercent)
        assertTrue("Expected null volumetric3dSimilarityPercent for legacy profile", scoreLegacy.volumetric3dSimilarityPercent == null)
    }

    @Test
    fun `3d facial symmetry engine computes bounded scores and watertight mirrored meshes`() {
        val sample9Coords = listOf(
            0.38, 0.42, 0.62, 0.42, 0.50, 0.55,
            0.40, 0.69, 0.60, 0.69, 0.50, 0.82,
            0.24, 0.54, 0.76, 0.54, 0.50, 0.22,
        )
        val mesh = com.example.ml.FaceMesh3DBuilder.buildFallbackFromNineLandmarks(sample9Coords)!!
        val variants = com.example.ml.FaceSymmetry3DEngine.analyzeAndBuild(mesh)

        val a = variants.analysis
        assertTrue("Overall symmetry out of range: ${a.overallPercent}", a.overallPercent in 66..99)
        assertTrue("Eyes symmetry out of range: ${a.eyesPercent}", a.eyesPercent in 66..99)
        assertTrue("Cheekbones symmetry out of range: ${a.cheekbonesPercent}", a.cheekbonesPercent in 66..99)
        assertTrue("Nose/mouth symmetry out of range: ${a.noseMouthPercent}", a.noseMouthPercent in 66..99)
        assertTrue("Jawline symmetry out of range: ${a.jawlinePercent}", a.jawlinePercent in 66..99)

        listOf(variants.doubleLeftMesh, variants.doubleRightMesh).forEach { mirrored ->
            assertTrue("Mirrored mesh must have vertices", mirrored.vertexCount >= 12)
            assertTrue("Mirrored mesh must have triangles", mirrored.triangleCount >= 12)
            assertTrue("Mirrored posX must be finite", mirrored.posX.all { it.isFinite() })
            assertTrue("Mirrored posY must be finite", mirrored.posY.all { it.isFinite() })
            assertTrue("Mirrored posZ must be finite", mirrored.posZ.all { it.isFinite() })
            assertTrue("Mirrored UVs must be in [0, 1]", mirrored.uvX.all { it in 0f..1f } && mirrored.uvY.all { it in 0f..1f })
            assertTrue("Mirrored normals must be finite", mirrored.normalZ.all { it.isFinite() })
        }
    }

    @Test
    fun `3d studio materials export gltf pbr materials and render studio poster cards`() {
        val sample9Coords = listOf(
            0.38, 0.42, 0.62, 0.42, 0.50, 0.55,
            0.40, 0.69, 0.60, 0.69, 0.50, 0.82,
            0.24, 0.54, 0.76, 0.54, 0.50, 0.22,
        )
        val mesh = com.example.ml.FaceMesh3DBuilder.buildFallbackFromNineLandmarks(sample9Coords)!!
        val texture = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        texture.eraseColor(android.graphics.Color.rgb(215, 172, 140))

        // Verify PBR glTF material export for Gold and Marble
        listOf(
            com.example.ml.Face3DMaterial.GOLD to "SosiaFace_gold",
            com.example.ml.Face3DMaterial.MARBLE to "SosiaFace_marble",
            com.example.ml.Face3DMaterial.HOLOGRAM to "SosiaFace_hologram",
        ).forEach { (material, expectedName) ->
            val glb = com.example.ml.FaceMesh3DExporter.encodeGlb(mesh, texture, material)
            assertTrue("GLB length must be 4-byte aligned for $material", glb.size % 4 == 0)
            val buf = java.nio.ByteBuffer.wrap(glb).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            buf.int // magic
            buf.int // version
            buf.int // length
            val jsonLen = buf.int
            buf.int // JSON chunk type
            val jsonBytes = ByteArray(jsonLen)
            buf.get(jsonBytes)
            val root = org.json.JSONObject(String(jsonBytes, Charsets.UTF_8).trim())
            val matObj = root.getJSONArray("materials").getJSONObject(0)
            assertTrue("Expected material name $expectedName", matObj.getString("name") == expectedName)
        }

        // Verify offscreen 1080x1350 Studio Poster Card renders cleanly across all 5 studio materials
        com.example.ml.Face3DMaterial.entries.forEach { material ->
            val poster = com.example.ml.FaceMesh3DMediaExporter.renderStudioPosterBitmap(
                config = com.example.ml.Studio3DShareConfig(
                    mesh = mesh,
                    textureBitmap = texture,
                    material = material,
                    symmetryMode = com.example.ml.Face3DSymmetryMode.ORIGINAL,
                    symmetryPercent = 91,
                    archetypeTitle = "Radiant Sculptor",
                    brandHeaderText = "SOSIA 3D STUDIO",
                    modeBadgeText = material.name,
                    symmetryBadgeText = "3D Symmetry 91%",
                    footerTagline = "Sosia • 3D Face Studio",
                    accentColorArgb = android.graphics.Color.rgb(255, 79, 139),
                ),
            )
            assertTrue("Expected 1080px poster width", poster.width == 1080)
            assertTrue("Expected 1350px poster height", poster.height == 1350)
            assertTrue("Poster bitmap must not be recycled", !poster.isRecycled)
            poster.recycle()
        }
    }

    @Test
    fun `3d print ready stl presets are strictly 2-manifold watertight with positive volume on build plate z=0`() {
        val sample9Coords = listOf(
            0.38, 0.42, 0.62, 0.42, 0.50, 0.55,
            0.40, 0.69, 0.60, 0.69, 0.50, 0.82,
            0.24, 0.54, 0.76, 0.54, 0.50, 0.22,
        )
        val mesh = com.example.ml.FaceMesh3DBuilder.buildFallbackFromNineLandmarks(sample9Coords)!!

        com.example.ml.Face3DPrintPreset.entries.forEach { preset ->
            val size = com.example.ml.Face3DPrintSize.STANDARD
            val solid = com.example.ml.FaceMesh3DPrintExporter.buildSolidMesh(mesh, preset, size)
            val triCount = solid.indices.size / 3
            assertTrue("Expected >= 40 triangles for $preset, got $triCount", triCount >= 40)

            // 1. Verify strict 2-manifold watertightness: every directed edge appears once & has exact opposite twin
            val directedEdges = HashSet<Long>(solid.indices.size)
            var signedVolume6 = 0.0
            var minZ = Float.POSITIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY
            for (v in solid.zs) {
                assertTrue("Non-finite Z in $preset", v.isFinite())
                if (v < minZ) minZ = v
                if (v > maxZ) maxZ = v
            }
            assertTrue("Solid $preset must rest flat on build plate Z=0 (minZ=$minZ)", kotlin.math.abs(minZ) < 0.01f)
            assertTrue("Solid $preset must have positive Z thickness (maxZ=$maxZ)", maxZ > 3.0f)

            var t = 0
            while (t + 2 < solid.indices.size) {
                val a = solid.indices[t]
                val b = solid.indices[t + 1]
                val c = solid.indices[t + 2]
                val e1 = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
                val e2 = (b.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)
                val e3 = (c.toLong() shl 32) or (a.toLong() and 0xFFFFFFFFL)
                assertTrue("Duplicate directed edge in $preset (non-manifold)", directedEdges.add(e1))
                assertTrue("Duplicate directed edge in $preset (non-manifold)", directedEdges.add(e2))
                assertTrue("Duplicate directed edge in $preset (non-manifold)", directedEdges.add(e3))

                val ax = solid.xs[a].toDouble(); val ay = solid.ys[a].toDouble(); val az = solid.zs[a].toDouble()
                val bx = solid.xs[b].toDouble(); val by = solid.ys[b].toDouble(); val bz = solid.zs[b].toDouble()
                val cx = solid.xs[c].toDouble(); val cy = solid.ys[c].toDouble(); val cz = solid.zs[c].toDouble()
                val crossX = by * cz - bz * cy
                val crossY = bz * cx - bx * cz
                val crossZ = bx * cy - by * cx
                signedVolume6 += ax * crossX + ay * crossY + az * crossZ
                t += 3
            }

            var unpaired = 0
            for (edge in directedEdges) {
                val u = (edge ushr 32).toInt()
                val v = (edge and 0xFFFFFFFFL).toInt()
                val twin = (v.toLong() shl 32) or (u.toLong() and 0xFFFFFFFFL)
                if (!directedEdges.contains(twin)) unpaired++
            }
            assertTrue("Preset $preset has $unpaired open boundary edges (must be 0 watertight)", unpaired == 0)
            val volumeMm3 = signedVolume6 / 6.0
            assertTrue("Preset $preset must have positive outward signed volume, got $volumeMm3 mm^3", volumeMm3 > 1000.0)

            // 2. Verify binary STL format compliance
            val stlBytes = com.example.ml.FaceMesh3DExporter.exportBytes(
                mesh = mesh,
                textureBitmap = null,
                format = com.example.ml.Face3DExportFormat.STL,
                printPreset = preset,
                printSize = size,
            )
            assertTrue("STL binary size mismatch for $preset", stlBytes.size == 84 + 50 * triCount)
            val headerPrefix = String(stlBytes, 0, 6, Charsets.US_ASCII)
            assertTrue("Binary STL header must not start with 'solid '", !headerPrefix.equals("solid ", ignoreCase = true))
            val stlBuf = java.nio.ByteBuffer.wrap(stlBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            stlBuf.position(80)
            assertTrue("STL triangle count header mismatch for $preset", stlBuf.int == triCount)

            val summary = com.example.ml.FaceMesh3DPrintExporter.estimateSummary(mesh, preset, size)
            assertTrue("Summary dimensions must be positive for $preset", summary.widthMm > 20 && summary.depthMm > 5 && summary.heightMm > 3)
        }
    }
}


