@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.dasein.poryadok.ui.common

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

internal fun pageEnter(enabled: Boolean, back: Boolean, tabDirection: Int): EnterTransition {
    if (!enabled) return EnterTransition.None
    val direction = if (tabDirection != 0) tabDirection else if (back) -1 else 1
    return fadeIn(Motion.ease(Motion.Card)) +
        slideInHorizontally(Motion.ease(Motion.Page)) { direction * it / if (tabDirection != 0) 10 else 16 }
}

internal fun pageExit(enabled: Boolean, back: Boolean, tabDirection: Int): ExitTransition {
    if (!enabled) return ExitTransition.None
    val direction = if (tabDirection != 0) tabDirection else if (back) -1 else 1
    return fadeOut(tween(Motion.Control)) +
        slideOutHorizontally(Motion.ease(Motion.Card)) { -direction * it / if (tabDirection != 0) 12 else 20 }
}

private val LocalBounds = compositionLocalOf<SharedTransitionScope?> { null }
private val LocalVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

@Composable
internal fun PageLayout(modifier: Modifier, content: @Composable () -> Unit) {
    SharedTransitionLayout(modifier) {
        CompositionLocalProvider(LocalBounds provides this, content = content)
    }
}

@Composable
internal fun AnimatedVisibilityScope.LinkedPage(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalVisibility provides this, content = content)
}

@Composable
internal fun Modifier.activityBounds(route: String): Modifier {
    if (!LocalMotion.current) return this
    val scope = LocalBounds.current ?: return this
    val page = LocalVisibility.current ?: return this
    return with(scope) {
        this@activityBounds.sharedBounds(
            rememberSharedContentState("activity/$route"), page,
            enter = fadeIn(Motion.ease(Motion.Page)), exit = fadeOut(tween(Motion.Control)),
            boundsTransform = BoundsTransform { _, _ -> Motion.ease(Motion.Shared) },
        )
    }
}
