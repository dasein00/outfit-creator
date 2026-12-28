package com.dasein.poryadok.ui

import android.content.Context
import com.dasein.poryadok.ui.theme.EclipseMode
import com.dasein.poryadok.ui.theme.Look
import com.dasein.poryadok.ui.theme.LookSettings

/** Маршруты с разными параметрами (например, «Сон» и «Вода») — разные ярлыки. */
internal object SidebarLinks {
    private const val KEY = "sidebar_routes"
    val choices by lazy {
        (NavTabs.DEFAULT + NavTabs.CHOICES).distinctBy(Tab::route).filterNot { it.route == Routes.SETTINGS }
    }
    fun resolve(saved: String?, available: List<Tab>, defaults: List<Tab>): List<Tab> {
        val byRoute = available.associateBy(Tab::route)
        val routes = saved?.split(';') ?: defaults.map(Tab::route)
        val found = routes.distinct().mapNotNull(byRoute::get)
        return found.ifEmpty { available.take(1) }
    }
    fun read(context: Context): List<Tab> {
        val prefs = context.getSharedPreferences("ui_state", Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY, null)
        val links = resolve(saved, choices, NavTabs.state.value)
        if (saved != null && prefs.getBoolean("sidebar_kitchen_added", false)) return links
        val kitchen = choices.filter { (it.route == Routes.SHOPPING || it.route == Routes.FRIDGE) && it !in links }
        val updated = links.take(1) + kitchen + links.drop(1)
        if (saved != null) save(context, updated)
        return updated
    }

    fun save(context: Context, items: List<Tab>) {
        context.getSharedPreferences("ui_state", Context.MODE_PRIVATE).edit()
            .putBoolean("sidebar_kitchen_added", true)
            .putString(KEY, items.joinToString(";") { it.route }).apply()
    }
}

internal fun sidebarTarget(progress: Float, velocityDp: Float, opening: Boolean): Boolean = when {
    velocityDp > 420f -> true
    velocityDp < -420f -> false
    opening -> progress >= .32f
    else -> progress > .68f
}

/** Сохраняем рисунок и оттенок пользовательского фона для обратного переключения. */
internal fun sidebarLook(look: LookSettings, night: Boolean, previous: LookSettings?): LookSettings {
    if (look.eclipse != EclipseMode.Off) {
        val alternate = previous?.eclipse?.takeIf { it.colored && it.dark == night }
        return look.copy(eclipse = alternate ?: if (night) EclipseMode.Night else EclipseMode.Day)
    }
    if (look.bgRgb != 0 && Look.isDark(Look.color(look.bgRgb)) != night) {
        return look.copy(bgRgb = 0, bgStyle = -1, bgFx = -1)
    }
    if (look.bgRgb == 0 && previous != null && previous.bgRgb != 0 &&
        Look.isDark(Look.color(previous.bgRgb)) == night) {
        return look.copy(bgRgb = previous.bgRgb, bgStyle = previous.bgStyle, bgFx = previous.bgFx)
    }
    return look
}
