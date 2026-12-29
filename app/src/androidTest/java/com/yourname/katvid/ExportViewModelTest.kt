package com.yourname.katvid

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yourname.katvid.core.navigation.ExportRoute
import com.yourname.katvid.di.AppContainer
import com.yourname.katvid.feature.export.ExportEffect
import com.yourname.katvid.feature.export.ExportIntent
import com.yourname.katvid.feature.export.ExportState
import com.yourname.katvid.feature.export.ExportViewModel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Checks saving to Movies/KatVid, Cancel, and that temporary files are deleted. */
@RunWith(AndroidJUnit4::class)
class ExportViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = TestVideos.context
    private var savedUri: Uri? = null

    @Before
    fun allowSavingOnOldAndroid() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            instrumentation.uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    @After
    fun cleanUp() {
        // Only removes the video this test saved itself.
        savedUri?.let { context.contentResolver.delete(it, null, null) }
        TestVideos.deleteCopies()
    }

    private fun startExport(): ExportViewModel {
        val source = TestVideos.copyToCache(TestVideos.LANDSCAPE)
        lateinit var viewModel: ExportViewModel
        instrumentation.runOnMainSync {
            viewModel = ExportViewModel(
                ExportRoute(source.toString(), startMs = 0L, endMs = 4_000L, quality = "P480"),
                AppContainer(context).exportVideo,
            )
        }
        return viewModel
    }

    private fun tempFiles() = File(context.cacheDir, "export").listFiles().orEmpty().toList()

    @Test
    fun savesTheVideoAndDeletesTheTemporaryFile() = runBlocking {
        val viewModel = startExport()
        val end = withTimeout(60_000) { viewModel.state.first { !it.isWorking } }
        assertEquals(ExportState.Done, end)
        val result = (withTimeout(5_000) { viewModel.effects.first() } as ExportEffect.OpenResult).route
        val saved = result.outputUri.toUri().also { savedUri = it }

        assertNotNull(TestVideos.tracks(saved).ofType("video/"))
        val realSize = context.contentResolver.openAssetFileDescriptor(saved, "r")!!.use { it.length }
        assertEquals(realSize, result.newBytes)
        assertEquals(emptyList<File>(), tempFiles())
    }

    @Test
    fun cancelStopsAndDeletesTheTemporaryFile() {
        val viewModel = startExport()
        runBlocking { withTimeout(15_000) { viewModel.state.first { it is ExportState.Exporting } } }
        instrumentation.runOnMainSync { viewModel.onIntent(ExportIntent.CancelClicked) }

        // Give a wrongly surviving export time to show itself.
        Thread.sleep(2_000)
        assertEquals(ExportState.Cancelled, viewModel.state.value)
        assertEquals(emptyList<File>(), tempFiles())
    }
}
