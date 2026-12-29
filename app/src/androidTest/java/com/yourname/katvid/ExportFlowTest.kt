package com.yourname.katvid

import com.yourname.katvid.route.KatVidNavHost
import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.net.toUri
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yourname.katvid.route.EditorRoute
import com.yourname.katvid.route.ResultRoute
import com.yourname.katvid.core.designsystem.theme.KatVidTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Goes through the real screens.
 *
 * Xiaomi phones block tests from opening a screen (the test then hangs). Allow it first in
 * Settings > Apps > KatVid > Other permissions > "Open new windows while running in the background".
 */
@RunWith(AndroidJUnit4::class)
class ExportFlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = TestVideos.context
    private val savedUris = mutableListOf<Uri>()

    private fun text(id: Int) = context.getString(id)

    @Before
    fun allowSavingOnOldAndroid() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    @After
    fun cleanUp() {
        // Only removes videos this test saved itself.
        savedUris.forEach { context.contentResolver.delete(it, null, null) }
        TestVideos.deleteCopies()
    }

    private fun tempFiles() = File(context.cacheDir, "export").listFiles().orEmpty().toList()

    @Test
    fun editorToExportToResultAndHome() {
        val source = TestVideos.copyToCache(TestVideos.LANDSCAPE)
        lateinit var nav: NavHostController
        rule.setContent {
            nav = rememberNavController()
            KatVidTheme { KatVidNavHost(navController = nav) }
        }
        rule.runOnUiThread { nav.navigate(EditorRoute(source.toString())) }

        val export = hasText(text(R.string.export_button))
        rule.waitUntil(15_000) { rule.onAllNodes(export).fetchSemanticsNodes().isNotEmpty() }
        // The clip is 720p, so 1080p must be turned off.
        rule.onNodeWithText("1080p").assertIsNotEnabled()
        rule.onNodeWithText("480p").performScrollTo().performClick()
        rule.onNode(export).performClick()

        rule.waitUntil(60_000) {
            rule.onAllNodes(hasText(text(R.string.result_title))).fetchSemanticsNodes().isNotEmpty()
        }
        val result = rule.runOnUiThread { nav.currentBackStackEntry!!.toRoute<ResultRoute>() }
        val saved = result.outputUri.toUri().also { savedUris += it }

        assertTrue(result.originalBytes > 0)
        assertTrue(result.newBytes > 0)
        assertTrue("Saved video must be readable", TestVideos.tracks(saved).ofType("video/") != null)
        assertEquals("Temporary files must be deleted", emptyList<File>(), tempFiles())

        rule.onNodeWithText(text(R.string.action_edit_another)).performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.select_video)).assertIsDisplayed()
    }
}
