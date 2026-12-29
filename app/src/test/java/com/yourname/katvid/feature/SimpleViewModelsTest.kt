package com.yourname.katvid.feature

import com.yourname.katvid.core.navigation.ResultRoute
import com.yourname.katvid.feature.home.HomeEffect
import com.yourname.katvid.feature.home.HomeIntent
import com.yourname.katvid.feature.home.HomeViewModel
import com.yourname.katvid.feature.result.ResultEffect
import com.yourname.katvid.feature.result.ResultIntent
import com.yourname.katvid.feature.result.ResultViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Intent in, effect out. */
class SimpleViewModelsTest {

    @Test
    fun `home opens the picker, ignores a closed picker, then opens the editor`() = runBlocking {
        val viewModel = HomeViewModel()
        viewModel.onIntent(HomeIntent.SelectVideoClicked)
        assertEquals(HomeEffect.OpenVideoPicker, viewModel.effects.first())

        viewModel.onIntent(HomeIntent.VideoPicked(null))
        viewModel.onIntent(HomeIntent.VideoPicked("content://video"))
        assertEquals(HomeEffect.OpenEditor("content://video"), viewModel.effects.first())
    }

    @Test
    fun `result plays the saved video and works out the change in size`() = runBlocking {
        val viewModel = ResultViewModel(ResultRoute("content://saved", originalBytes = 100, newBytes = 25))
        assertEquals(75, viewModel.state.value.savedPercent)
        viewModel.onIntent(ResultIntent.PlayClicked)
        assertEquals(ResultEffect.PlayVideo("content://saved"), viewModel.effects.first())
    }

    @Test
    fun `result shows no change when the original size is unknown`() {
        val viewModel = ResultViewModel(ResultRoute("content://saved", originalBytes = 0, newBytes = 25))
        assertNull(viewModel.state.value.savedPercent)
    }
}
