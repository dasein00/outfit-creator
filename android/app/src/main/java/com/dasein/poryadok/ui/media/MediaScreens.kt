@file:OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dasein.poryadok.ui.media

import com.dasein.poryadok.ui.common.MotionMessage
import com.dasein.poryadok.ui.common.gridMotion
import com.dasein.poryadok.ui.common.favoritePulse
import com.dasein.poryadok.ui.common.listMotion
import com.dasein.poryadok.ui.common.LoadingRows
import com.dasein.poryadok.ui.common.fadeUp
import com.dasein.poryadok.ui.common.cardViewport
import com.dasein.poryadok.ui.common.Hint
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import com.dasein.poryadok.ui.common.NumberField
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Button
import androidx.compose.material3.CircularProgressIndicator
import com.dasein.poryadok.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.dasein.poryadok.ui.common.FloatingActionButton
import com.dasein.poryadok.ui.common.Icon
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.MediaItem
import com.dasein.poryadok.data.MediaList
import com.dasein.poryadok.data.MediaListItem
import com.dasein.poryadok.data.MediaKind
import com.dasein.poryadok.data.MediaStatus
import com.dasein.poryadok.data.TopItem
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.MediaDiscover
import com.dasein.poryadok.logic.MediaHit
import com.dasein.poryadok.logic.MediaParse
import com.dasein.poryadok.logic.MediaCatalog
import com.dasein.poryadok.ui.common.FilterOption
import com.dasein.poryadok.ui.common.SearchField
import com.dasein.poryadok.ui.common.SingleFilter
import com.dasein.poryadok.ui.common.SortButton
import androidx.compose.foundation.layout.Spacer
import com.dasein.poryadok.system.MediaSearch
import com.dasein.poryadok.system.MediaSource
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.ConfirmDialog
import com.dasein.poryadok.ui.common.DatePickDialog
import com.dasein.poryadok.ui.common.Empty
import com.dasein.poryadok.ui.common.FieldButton
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.GlyphPickerDialog
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.IconAction
import com.dasein.poryadok.ui.common.Images
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.common.rememberImage
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun kindIcon(kind: Int) = when (kind) { MediaKind.SERIES -> "habit/03"; MediaKind.BOOK -> "habit/11"; else -> "habit/01" }

/** Постер: локальный файл, иначе заглушка с иконкой. */
@Composable
fun Poster(item: MediaItem, width: Dp, modifier: Modifier = Modifier) {
    val img by rememberImage(item.poster.takeIf { it.isNotBlank() }, 600)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.width(width).aspectRatio(2f / 3f).clip(shape).background(LocalExtra.current.cardHigh),
        contentAlignment = Alignment.Center,
    ) {
        val b = img
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(kindIcon(item.kind), width * .3f, badge = false)
            Text(item.title, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
        }
    }
}

@Composable
fun UrlImage(url: String, width: Dp) {
    val bmp by produceState<android.graphics.Bitmap?>(null, url) { value = MediaSearch.thumb(url) }
    Box(Modifier.width(width).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(LocalExtra.current.cardHigh)) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
fun Stars10(value: Int, size: Int = 22, onChange: ((Int) -> Unit)? = null) {
    Row {
        (1..10).forEach { i ->
            Text(
                if (i <= value) "★" else "☆", fontSize = size.sp, color = MaterialTheme.colorScheme.primary,
                modifier = if (onChange != null) Modifier.clickable { onChange(if (value == i) 0 else i) }.padding(horizontal = 1.dp) else Modifier,
            )
        }
    }
}

private const val FAV = 99

/**
 * Коллекция одного вида как в каталогах-агрегаторах: «Продолжить» с прогрессом, поиск по словам,
 * фильтры кнопками со списком вариантов снизу (статус, жанр, годы, страна, автор, оценки, длительность, списки, метки),
 * сортировка, сетка или список, «Что посмотреть?» и статистика.
 */
@Composable
fun MediaListScreen(nav: NavHostController, kind: Int) {
    val extra = LocalExtra.current
    val all by observe<List<MediaItem>?>(null) { Graph.extra.media() }
    var status by rememberSaveable(kind) { mutableStateOf("") }
    var genre by rememberSaveable(kind) { mutableStateOf("") }
    var decade by rememberSaveable(kind) { mutableStateOf("") }
    var country by rememberSaveable(kind) { mutableStateOf("") }
    var creator by rememberSaveable(kind) { mutableStateOf("") }
    var rating by rememberSaveable(kind) { mutableStateOf("") }
    var ext by rememberSaveable(kind) { mutableStateOf("") }
    var len by rememberSaveable(kind) { mutableStateOf("") }
    var tag by rememberSaveable(kind) { mutableStateOf("") }
    var listKey by rememberSaveable(kind) { mutableStateOf("") }
    var sort by rememberSaveable(kind) { mutableStateOf(MediaSort.NEW) }
    var grid by rememberSaveable(kind) { mutableStateOf(true) }
    var group by rememberSaveable(kind) { mutableStateOf(com.dasein.poryadok.logic.MediaShelf.Group.NONE) }
    var selected by remember(kind) { mutableStateOf(setOf<Long>()) }
    var bulk by remember { mutableStateOf(false) }
    var renameAll by remember { mutableStateOf(false) }
    var q by rememberSaveable(kind) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var import by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf(false) }
    /** Откуда брать случайный тайтл: null — закрыто; иначе название источника и кандидаты. */
    var random by remember { mutableStateOf<Pair<String, List<MediaItem>>?>(null) }
    var randomSource by remember { mutableStateOf(false) }
    val lists by observe(emptyList()) { Graph.extra.mediaLists() }
    val listItems by observe(emptyList()) { Graph.extra.mediaListItems() }
    var newList by remember { mutableStateOf(false) }
    var renameList by remember { mutableStateOf<MediaList?>(null) }
    var deleteList by remember { mutableStateOf<MediaList?>(null) }
    val myLists = lists.filter { it.kind == -1 || it.kind == kind }
    val listFilter = listKey.toLongOrNull() ?: 0L
    val smart = com.dasein.poryadok.logic.MediaShelf.smart(listKey)
    val now = System.currentTimeMillis()
    val names = MediaStatus.names(kind)
    val base = all.orEmpty().filter { it.kind == kind }
    val query = remember(q) { com.dasein.poryadok.logic.TextQuery.parse(q) }
    val split = MediaCatalog::split
    val pass: (MediaItem, String?) -> Boolean = { m, skip ->
        com.dasein.poryadok.logic.TextQuery.matches(listOf(m.title, m.originalTitle, m.creators, m.cast, m.genres, m.description, m.tags).joinToString(" "), query) &&
            (skip == "status" || status.isEmpty() || (status == "fav" && m.favorite) || status == "${m.status}") &&
            (skip == "genre" || genre.isEmpty() || genre in split(m.genres)) &&
            (skip == "decade" || decade.isEmpty() || MediaCatalog.decade(m.year) == decade) &&
            (skip == "country" || country.isEmpty() || country in split(m.countries)) &&
            (skip == "creator" || creator.isEmpty() || creator in split(m.creators)) &&
            (skip == "rating" || MediaCatalog.ratingMatches(rating, m.myRating)) &&
            (skip == "ext" || ext.isEmpty() || (m.externalRating ?: 0.0) >= ext.toDouble()) &&
            (skip == "len" || MediaCatalog.lengthMatches(len, m)) &&
            (skip == "tag" || tag.isEmpty() || tag in split(m.tags)) &&
            (skip == "list" || (smart?.test?.invoke(m, now) ?: (listFilter == 0L || listItems.any { it.listId == listFilter && it.mediaId == m.id })))
    }
    val list = sortMedia(base.filter { pass(it, null) }, sort)
    fun facet(group: String, values: (MediaItem) -> List<String>): List<FilterOption> =
        base.filter { pass(it, group) }.flatMap(values).groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { FilterOption(it.key, it.key, it.value) }
    fun countIn(group: String, test: (MediaItem) -> Boolean) = base.count { pass(it, group) && test(it) }
    val active = listOf(status, genre, decade, country, creator, rating, ext, len, tag, listKey).count { it.isNotEmpty() }
    Screen(
        title = MediaKind.plural[kind],
        actions = {
            if (selected.isNotEmpty()) {
                TextButton(onClick = { selected = list.map { it.id }.toSet() }) { Text(btnLabel("Все")) }
                TextButton(onClick = { selected = emptySet() }) { Text(btnLabel("Отмена")) }
            } else IconAction("habit/24", "Найти онлайн") { nav.navigate(Routes.mediaSearch(kind)) }
        },
        fab = {
            if (selected.isNotEmpty()) androidx.compose.material3.ExtendedFloatingActionButton(elevation = com.dasein.poryadok.ui.common.fabElevation(), 
                onClick = { bulk = true }, containerColor = com.dasein.poryadok.ui.common.fabColor(),
                text = { Text("Действия · ${selected.size}") }, icon = { Glyph("ui:folder", 20.dp) },
            ) else Box {
                FloatingActionButton(elevation = com.dasein.poryadok.ui.common.fabElevation(), onClick = { menu = true }, containerColor = com.dasein.poryadok.ui.common.fabColor()) { Icon(Icons.Default.Add, "Добавить") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(btnLabel("Найти в каталоге")) }, leadingIcon = { Glyph("habit/24", 20.dp) }, onClick = { menu = false; nav.navigate(Routes.mediaSearch(kind)) })
                    if (kind == MediaKind.BOOK) DropdownMenuItem(text = { Text(btnLabel("Читалка: мои файлы книг")) }, leadingIcon = { Glyph("books/08", 20.dp) }, onClick = { menu = false; nav.navigate(com.dasein.poryadok.ui.reader.READER_ROUTE) })
                    if (kind != MediaKind.BOOK) DropdownMenuItem(text = { Text("По ссылке (Кинопоиск, Шикимори)") }, leadingIcon = { Glyph("ui:globe", 20.dp) }, onClick = { menu = false; nav.navigate(MEDIA_LINK_ROUTE) })
                    DropdownMenuItem(text = { Text(btnLabel("Заполнить карточку самому")) }, leadingIcon = { Glyph("habit/23", 20.dp) }, onClick = { menu = false; nav.navigate(Routes.media(0, kind)) })
                    if (kind != MediaKind.BOOK) DropdownMenuItem(text = { Text(btnLabel("Импорт с Кинопоиска")) }, leadingIcon = { Glyph("habit/01", 20.dp) }, onClick = { menu = false; nav.navigate(Routes.kpImport(kind)) })
                    DropdownMenuItem(text = { Text(btnLabel("Импорт списка текстом")) }, leadingIcon = { Glyph("habit/26", 20.dp) }, onClick = { menu = false; import = true })
                    DropdownMenuItem(text = { Text(btnLabel("Новая папка")) }, leadingIcon = { Glyph("ui:folder", 20.dp) }, onClick = { menu = false; newList = true })
                    DropdownMenuItem(text = { Text(btnLabel("Переименовать папки и статусы")) }, leadingIcon = { Glyph("ui:pencil", 20.dp) }, onClick = { menu = false; renameAll = true })
                }
            }
        },
    ) { pad ->
        val items = all
        if (items == null) { LoadingRows(Modifier.padding(pad).fillMaxSize()); return@Screen }
        LazyVerticalGrid(
            GridCells.Adaptive(110.dp), Modifier.padding(pad).fadeUp(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SearchField(q, { q = it }, "Название, режиссёр, актёр, жанр, метка")
                    Gap(8.dp)
                    if (kind == MediaKind.BOOK) ReadingGoalCard(base) { nav.navigate(Routes.media(it.id, kind)) }
                    else ContinueShelf(base.filter { it.status == MediaStatus.IN_PROGRESS }.sortedByDescending { it.startedDay ?: 0L }) { nav.navigate(Routes.media(it.id, kind)) }
                    FolderShelf(base, myLists, listItems, listKey, onSelect = { listKey = it }, onNew = { newList = true }, onEdit = { renameList = it }, onRenameAll = { renameAll = true })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SortButton(MediaSort.entries, sort, { it.label }) { sort = it }
                        Spacer(Modifier.weight(1f))
                        SortButton(com.dasein.poryadok.logic.MediaShelf.Group.entries, group, { if (it == com.dasein.poryadok.logic.MediaShelf.Group.NONE) "Группы" else it.label.removePrefix("По ").replaceFirstChar(Char::uppercase) }) { group = it }
                        Text(
                            if (grid) "▦" else "☰", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { grid = !grid }.padding(8.dp),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SingleFilter(
                            "Статус",
                            names.mapIndexed { i, n -> FilterOption("$i", n, countIn("status") { it.status == i }) } +
                                FilterOption("fav", "Любимые", countIn("status") { it.favorite }),
                            status, allLabel = "Любой", allCount = countIn("status") { true },
                        ) { status = it }
                        SingleFilter("Жанр", facet("genre") { split(it.genres) }, genre, allLabel = "Все жанры") { genre = it }
                        SingleFilter("Годы", facet("decade") { listOfNotNull(MediaCatalog.decade(it.year)) }.sortedByDescending { it.key }, decade, allLabel = "Любые") { decade = it }
                        SingleFilter("Страна", facet("country") { split(it.countries) }, country, allLabel = "Все страны") { country = it }
                        SingleFilter(if (kind == MediaKind.BOOK) "Автор" else "Режиссёр", facet("creator") { split(it.creators) }, creator, allLabel = "Все") { creator = it }
                        SingleFilter(
                            "Моя оценка", MediaCatalog.RATING_OPTIONS.map { (k, l) -> FilterOption(k, l, countIn("rating") { MediaCatalog.ratingMatches(k, it.myRating) }) },
                            rating, allLabel = "Любая",
                        ) { rating = it }
                        if (base.any { it.externalRating != null }) SingleFilter(
                            "Рейтинг", MediaCatalog.EXTERNAL_OPTIONS.map { (k, l) -> FilterOption(k, l, countIn("ext") { m -> (m.externalRating ?: 0.0) >= k.toDouble() }) },
                            ext, allLabel = "Любой",
                        ) { ext = it }
                        if (kind == MediaKind.MOVIE) SingleFilter(
                            "Длительность", MediaCatalog.LENGTH_OPTIONS.map { (k, l) -> FilterOption(k, l, countIn("len") { MediaCatalog.lengthMatches(k, it) }) },
                            len, allLabel = "Любая",
                        ) { len = it }
                        val tags = facet("tag") { split(it.tags) }
                        if (tags.isNotEmpty() || tag.isNotEmpty()) SingleFilter("Метки", tags, tag, allLabel = "Любые") { tag = it }
                    }
                    Gap(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconPillButton("tops/00", if (kind == MediaKind.BOOK) "Что почитать?" else "Что посмотреть?", Modifier.weight(1f), onLong = { randomSource = true }) {
                            // По умолчанию — всё, что в «Что посмотреть» (запланированные фильмы и сериалы).
                            // Своя папка с таким названием важнее статуса.
                            val folder = myLists.firstOrNull { it.name.trim().lowercase().removeSuffix("?") == (if (kind == MediaKind.BOOK) "что почитать" else "что посмотреть") }
                            val inFolder = folder?.let { f -> all.orEmpty().filter { m -> listItems.any { it.listId == f.id && it.mediaId == m.id } } }.orEmpty()
                            val pool = inFolder.ifEmpty { all.orEmpty().filter { it.status == MediaStatus.PLANNED && (if (kind == MediaKind.BOOK) it.kind == MediaKind.BOOK else it.kind != MediaKind.BOOK) } }
                            random = (if (inFolder.isNotEmpty()) "«${folder!!.name}»" else if (kind == MediaKind.BOOK) "«${MediaStatus.names(kind)[0]}»" else "«Что посмотреть»") to pool
                        }
                        IconPillButton("tops/01", "Статистика", Modifier.weight(1f)) { stats = true }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Найдено ${list.size} из ${base.size}", fontSize = 12.sp, color = extra.dim, modifier = Modifier.weight(1f))
                        if (active > 0) TextButton(onClick = {
                            status = ""; genre = ""; decade = ""; country = ""; creator = ""; rating = ""; ext = ""; len = ""; tag = ""; listKey = ""
                        }) { Text(btnLabel("Сбросить фильтры"), fontSize = 12.sp) }
                    }
                    if (selected.isEmpty() && list.isNotEmpty()) Text(
                        "Долгое нажатие на карточку — выбрать несколько: разложить по папкам, сменить статус, удалить.",
                        fontSize = 11.sp, color = extra.dim,
                    )
                    myLists.firstOrNull { it.id == listFilter }?.let { l ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("«${l.name}»", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { renameList = l }) { Text(btnLabel("Переименовать"), fontSize = 12.sp) }
                            TextButton(onClick = { deleteList = l }) { Text(btnLabel("Удалить"), fontSize = 12.sp, color = extra.danger) }
                        }
                    }
                }
            }
            if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Empty(
                    kindIcon(kind), if (base.isEmpty()) "Здесь пока пусто" else "Ничего не нашлось",
                    if (base.isEmpty()) "Найдите ${MediaKind.names[kind].lowercase()} в каталоге (Кинопоиск, Википедия, TVMaze, Google Книги, Open Library), импортируйте свои оценки с Кинопоиска или заполните карточку сами: постер, роли, режиссёр, ваше мнение."
                    else "Измените запрос или сбросьте фильтры.",
                )
            }
            val folderNames: (MediaItem) -> List<String> = { m -> listItems.filter { it.mediaId == m.id }.mapNotNull { li -> myLists.firstOrNull { it.id == li.listId }?.name } }
            val open: (MediaItem) -> Unit = { m -> if (selected.isNotEmpty()) selected = if (m.id in selected) selected - m.id else selected + m.id else nav.navigate(Routes.media(m.id, kind)) }
            val longPress: (MediaItem) -> Unit = { m -> selected = if (m.id in selected) selected - m.id else selected + m.id }
            com.dasein.poryadok.logic.MediaShelf.group(list, group, names, folderNames).forEach { (title, part) ->
                if (title.isNotEmpty()) item(key = "h:$title", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text("${part.size}", fontSize = 13.sp, color = extra.dim)
                    }
                }
                if (grid) items(part, key = { "$title/${it.id}" }) { m ->
                    val on = m.id in selected
                    Column(
                        gridMotion().clip(RoundedCornerShape(12.dp))
                            .then(if (on) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)) else Modifier)
                            .combinedClickable(onClick = { open(m) }, onLongClick = { longPress(m) }),
                    ) {
                        Box {
                            Poster(m, 200.dp, Modifier.fillMaxWidth())
                            if (m.favorite) Box(Modifier.padding(6.dp).align(Alignment.TopEnd)) { Glyph("habit/28", 16.dp) }
                            if (selected.isNotEmpty()) Box(Modifier.padding(4.dp).align(Alignment.TopStart)) {
                                com.dasein.poryadok.ui.common.Checkbox(on, { longPress(m) })
                            }
                        }
                        MediaCatalog.progressShare(m)?.takeIf { m.status == MediaStatus.IN_PROGRESS }?.let { com.dasein.poryadok.ui.common.Bar(it, MaterialTheme.colorScheme.primary, height = 3.dp) }
                        Text(m.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        Text(
                            listOfNotNull(m.year?.toString(), if (m.myRating > 0) "★ ${m.myRating}" else m.externalRating?.let { "%.1f".format(it) }, names.getOrNull(m.status)?.takeIf { m.status != MediaStatus.DONE }).joinToString(" · "),
                            fontSize = 11.sp, color = extra.dim, maxLines = 1,
                        )
                    }
                } else items(part, key = { "$title/${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { m ->
                    Row(gridMotion(), verticalAlignment = Alignment.CenterVertically) {
                        if (selected.isNotEmpty()) com.dasein.poryadok.ui.common.Checkbox(m.id in selected, { longPress(m) })
                        Box(Modifier.weight(1f)) { MediaRow(m, onLong = { longPress(m) }) { open(m) } }
                    }
                }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { HowTo("media") }
        }
    }
    if (stats) MediaStatsSheet(kind, base) { stats = false }
    random?.let { (src, pool) ->
        RandomPickDialog(kind, pool, source = src, onOpen = { random = null; nav.navigate(Routes.media(it.id, it.kind)) }) { random = null }
    }
    if (randomSource) {
        val everything = all.orEmpty()
        val video = kind != MediaKind.BOOK
        val sameKind = everything.filter { if (video) it.kind != MediaKind.BOOK else it.kind == MediaKind.BOOK }
        val sources = buildList {
            add((if (video) "Что посмотреть" else MediaStatus.names(kind)[0]) to sameKind.filter { it.status == MediaStatus.PLANNED })
            if (video) {
                add("Фильмы — ${MediaStatus.names(MediaKind.MOVIE)[0].lowercase()}" to everything.filter { it.kind == MediaKind.MOVIE && it.status == MediaStatus.PLANNED })
                add("Сериалы — ${MediaStatus.names(MediaKind.SERIES)[0].lowercase()}" to everything.filter { it.kind == MediaKind.SERIES && it.status == MediaStatus.PLANNED })
            }
            MediaStatus.names(kind).forEachIndexed { i, n -> if (i != MediaStatus.PLANNED) add(n to sameKind.filter { it.status == i }) }
            myLists.forEach { l -> add("Папка «${l.name}»" to sameKind.filter { m -> listItems.any { it.listId == l.id && it.mediaId == m.id } }) }
            com.dasein.poryadok.logic.MediaShelf.SMART.forEach { sm ->
                add(com.dasein.poryadok.data.CustomNames.get("smart_${sm.key}", sm.title) to sameKind.filter { sm.test(it, System.currentTimeMillis()) })
            }
            add("Сейчас на экране (с фильтрами)" to list)
            add("Вся коллекция" to sameKind)
        }
        com.dasein.poryadok.ui.common.AlertDialog(
            onDismissRequest = { randomSource = false },
            title = { Text(btnLabel("Откуда выбрать случайно?")) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    sources.forEach { (name, pool) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = pool.isNotEmpty()) { randomSource = false; random = "«$name»" to pool }.padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, Modifier.weight(1f), color = if (pool.isEmpty()) extra.dim else MaterialTheme.colorScheme.onSurface)
                            Text("${pool.size}", color = extra.dim, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { randomSource = false }) { Text(btnLabel("Закрыть")) } },
        )
    }
    if (import) ImportDialog(kind) { import = false }
    if (renameAll) RenameAllDialog(kind, myLists) { renameAll = false }
    if (bulk) BulkActionsDialog(
        kind, base.filter { it.id in selected }, myLists, listFilter,
        onNewFolder = { newList = true },
        onDone = { bulk = false; selected = emptySet() },
        onDismiss = { bulk = false },
    )
    if (newList) ListNameDialog("Новая папка", "", { newList = false }) { name, glyph ->
        newList = false
        io { val id = Graph.extra.upsertMediaList(MediaList(name = name, glyph = glyph, createdAt = System.currentTimeMillis())); listKey = "$id" }
    }
    renameList?.let { l ->
        ListNameDialog("Папка «${l.name}»", l.name, { renameList = null }, l.glyph, onDelete = { renameList = null; deleteList = l }) { name, glyph ->
            renameList = null
            io { Graph.extra.upsertMediaList(l.copy(name = name, glyph = glyph)) }
        }
    }
    deleteList?.let { l ->
        ConfirmDialog("Удалить папку «${l.name}»?", "Фильмы и книги останутся в коллекции, исчезнет только сама папка.", onDismiss = { deleteList = null }) {
            deleteList = null; listKey = ""
            io { Graph.extra.clearMediaList(l.id); Graph.extra.deleteMediaListRow(l.id) }
        }
    }
}

/** Название и иконка своего списка. */
@Composable
fun ListNameDialog(title: String, name0: String, onDismiss: () -> Unit, glyph0: String = "ui:folder", onDelete: (() -> Unit)? = null, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(name0) }
    var glyph by remember { mutableStateOf(glyph0.ifBlank { "ui:folder" }) }
    var pick by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { pick = true }.padding(4.dp)) { Glyph(glyph, 28.dp) }
                    HGap(10.dp)
                    Box(Modifier.weight(1f)) { TextInput(name, { name = it }, "Например: Новогодние, Посоветовали, Пересмотреть") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    listOf("Пересмотреть", "Посоветовали", "Новогодние", "С детьми", "Дорамы", "Аниме", "Лучшее за год", "Классика").forEach { t -> Pill(t, name == t) { name = t } }
                }
                if (onDelete != null) TextButton(onClick = onDelete) { Text(btnLabel("Удалить папку"), color = LocalExtra.current.danger) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), glyph) }, enabled = name.isNotBlank()) { Text(btnLabel("Сохранить")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) } },
    )
    if (pick) GlyphPickerDialog(glyph, { pick = false }) { glyph = it }
}

/** Импорт списка: по строке «Название (год)». Можно вставить список, скопированный с любого сайта. */
@Composable
private fun ImportDialog(kind: Int, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(MediaStatus.DONE) }
    val scope = rememberCoroutineScope()
    val lines = text.lines().mapNotNull { MediaParse.parseListLine(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(btnLabel("Импорт списка")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Вставьте список — по одному в строке, можно с годом: «Интерстеллар (2014)». Подойдёт список, скопированный с Кинопоиска, IMDb, LiveLib или заметки.", fontSize = 12.sp, color = LocalExtra.current.dim)
                Gap(6.dp)
                TextInput(text, { text = it }, "Список", singleLine = false, minLines = 6)
                Gap(6.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MediaStatus.names(kind).forEachIndexed { i, n -> Pill(n, status == i) { status = i } }
                }
                Text("Будет добавлено: ${lines.size}", fontSize = 12.sp, color = LocalExtra.current.dim, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val existing = Graph.extra.allMedia()
                    var n = 0
                    lines.forEach { (title, year) ->
                        if (existing.none { it.kind == kind && it.title.equals(title, true) && (year == null || it.year == year) }) {
                            Graph.extra.upsertMedia(MediaItem(kind = kind, title = title, year = year, status = status, createdAt = System.currentTimeMillis() - n))
                            n++
                        }
                    }
                    Toast.makeText(ctx, "Добавлено: $n. Откройте карточку, чтобы дополнить её из каталога.", Toast.LENGTH_LONG).show()
                    onDismiss()
                }
            }, enabled = lines.isNotEmpty()) { Text(btnLabel("Добавить")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) } },
    )
}

/** Поиск в открытых каталогах и на Кинопоиске. */
@Composable
fun MediaSearchScreen(nav: NavHostController, kind: Int, fillId: Long = 0) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    val settings by observe(null) { Graph.prefs.settings }
    val sources = MediaSearch.sourcesFor(kind)
    var source by rememberSaveable { mutableStateOf(MediaSource.ALL.name) }
    var q by rememberSaveable { mutableStateOf("") }
    var filter by remember { mutableStateOf(MediaDiscover.Filter()) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    /** true — показана подборка по фильтрам (без названия), false — поиск по названию. */
    var discovered by remember { mutableStateOf(false) }
    var queryYear by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<MediaHit>>(emptyList()) }
    val collection by observe(emptyList()) { Graph.extra.media() }
    val ownedIds = remember(collection) { collection.mapNotNull { it.externalId.ifBlank { null } }.toSet() }
    val ownedTitles = remember(collection) { collection.map { it.title.lowercase().trim() + "|" + (it.year ?: 0) }.toSet() }
    fun owned(h: MediaHit) = h.externalId in ownedIds || (h.title.lowercase().trim() + "|" + (h.year ?: 0)) in ownedTitles
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf<String?>(null) }
    val src = runCatching { MediaSource.valueOf(source) }.getOrDefault(MediaSource.ALL)
    fun run() {
        val canDiscover = filter.canDiscover && kind != MediaKind.BOOK
        if (q.isBlank() && !canDiscover) return
        busy = true; error = null; note = null; results = emptyList()
        scope.launch {
            if (q.isBlank()) {
                // Подборка без названия — только по фильтрам.
                queryYear = null
                val from = MediaSearch.discoverSource(src, filter)
                runCatching { MediaSearch.discover(from, kind, filter) }
                    .onSuccess { r ->
                        results = r; discovered = true
                        note = MediaDiscover.describe(filter, kind == MediaKind.SERIES) + " · ${from.title} · ${r.size}"
                        if (r.isEmpty()) error = "По этим фильтрам ничего не нашлось — ослабьте их (шире годы, другой жанр)"
                    }
                    .onFailure { error = it.message ?: "Нет соединения с интернетом" }
            } else {
                // «Дюна 2021» — ищем «Дюна» и оставляем фильмы 2021 года (если фильтр годов не задан).
                val (title, yq) = MediaParse.splitYear(q)
                queryYear = yq.takeIf { filter.yearFrom == null && filter.yearTo == null }
                runCatching { MediaSearch.search(src, kind, title) }
                    .onSuccess { all ->
                        results = all; discovered = false
                        if (all.isEmpty()) error = "Ничего не найдено — попробуйте другое написание или другой источник"
                    }
                    .onFailure { error = it.message ?: "Нет соединения с интернетом" }
            }
            busy = false
        }
    }
    // Что показать: подборку — как есть (только сортировка и «скрыть своё»), найденное по названию — через все фильтры.
    val shownFilter = queryYear?.let { y -> filter.copy(yearFrom = y, yearTo = y) } ?: filter
    val filtered = remember(results, shownFilter, discovered, ownedIds, ownedTitles) {
        if (discovered) MediaDiscover.Filtered(
            MediaDiscover.sort(results.filter { !(shownFilter.hideOwned && owned(it)) }, if (shownFilter.sort == MediaDiscover.Sort.TITLE) shownFilter.sort else MediaDiscover.Sort.RELEVANCE), 0,
        )
        else MediaDiscover.apply(results, shownFilter, ::owned).let { r ->
            // Год из запроса не нашёлся — показываем всё, как раньше.
            if (queryYear != null && r.hits.isEmpty()) MediaDiscover.apply(results, filter, ::owned) else r
        }
    }
    val facets = remember(results, discovered) { if (discovered) emptyList<Pair<String, Int>>() to emptyList() else MediaDiscover.facets(results) }
    Screen("Найти: ${MediaKind.names[kind].lowercase()}", onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.padding(pad).cardViewport(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sources.forEach { s -> Pill(s.title, s.name == source) { source = s.name; results = emptyList(); error = null } }
                }
                Gap(8.dp)
                if (src == MediaSource.ALL && kind != MediaKind.BOOK) {
                    Hint(
                        "where_all",
                        "«Везде» ищет сразу в Википедии, IMDb, iTunes" + (if (kind == MediaKind.SERIES) " и TVMaze" else "") +
                            (if (!settings?.kinopoiskToken.isNullOrBlank()) ", Кинопоиске" else "") + (if (!settings?.tmdbToken.isNullOrBlank()) ", TMDB" else "") +
                            ". Дорам и азиатских фильмов больше всего в TMDB и IMDb: в IMDb ищите по английскому названию («Crash Landing on You»). " +
                            "Аниме — на вкладке «Шикимори». Не нашлось нигде — «+» → «Заполнить карточку самому».",
                        title = "Где ищем",
                    )
                    Gap(8.dp)
                }
                if (src == MediaSource.TMDB && settings?.tmdbToken.isNullOrBlank()) {
                    var tmdb by rememberSaveable { mutableStateOf("") }
                    Tile {
                        Text(btnLabel("TMDB нужен бесплатный ключ"), fontWeight = FontWeight.SemiBold)
                        Hint(
                            "tmdb_token",
                            "Зарегистрируйтесь на themoviedb.org → Настройки → API → «Создать» (тип — личный). Скопируйте «Ключ API» или «Токен доступа» и вставьте сюда. " +
                                "В TMDB почти все дорамы — с русскими названиями, описаниями и постерами. Если сайт не открывается, может понадобиться VPN.",
                            title = "Где взять ключ TMDB",
                        )
                        Gap(6.dp)
                        TextInput(tmdb, { tmdb = it }, "Ключ API или токен")
                        Row {
                            TextButton(onClick = { io { Graph.prefs.update { it.copy(tmdbToken = tmdb.trim()) } } }, enabled = tmdb.isNotBlank()) { Text(btnLabel("Сохранить ключ")) }
                            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org/settings/api"))) } }) { Text(btnLabel("Открыть сайт")) }
                        }
                    }
                    Gap(8.dp)
                }
                if (src == MediaSource.KINOPOISK && settings?.kinopoiskToken.isNullOrBlank()) {
                    Tile {
                        Text(btnLabel("Кинопоиску нужен бесплатный личный токен"), fontWeight = FontWeight.SemiBold)
                        Hint("kp_token", "Получите его в Telegram у бота @kinopoiskdev_bot (сайт kinopoisk.dev) и вставьте сюда. Без токена фильмы и сериалы ищутся в Википедии.", title = "Где взять токен Кинопоиска")
                        Gap(6.dp)
                        TextInput(token, { token = it }, "Токен")
                        Row {
                            TextButton(onClick = { io { Graph.prefs.update { it.copy(kinopoiskToken = token.trim()) } } }, enabled = token.isNotBlank()) { Text(btnLabel("Сохранить токен")) }
                            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/kinopoiskdev_bot"))) } }) { Text(btnLabel("Открыть бота")) }
                        }
                    }
                    Gap(8.dp)
                }
                val canDiscover = filter.canDiscover && kind != MediaKind.BOOK
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        com.dasein.poryadok.ui.common.OrbitSearch(q, { q = it }, if (kind == MediaKind.BOOK) "Название или автор" else if (canDiscover) "Название — или пусто для подборки" else "Название, можно с годом")
                    }
                    HGap(6.dp)
                    Button(onClick = { run() }, enabled = !busy && (q.isNotBlank() || canDiscover)) { Text(if (q.isBlank() && canDiscover) "Подобрать" else "Найти") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Pill(if (filter.count > 0) "Фильтры · ${filter.count}" else "Фильтры", showFilters) { showFilters = !showFilters }
                    HGap(6.dp)
                    if (kind != MediaKind.BOOK) Text(
                        if (canDiscover && q.isBlank()) "Без названия — подборка по фильтрам" else "Страна, жанр, годы, режиссёр, актёр, рейтинг",
                        fontSize = 12.sp, color = extra.dim, modifier = Modifier.weight(1f),
                    )
                    if (filter.count > 0) TextButton(onClick = { filter = MediaDiscover.Filter() }) { Text(btnLabel("Сбросить"), fontSize = 12.sp) }
                }
                if (showFilters) {
                    Gap(6.dp)
                    MediaFilterPanel(kind, filter) { filter = it }
                    if (kind != MediaKind.BOOK) Text(
                        "Название не вводите — получите подборку: например, «Южная Корея + Мелодрама + 2015–2024» или «Режиссёр: Нолан». " +
                            "С ключом TMDB или Кинопоиска подборки точнее и с рейтингом; без ключа — из Википедии.",
                        fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                note?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                if (results.isNotEmpty() && !discovered) {
                    MediaFacets(facets.first, facets.second, filter) { filter = it }
                    val hidden = results.size - filtered.hits.size
                    if (hidden > 0) Text(
                        "Показано ${filtered.hits.size} из ${results.size}" + (if (filtered.unknown > 0) " · у ${filtered.unknown} в каталоге нет нужных данных" else "") +
                            (if (queryYear != null && filtered.hits.any { it.year == queryYear }) " · только $queryYear год" else ""),
                        fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (busy) Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                MotionMessage(error) { Text(it, color = extra.warn, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                Gap(6.dp)
            }
            items(filtered.hits, key = { it.externalId }) { h ->
                val mine = owned(h)
                Row(listMotion().fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    UrlImage(h.posterUrl, 64.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(h.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                h.year?.toString(), h.countries.takeIf { it.isNotBlank() }, h.creators.takeIf { it.isNotBlank() }, h.genres.takeIf { it.isNotBlank() },
                                h.rating?.let { "★ %.1f".format(it) }, h.source,
                            ).joinToString(" · "),
                            fontSize = 12.sp, color = extra.dim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (h.description.isNotBlank()) Text(h.description, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (mine) Text(btnLabel("✓ Уже в коллекции"), fontSize = 12.sp, color = extra.ok, fontWeight = FontWeight.Medium)
                        Row {
                            MediaStatus.names(kind).take(3).forEachIndexed { i, n ->
                                TextButton(onClick = {
                                    adding = h.externalId
                                    scope.launch {
                                        val id = MediaSearch.add(ctx, h, i)
                                        adding = null
                                        Toast.makeText(ctx, "Добавлено: ${h.title}", Toast.LENGTH_SHORT).show()
                                        if (fillId == 0L) nav.navigate(Routes.media(id, kind))
                                    }
                                }, enabled = adding == null) { Text(if (adding == h.externalId) "…" else n, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Карточка: всё можно заполнить и поправить самому. */
@Composable
fun MediaCardScreen(nav: NavHostController, id: Long, kind0: Int) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(id == 0L) }
    var m by remember { mutableStateOf(MediaItem(kind = kind0, title = "", createdAt = System.currentTimeMillis())) }
    LaunchedEffect(id) { if (id != 0L) { Graph.extra.mediaItemNow(id)?.let { m = it }; loaded = true } }
    var year by remember(loaded) { mutableStateOf(m.year?.toString() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var toTop by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    // Готовая карточка открывается для чтения; правка — кнопкой «Редактировать» или долгим нажатием на поле.
    var editing by remember { mutableStateOf(id == 0L) }
    val lists by observe(emptyList()) { Graph.extra.mediaLists() }
    val listItems by observe(emptyList()) { Graph.extra.mediaListItems() }
    val allMedia by observe(emptyList()) { Graph.extra.media() }
    var newList by remember { mutableStateOf(false) }
    val pickPoster = com.dasein.poryadok.ui.common.rememberImagePickerWithCrop(2f / 3f, "posters") { m = m.copy(poster = it) }
    var recrop by remember { mutableStateOf(false) }
    if (recrop) com.dasein.poryadok.ui.common.CropDialog(com.dasein.poryadok.ui.common.Crop.sourceFor(m.poster), 2f / 3f, "posters", onDismiss = { recrop = false }) {
        recrop = false; m = m.copy(poster = it)
    }
    val book = m.kind == MediaKind.BOOK
    fun save(back: Boolean = true) {
        if (m.title.isBlank()) { Toast.makeText(ctx, "Введите название", Toast.LENGTH_SHORT).show(); return }
        val item = m.copy(title = m.title.trim(), year = year.toIntOrNull())
        scope.launch {
            val newId = Graph.extra.upsertMedia(item)
            if (item.id == 0L) m = item.copy(id = newId)
            if (back) nav.popBackStack()
        }
    }
    Screen(
        if (id == 0L) "Новая карточка" else MediaKind.names[m.kind],
        onBack = { nav.popBackStack() },
        actions = {
            Box(if (loaded) Modifier.favoritePulse(m.favorite) else Modifier) {
                IconAction(if (m.favorite) "habit/28" else "ui:heart", "Любимое") { m = m.copy(favorite = !m.favorite) }
            }
            if (editing) IconAction("ui:check", "Сохранить") { if (m.id == 0L) save() else { save(back = false); editing = false } }
            else IconAction("ui:pencil", "Редактировать карточку") { editing = true }
        },
    ) { pad ->
        if (!loaded) { Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Screen }
        // В режиме чтения статус, оценка, прогресс и «любимое» сохраняются сразу.
        LaunchedEffect(m, editing) {
            if (!editing && m.id != 0L) { kotlinx.coroutines.delay(400); Graph.extra.upsertMedia(m) }
        }
        val toEdit: () -> Unit = { editing = true }
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Poster(m, 120.dp, if (editing) Modifier.clickable { pickPoster() } else Modifier.longEdit(toEdit))
                    if (editing) {
                        TextButton(onClick = { pickPoster() }) { Text(if (m.poster.isBlank()) "Загрузить постер" else "Заменить", fontSize = 12.sp) }
                        if (m.poster.isNotBlank()) TextButton(onClick = { recrop = true }) { Text(btnLabel("Кадр"), fontSize = 12.sp) }
                        if (m.poster.isNotBlank()) TextButton(onClick = { m = m.copy(poster = "") }) { Text(btnLabel("Убрать"), fontSize = 12.sp) }
                    }
                }
                HGap(12.dp)
                if (!editing) Column(Modifier.weight(1f).longEdit(toEdit)) {
                    Text(MediaKind.names[m.kind], fontSize = 12.sp, color = extra.dim)
                    Text(m.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                    if (m.originalTitle.isNotBlank()) Text(m.originalTitle, fontSize = 14.sp, color = extra.dim)
                    val meta = listOfNotNull(m.year?.toString(), m.countries.ifBlank { null }, m.length.ifBlank { null })
                    if (meta.isNotEmpty()) Text(meta.joinToString(" · "), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    if (m.genres.isNotBlank()) Text(m.genres, fontSize = 13.sp, color = extra.dim)
                    if (m.externalRating != null) Text("${m.source}: ★ %.1f".format(m.externalRating), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 4.dp))
                    Text("Удерживайте любое поле, чтобы изменить", fontSize = 11.sp, color = extra.dim, modifier = Modifier.padding(top = 8.dp))
                } else Column(Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MediaKind.names.forEachIndexed { i, n -> Pill(n, m.kind == i, glyph = kindIcon(i)) { m = m.copy(kind = i) } }
                    }
                    Gap(6.dp)
                    TextInput(m.title, { m = m.copy(title = it) }, "Название")
                    Gap(4.dp)
                    TextInput(m.originalTitle, { m = m.copy(originalTitle = it) }, "Оригинальное название")
                    Gap(4.dp)
                    TextInput(year, { year = it.filter(Char::isDigit).take(4) }, "Год")
                    if (m.externalRating != null) Text("${m.source}: ★ %.1f".format(m.externalRating), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (book && !editing) com.dasein.poryadok.ui.reader.MediaReadButton(nav, m)
            if (m.externalId.isBlank() && m.title.isNotBlank()) TextButton(onClick = { searching = true }) { Text(btnLabel("Дополнить из каталога…")) }

            SectionTitle("Моё")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MediaStatus.names(m.kind).forEachIndexed { i, n ->
                    Pill(n, m.status == i) {
                        // Дата начала и окончания ставятся сами, их можно поправить.
                        m = m.copy(
                            status = i,
                            startedDay = if (i == MediaStatus.IN_PROGRESS && m.startedDay == null) Dates.today() else m.startedDay,
                            finishedDay = if (i == MediaStatus.DONE && m.finishedDay == null) Dates.today() else m.finishedDay,
                        )
                    }
                }
            }
            Gap(8.dp)
            ProgressEditor(m) { m = it }
            Gap(8.dp)
            Text("Моя оценка${if (m.myRating > 0) ": ${m.myRating}/10" else ""}", fontSize = 13.sp, color = extra.dim)
            Stars10(m.myRating, 24) { m = m.copy(myRating = it) }
            Gap(8.dp)
            FieldButton(if (book) "Прочитано" else "Просмотрено", m.finishedDay?.let { Dates.full(it) } ?: "дата не указана", Modifier.fillMaxWidth(), glyph = "cal/06") { pickDate = true }
            Gap(8.dp)
            if (editing) {
                TextInput(m.review, { m = m.copy(review = it) }, "Моё мнение", singleLine = false, minLines = 3)
                Gap(4.dp)
                TextInput(m.tags, { m = m.copy(tags = it) }, "Мои метки через запятую: в кино, с семьёй, посоветовали")
            } else {
                ViewField("Моё мнение", m.review.ifBlank { "удерживайте, чтобы написать" }, toEdit)
                if (m.tags.isNotBlank()) ViewField("Метки", m.tags, toEdit)
            }

            SectionTitle(if (book) "О книге" else "О фильме")
            if (!editing) {
                ViewField(if (book) "Автор(ы)" else "Режиссёр(ы)", m.creators.ifBlank { "—" }, toEdit)
                ViewField(if (book) "Аннотация" else "Сюжет", m.description.ifBlank { "—" }, toEdit)
                if (m.cast.isNotBlank()) ViewField(if (book) "Персонажи и цитаты" else "В ролях", m.cast.lines().filter { it.isNotBlank() }.take(15).joinToString("\n"), toEdit)
            } else {
            TextInput(m.creators, { m = m.copy(creators = it) }, if (book) "Автор(ы)" else "Режиссёр(ы)")
            Gap(4.dp)
            TextInput(m.genres, { m = m.copy(genres = it) }, "Жанры")
            Gap(4.dp)
            Row {
                Box(Modifier.weight(1f)) { TextInput(m.countries, { m = m.copy(countries = it) }, if (book) "Издательство, страна" else "Страна") }
                HGap(6.dp)
                Box(Modifier.weight(1f)) { TextInput(m.length, { m = m.copy(length = it) }, if (book) "Страниц" else if (m.kind == MediaKind.SERIES) "Сезоны, серии" else "Длительность") }
            }
            Gap(4.dp)
            TextInput(m.description, { m = m.copy(description = it) }, if (book) "Аннотация" else "Сюжет", singleLine = false, minLines = 3)

            if (!book) {
                SectionTitle("В ролях")
                CastEditor(m.cast) { m = m.copy(cast = it) }
            } else {
                SectionTitle("Персонажи и цитаты")
                TextInput(m.cast, { m = m.copy(cast = it) }, "Персонажи, любимые цитаты", singleLine = false, minLines = 3)
            }
            }
            MediaFactsSection(m)
            if (m.url.isNotBlank()) TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(m.url))) } }) { Text("Открыть на ${m.source}") }

            SectionTitle("Папки")
            if (m.id == 0L) Text("Сохраните карточку, чтобы разложить её по папкам.", fontSize = 12.sp, color = extra.dim)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lists.filter { it.kind == -1 || it.kind == m.kind }.forEach { l ->
                    val on = listItems.any { it.listId == l.id && it.mediaId == m.id }
                    Pill(l.name, on, glyph = l.glyph.ifBlank { "ui:folder" }) {
                        io { if (on) Graph.extra.removeFromMediaList(l.id, m.id) else Graph.extra.addToMediaList(MediaListItem(l.id, m.id, addedAt = System.currentTimeMillis())) }
                    }
                }
                Pill("+ Новая папка", false) { newList = true }
            }

            if (m.id != 0L) {
                val similar = remember(m.id, allMedia) { MediaCatalog.similar(m, allMedia.filter { it.kind == m.kind }) }
                SimilarShelf(similar) { o -> save(back = false); nav.navigate(Routes.media(o.id, o.kind)) }
            }

            Gap(16.dp)
            if (editing) Button(onClick = { if (m.id == 0L) save() else { save(back = false); editing = false } }, Modifier.fillMaxWidth()) { Text(btnLabel("Сохранить")) }
            else OutlinedButton(onClick = { editing = true }, Modifier.fillMaxWidth()) {
                Text(when (m.kind) { MediaKind.BOOK -> "Редактировать карточку книги"; MediaKind.SERIES -> "Редактировать карточку сериала"; else -> "Редактировать карточку фильма" })
            }
            Row {
                OutlinedButton(onClick = { toTop = true }, Modifier.weight(1f), enabled = m.title.isNotBlank()) { Text(btnLabel("В топ")) }
                HGap(8.dp)
                if (m.id != 0L) OutlinedButton(onClick = { confirmDelete = true }, Modifier.weight(1f)) { Text(btnLabel("Удалить"), color = extra.danger) }
            }
            Gap(40.dp)
        }
    }
    if (pickDate) DatePickDialog(m.finishedDay ?: Dates.today(), { pickDate = false }, { d -> m = m.copy(finishedDay = d) })
    if (confirmDelete) ConfirmDialog("Удалить карточку?", "«${m.title}» исчезнет из коллекции.", onDismiss = { confirmDelete = false }) {
        io { Graph.extra.removeMediaFromLists(m.id); Graph.extra.deleteMedia(m) }; nav.popBackStack()
    }
    if (newList) ListNameDialog("Новая папка", "", { newList = false }) { name, glyph ->
        newList = false
        val mid = m.id
        io {
            val lid = Graph.extra.upsertMediaList(MediaList(name = name, glyph = glyph, createdAt = System.currentTimeMillis()))
            if (mid != 0L) Graph.extra.addToMediaList(MediaListItem(lid, mid, addedAt = System.currentTimeMillis()))
        }
    }
    if (toTop) AddToTopDialog(m) { toTop = false }
    if (searching) FillFromCatalogDialog(m, onDismiss = { searching = false }) { h ->
        scope.launch {
            val full = MediaSearch.details(h)
            val poster = if (m.poster.isBlank()) MediaSearch.downloadPoster(ctx, full.posterUrl).orEmpty() else m.poster
            m = m.copy(
                originalTitle = m.originalTitle.ifBlank { full.originalTitle }, poster = poster, posterUrl = full.posterUrl,
                description = m.description.ifBlank { full.description }, genres = m.genres.ifBlank { full.genres },
                creators = m.creators.ifBlank { full.creators }, cast = m.cast.ifBlank { full.cast }, countries = m.countries.ifBlank { full.countries },
                length = m.length.ifBlank { full.length }, source = full.source, externalId = full.externalId, externalRating = full.rating, url = full.url,
            )
            if (year.isBlank()) year = full.year?.toString() ?: ""
            searching = false
        }
    }
}

/** Актёры и роли построчно: «Имя — роль». */
@Composable
private fun CastEditor(cast: String, onChange: (String) -> Unit) {
    val rows = cast.lines().filter { it.isNotBlank() }
    val extra = LocalExtra.current
    rows.forEachIndexed { i, line ->
        val name = line.substringBefore(" — ").trim()
        val role = line.substringAfter(" — ", "").trim()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
            Box(Modifier.weight(1f)) { TextInput(name, { v -> onChange(rows.toMutableList().also { it[i] = if (role.isBlank()) v else "$v — $role" }.joinToString("\n")) }, "Актёр") }
            HGap(6.dp)
            Box(Modifier.weight(1f)) { TextInput(role, { v -> onChange(rows.toMutableList().also { it[i] = if (v.isBlank()) name else "$name — $v" }.joinToString("\n")) }, "Роль") }
            Text(btnLabel("✕"), Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChange(rows.toMutableList().also { it.removeAt(i) }.joinToString("\n")) }.padding(8.dp), color = extra.dim)
        }
    }
    TextButton(onClick = { onChange((rows + "Актёр").joinToString("\n")) }) { Text(btnLabel("+ Добавить роль")) }
}

@Composable
private fun AddToTopDialog(m: MediaItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val lists by observe(emptyList()) { Graph.dao.topLists() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(btnLabel("Добавить в топ")) },
        text = {
            Column {
                if (lists.isEmpty()) Text(btnLabel("Сначала создайте топ во вкладке «Топы»."), color = LocalExtra.current.dim)
                lists.forEach { l ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            io {
                                val count = Graph.dao.topItems().first().count { it.listId == l.id }
                                Graph.dao.upsertTopItem(TopItem(listId = l.id, title = m.title + (m.year?.let { " ($it)" } ?: ""), rating = m.myRating, note = m.review.take(200), sort = count))
                            }
                            Toast.makeText(ctx, "Добавлено в «${l.title}»", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Glyph(l.emoji, 20.dp); Text(btnLabel("  ") + l.title) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
    )
}

@Composable
private fun FillFromCatalogDialog(m: MediaItem, onDismiss: () -> Unit, onPick: (MediaHit) -> Unit) {
    val sources = MediaSearch.sourcesFor(m.kind)
    var results by remember { mutableStateOf<List<MediaHit>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(m.title) {
        for (s in sources) {
            val r = runCatching { MediaSearch.search(s, m.kind, m.title) }.getOrNull()
            if (!r.isNullOrEmpty()) { results = r.sortedByDescending { if (m.year != null && it.year == m.year) 1 else 0 }; return@LaunchedEffect }
        }
        results = emptyList(); error = "Не нашлось в каталогах"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Найдено: ${m.title}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (results == null) CircularProgressIndicator()
                MotionMessage(error) { Text(it) }
                results.orEmpty().take(10).forEach { h ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(h) }.padding(6.dp)) {
                        UrlImage(h.posterUrl, 40.dp)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(h.year?.toString(), h.creators.takeIf { it.isNotBlank() }, h.source).joinToString(" · "), fontSize = 11.sp, color = LocalExtra.current.dim)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
    )
}


/** Долгое нажатие на поле карточки — перейти к правке. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.longEdit(onLong: () -> Unit): Modifier = this.combinedClickable(onClick = {}, onLongClick = onLong)

/** Поле карточки в режиме чтения: подпись и значение; удержание — правка. */
@Composable
private fun ViewField(label: String, value: String, onLong: () -> Unit) {
    val extra = LocalExtra.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).longEdit(onLong).padding(vertical = 4.dp)) {
        Text(label, fontSize = 12.sp, color = extra.dim)
        Text(value, fontSize = 15.sp, lineHeight = 21.sp)
    }
}
