package com.dasein.poryadok.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.dasein.poryadok.ui.common.*
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {
    @Test fun reducedMotionDoesNotMovePages() {
        for (back in listOf(true, false)) for (direction in -1..1) {
            assertEquals(EnterTransition.None, pageEnter(false, back, direction))
            assertEquals(ExitTransition.None, pageExit(false, back, direction))
        }
    }

    @Test fun progressAlwaysFitsItsTrack() {
        for (bad in listOf(-1f, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY))
            assertEquals(0f, boundedProgress(bad), 0f)
        assertEquals(.45f, boundedProgress(.45f), 0f)
        assertEquals(1f, boundedProgress(2f), 0f)
    }

    @Test fun titleNeverConsumesGestures() {
        val title = TitleScroll(64f)
        fun scroll(x: Float, y: Float, remaining: Float = 0f) {
            assertEquals(Offset.Zero, title.onPostScroll(Offset(x, y), Offset(0f, remaining), NestedScrollSource.UserInput))
        }
        scroll(0f, -32f)
        scroll(80f, 0f)
        assertEquals(.5f, title.fraction, 0f)
        scroll(0f, -128f)
        assertEquals(1f, title.fraction, 0f)
        scroll(0f, 16f)
        assertEquals(.75f, title.fraction, 0f)
        scroll(0f, 0f, 8f)
        assertEquals(0f, title.fraction, 0f)
    }
}
