package com.yourname.katvid

import android.Manifest
import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yourname.katvid.ui.export.ExportUiState
import com.yourname.katvid.ui.export.ExportViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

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
                context.applicationContext as Application,
                SavedStateHandle(
                    mapOf("videoUri" to source.toString(), "startMs" to 0L, "endMs" to 4_000L, "quality" to "P480"),
                ),
            )
        }
        return viewModel
    }

    private fun tempFiles() = File(context.cacheDir, "export").listFiles().orEmpty().toList()

    @Test
    fun savesTheVideoAndDeletesTheTemporaryFile() = runBlocking {
        val viewModel = startExport()
        val end = withTimeout(60_000) { viewModel.uiState.first { !it.isWorking } }
        val result = (end as? ExportUiState.Done ?: error("Export ended with $end")).result
        val saved = result.outputUri.toUri().also { savedUri = it }

        assertNotNull(TestVideos.tracks(saved).ofType("video/"))
        val realSize = context.contentResolver.openAssetFileDescriptor(saved, "r")!!.use { it.length }
        assertEquals(realSize, result.newBytes)
        // The state changes just before the file is deleted, so let the main thread finish.
        instrumentation.waitForIdleSync()
        assertEquals(emptyList<File>(), tempFiles())
    }

    @Test
    fun cancelStopsAndDeletesTheTemporaryFile() {
        val viewModel = startExport()
        runBlocking { withTimeout(15_000) { viewModel.uiState.first { it is ExportUiState.Exporting } } }
        instrumentation.runOnMainSync { viewModel.cancel() }

        // Give a wrongly surviving export time to show itself.
        Thread.sleep(2_000)
        assertEquals(ExportUiState.Cancelled, viewModel.uiState.value)
        assertEquals(emptyList<File>(), tempFiles())
    }
}
