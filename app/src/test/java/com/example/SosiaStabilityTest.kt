package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.GlobalSosiaMatch
import com.example.data.ImageStorageHelper
import com.example.data.LoyaltyCalculator
import com.example.data.SosiaProfile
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
}
