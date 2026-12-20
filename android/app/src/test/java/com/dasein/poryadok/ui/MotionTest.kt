package com.dasein.poryadok.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.dasein.poryadok.ui.common.*
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {
    @Test fun bottomBarReversesOnlyOnVerticalScrollAndReturnsAtTheTop() {
        val bar = BottomBarScroll()
        fun scroll(x: Float, y: Float, remaining: Float = 0f) {
            assertEquals(Offset.Zero, bar.onPostScroll(Offset(x, y), Offset(0f, remaining), NestedScrollSource.UserInput))
        }
        scroll(400f, 0f)
        scroll(0f, -14f)
        assertEquals(false, bar.hidden)
        scroll(0f, -15f)
        assertEquals(true, bar.hidden)
        scroll(-400f, 0f)
        scroll(0f, 3f)
        assertEquals(true, bar.hidden)
        scroll(0f, 24f)
        assertEquals(false, bar.hidden)
        scroll(0f, -50f)
        scroll(0f, 0f, 6f)
        assertEquals(false, bar.hidden)
    }

    @Test fun reverseGestureRevealsBarBeforeNestedChildConsumesIt() {
        val bar = BottomBarScroll(12f)
        bar.onPostScroll(Offset(0f, -20f), Offset.Zero, NestedScrollSource.UserInput)
        bar.onPreScroll(Offset(200f, 20f), NestedScrollSource.UserInput)
        assertEquals(true, bar.hidden)
        assertEquals(Offset.Zero, bar.onPreScroll(Offset(0f, 14f), NestedScrollSource.UserInput))
        assertEquals(false, bar.hidden)
    }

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

    @Test fun markStretchesAndSettlesInBothDirections() {
        assertEquals(Offset(10f, 50f), markSpan(30f, 30f, 40f, 120f))
        assertEquals(Offset(10f, 80f), markSpan(60f, 30f, 40f, 120f))
        assertEquals(Offset(10f, 80f), markSpan(30f, 60f, 40f, 120f))
        assertEquals(Offset(40f, 80f), markSpan(60f, 60f, 40f, 120f))
    }

    @Test fun markStaysInsideAfterResizeOrRapidSelection() {
        for (lead in -100..300 step 5) for (tail in -100..300 step 5) {
            val span = markSpan(lead.toFloat(), tail.toFloat(), 40f, 120f)
            org.junit.Assert.assertTrue(span.x >= 0f && span.y <= 120f)
            org.junit.Assert.assertTrue(span.y - span.x in 40f..80f)
        }
    }

    @Test fun tapBlendsNeighborsWithoutPullingInDistantPages() {
        for (sign in listOf(-1f, 1f)) {
            assertEquals(.07f * sign, sign + pageCompensation(sign), .0001f)
            assertEquals(.035f * sign, .5f * sign + pageCompensation(.5f * sign), .0001f)
            assertEquals(1.07f * sign, 2f * sign + pageCompensation(2f * sign), .0001f)
        }
        assertEquals(0f, pageCompensation(0f), 0f)
    }

    @Test fun oneFlickAlwaysMovesOnlyOneSection() {
        for (speed in listOf(.5f, 4f, 12f, 100f)) {
            val gestures = SectionSwipes()
            gestures.begin(0f)
            assertEquals(1, gestures.release(.85f, speed, 5))
            gestures.settled()
            gestures.begin(5f)
            assertEquals(4, gestures.release(4.2f, -speed, 5))
        }
    }

    @Test fun rapidSwipesCountEvenBeforeThePreviousAnimationReachesHalfway() {
        for (direction in listOf(1, -1)) {
            val gestures = SectionSwipes()
            val first = if (direction > 0) 0 else 5
            for (step in 1..5) {
                val down = first + direction * (step - 1) * .22f
                gestures.begin(down)
                assertEquals(first + step * direction,
                    gestures.release(down + direction * .12f, direction * 6f, 5))
            }
        }
    }

    @Test fun reversalSubtractsOneStepAndAWeakDragKeepsThePendingTarget() {
        val gestures = SectionSwipes()
        gestures.begin(1f)
        assertEquals(2, gestures.release(1.15f, 5f, 5))
        gestures.begin(1.2f)
        assertEquals(3, gestures.release(1.4f, 5f, 5))
        gestures.begin(1.55f)
        assertEquals(3, gestures.release(1.57f, 0f, 5))
        gestures.begin(1.65f)
        assertEquals(2, gestures.release(1.5f, -7f, 5))
        gestures.settled()
        gestures.begin(4f)
        assertEquals(3, gestures.release(3.55f, 0f, 5))
    }

    @Test fun gesturesClampAtBothEndsAndConsumeEachTouchOnce() {
        val gestures = SectionSwipes()
        gestures.begin(0f)
        assertEquals(0, gestures.release(0f, -7f, 5))
        org.junit.Assert.assertNull(gestures.release(0f, -7f, 5))
        gestures.settled()
        gestures.begin(5f)
        assertEquals(5, gestures.release(5f, 7f, 5))
        gestures.begin(5f)
        assertEquals(4, gestures.release(4.8f, -4f, 5))
    }

    @Test fun indicatorFollowsSwipeAndReversalAcrossUnequalTabs() {
        assertEquals(Offset(10f, 60f), indicatorSpan(10f, 60f, 60f, 150f, 0f))
        assertEquals(Offset(35f, 105f), indicatorSpan(10f, 60f, 60f, 150f, .5f))
        assertEquals(Offset(60f, 150f), indicatorSpan(10f, 60f, 60f, 150f, 1f))
        assertEquals(indicatorSpan(10f, 60f, 60f, 150f, .25f), indicatorSpan(60f, 150f, 10f, 60f, .75f))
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
