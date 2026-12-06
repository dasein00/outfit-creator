package com.dasein.poryadok.ui.more

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.data.Settings as AppSettings
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.safeBottom
import com.dasein.poryadok.ui.health.MetabolismScreen
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.launch

/** «Шаги» и «Калории» (метаболизм) — два связанных подраздела: между ними переключает свайп или метка внизу. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StepsCaloriesPager(nav: NavHostController, settings: AppSettings, start: Int) {
    val state = rememberPagerState(initialPage = start) { 2 }
    val scope = rememberCoroutineScope()
    val extra = LocalExtra.current
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state, Modifier.fillMaxSize()) { page ->
            if (page == 0) StepsScreen(nav, settings) else MetabolismScreen(nav)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).safeBottom(extra = 10.dp)
                .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface.copy(alpha = .92f)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("Шаги", "Калории").forEachIndexed { i, t ->
                val on = state.currentPage == i
                Text(
                    t, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else extra.dim,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { scope.launch { state.animateScrollToPage(i) } }.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}
