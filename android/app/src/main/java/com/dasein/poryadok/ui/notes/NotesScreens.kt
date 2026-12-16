@file:OptIn(ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.notes

import com.dasein.poryadok.ui.common.Reveal
import com.dasein.poryadok.ui.common.gridMotion
import com.dasein.poryadok.ui.common.cardViewport
import androidx.activity.compose.BackHandler
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import com.dasein.poryadok.ui.common.GlyphRow
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.IconAction
import com.dasein.poryadok.ui.common.Ic
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.FloatingActionButton
import com.dasein.poryadok.ui.common.Icon
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedTextField
import androidx.compose.material3.Surface
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Note
import com.dasein.poryadok.data.TopItem
import com.dasein.poryadok.data.TopList
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.plural
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.CheckDot
import com.dasein.poryadok.ui.common.ConfirmDialog
import com.dasein.poryadok.ui.common.EmojiPicker
import com.dasein.poryadok.ui.common.Empty
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette
import kotlinx.coroutines.flow.first

@Composable
private fun noteColor(i: Int): Color {
    val list = if (LocalExtra.current.dark) Palette.notes else Palette.notesLight
    val c = list.getOrElse(i) { Color.Transparent }
    return if (c == Color.Transparent) LocalExtra.current.card else c
}

/** Чек-лист хранится в тексте строками «[ ] пункт» / «[x] пункт». */
private fun parseChecklist(body: String): List<Pair<Boolean, String>> =
    body.lines().filter { it.isNotBlank() }.map { l ->
        when {
            l.startsWith("[x] ") || l.startsWith("[X] ") -> true to l.drop(4)
            l.startsWith("[ ] ") -> false to l.drop(4)
            else -> false to l
        }
    }

private fun formatChecklist(items: List<Pair<Boolean, String>>) = items.joinToString("\n") { (d, t) -> (if (d) "[x] " else "[ ] ") + t }

@Composable
fun NotesScreen(nav: NavHostController) {
    val notes by observe(emptyList()) { Graph.dao.notes() }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val extra = LocalExtra.current
    val shown = notes.filter { !it.archived && (query.isBlank() || (it.title + " " + it.body).contains(query, ignoreCase = true)) }
    Screen(
        title = "Заметки",
        onBack = { nav.popBackStack() },
        actions = { IconAction(Ic.search, "Поиск") { searching = !searching; if (!searching) query = "" } },
        fab = {
            FloatingActionButton(elevation = com.dasein.poryadok.ui.common.fabElevation(), onClick = { nav.navigate(Routes.note(0)) }, containerColor = com.dasein.poryadok.ui.common.fabColor()) {
                Icon(Icons.Default.Add, "Новая заметка")
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Reveal(searching) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, placeholder = { Text(btnLabel("Искать в заметках…")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), shape = RoundedCornerShape(14.dp),
                )
            }
            if (shown.isEmpty()) Empty(Ic.notebook, if (query.isBlank()) "Заметок нет" else "Ничего не нашлось", "Мысли, списки покупок, идеи — всё сюда.")
            else LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp,
            ) {
                val pinned = shown.filter { it.pinned }
                if (pinned.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                    Text(btnLabel("ЗАКРЕПЛЁННЫЕ"), fontSize = 11.sp, color = extra.dim, modifier = Modifier.padding(4.dp))
                }
                items(pinned, key = { it.id }) { n -> NoteCard(n, gridMotion()) { nav.navigate(Routes.note(n.id)) } }
                if (pinned.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                    Text(btnLabel("ОСТАЛЬНЫЕ"), fontSize = 11.sp, color = extra.dim, modifier = Modifier.padding(4.dp))
                }
                items(shown.filter { !it.pinned }, key = { it.id }) { n -> NoteCard(n, gridMotion()) { nav.navigate(Routes.note(n.id)) } }
            }
        }
    }
}

@Composable
private fun NoteCard(n: Note, modifier: Modifier, onClick: () -> Unit) {
    val extra = LocalExtra.current
    Surface(
        onClick = onClick, shape = RoundedCornerShape(16.dp), color = noteColor(n.color),
        modifier = modifier.border(1.dp, extra.line, RoundedCornerShape(16.dp)),
    ) {
        Column(Modifier.padding(12.dp)) {
            if (n.title.isNotBlank()) Text(n.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (n.checklist) {
                val items = parseChecklist(n.body)
                items.take(6).forEach { (d, t) ->
                    Text(
                        (if (d) "☑ " else "☐ ") + t, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (d) TextDecoration.LineThrough else null, color = if (d) extra.dim else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (items.size > 6) Text("…ещё ${items.size - 6}", fontSize = 12.sp, color = extra.dim)
            } else if (n.body.isNotBlank()) Text(n.body, fontSize = 13.sp, maxLines = 8, overflow = TextOverflow.Ellipsis, color = extra.dim)
            Text(Dates.label(Dates.dayOf(n.updatedAt)), fontSize = 10.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
fun NoteEditScreen(nav: NavHostController, id: Long) {
    val extra = LocalExtra.current
    val ctx = LocalContext.current
    var n by remember { mutableStateOf(Note(updatedAt = System.currentTimeMillis())) }
    var loaded by remember { mutableStateOf(id == 0L) }
    var original by remember { mutableStateOf<Note?>(null) }
    var newItem by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != 0L) {
            Graph.dao.notes().first().firstOrNull { it.id == id }?.let { n = it; original = it }
            loaded = true
        }
    }
    fun save() {
        val changed = original == null || original != n
        if (loaded && (n.title.isNotBlank() || n.body.isNotBlank()) && changed) {
            val cur = n.copy(updatedAt = System.currentTimeMillis())
            io { Graph.dao.upsertNote(cur) }
        }
        nav.popBackStack()
    }
    BackHandler { save() }
    Screen(
        title = "",
        onBack = { save() },
        actions = {
            IconButton(onClick = { n = n.copy(pinned = !n.pinned) }) {
                Icon(Icons.Default.PushPin, "Закрепить", tint = if (n.pinned) MaterialTheme.colorScheme.primary else extra.dim)
            }
            IconButton(onClick = {
                n = if (n.checklist) n.copy(checklist = false, body = parseChecklist(n.body).joinToString("\n") { it.second })
                else n.copy(checklist = true, body = formatChecklist(n.body.lines().filter { it.isNotBlank() }.map { false to it }))
            }) { Icon(Icons.Default.Checklist, "Чек-лист", tint = if (n.checklist) MaterialTheme.colorScheme.primary else extra.dim) }
            IconButton(onClick = {
                val text = listOf(n.title, n.body.replace("[x] ", "✔ ").replace("[ ] ", "• ")).filter { it.isNotBlank() }.joinToString("\n\n")
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                ctx.startActivity(android.content.Intent.createChooser(send, "Поделиться заметкой"))
            }) { Icon(Icons.Default.Share, "Поделиться") }
            if (id != 0L) IconAction(Ic.trash, "Удалить") { confirm = true }
        },
    ) { pad ->
        val fieldColors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        )
        Column(
            Modifier.padding(pad).fillMaxSize().background(noteColor(n.color)).imePadding().verticalScroll(rememberScrollState())
        ) {
            TextField(
                n.title, { n = n.copy(title = it) }, placeholder = { Text(btnLabel("Заголовок")) },
                textStyle = MaterialTheme.typography.titleLarge, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            )
            if (n.checklist) {
                val items = parseChecklist(n.body)
                items.forEachIndexed { i, (done, text) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckDot(done, extra.ok, onClick = {
                            n = n.copy(body = formatChecklist(items.mapIndexed { j, p -> if (j == i) (!p.first to p.second) else p }))
                        }, size = 22.dp)
                        Text(
                            text, Modifier.weight(1f).padding(start = 10.dp),
                            textDecoration = if (done) TextDecoration.LineThrough else null, color = if (done) extra.dim else MaterialTheme.colorScheme.onSurface,
                        )
                        IconButton(onClick = { n = n.copy(body = formatChecklist(items.filterIndexed { j, _ -> j != i })) }) {
                            Icon(Icons.Default.Close, null, tint = extra.dim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                fun add() {
                    if (newItem.isNotBlank()) {
                        n = n.copy(body = formatChecklist(items + (false to newItem.trim())))
                        newItem = ""
                    }
                }
                TextField(
                    newItem, { newItem = it }, placeholder = { Text(btnLabel("+ Пункт")) }, singleLine = true, colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (items.any { it.first }) TextButton(onClick = { n = n.copy(body = formatChecklist(items.filter { !it.first })) }, modifier = Modifier.padding(start = 4.dp)) {
                    Text(btnLabel("Убрать отмеченные"))
                }
            } else {
                TextField(
                    n.body, { n = n.copy(body = it) }, placeholder = { Text(btnLabel("Заметка…")) },
                    colors = fieldColors, modifier = Modifier.fillMaxWidth(), minLines = 12,
                )
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Palette.notes.indices.forEach { i ->
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(noteColor(i))
                            .border(if (n.color == i) 2.dp else 1.dp, if (n.color == i) MaterialTheme.colorScheme.primary else extra.line, CircleShape)
                            .clickable { n = n.copy(color = i) }
                    )
                }
            }
        }
    }
    if (confirm) ConfirmDialog("Удалить заметку?", "", onDismiss = { confirm = false }) {
        val cur = n
        io { Graph.dao.deleteNote(cur) }
        nav.popBackStack()
    }
}

/* ---------- топы ---------- */

val TOP_IDEAS = listOf(
    "habit/01" to "Топ фильмов", "habit/11" to "Топ книг", "habit/14" to "Любимые песни", "fest/29" to "Лучшие рестораны",
    "cal/35" to "Места, где хочу побывать", "habit/03" to "Сериалы", "habit/20" to "Игры", "fest/01" to "Список желаний",
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TopsScreen(nav: NavHostController, embedded: Boolean = false) {
    val lists by observe(emptyList()) { Graph.dao.topLists() }
    val allItems by observe(emptyList()) { Graph.dao.topItems() }
    var create by remember { mutableStateOf(false) }
    val extra = LocalExtra.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val media by observe(emptyList()) { Graph.extra.media() }
    // «Что посмотреть» обновляется сам из фильмов и сериалов со статусом «Хочу посмотреть».
    androidx.compose.runtime.LaunchedEffect(media.map { it.id to it.status }) { runCatching { com.dasein.poryadok.data.WatchTop.sync(ctx) } }
    val links = remember(allItems) { com.dasein.poryadok.data.TopLinks.all(ctx) }
    val mediaById = remember(media) { media.associateBy { it.id } }
    Screen(
        title = "Мои топы",
        onBack = if (embedded) null else ({ nav.popBackStack() }),
        fab = { FloatingActionButton(elevation = com.dasein.poryadok.ui.common.fabElevation(), onClick = { create = true }, containerColor = com.dasein.poryadok.ui.common.fabColor()) { Icon(Icons.Default.Add, "Новый топ") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).cardViewport(), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (lists.isEmpty()) item {
                Empty(Ic.trophy, "Ваши рейтинги", "Фильмы, книги, места, желания — соберите свои топы и расставьте места.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TOP_IDEAS.forEach { (e, t) -> Pill(t, false, glyph = e) { io { Graph.dao.upsertTopList(TopList(title = t, emoji = e, sort = lists.size)) } } }
                }
            }
            items(lists, key = { it.id }) { l ->
                val mine = allItems.filter { it.listId == l.id }
                Tile(Modifier.padding(bottom = 10.dp), onClick = { nav.navigate(Routes.top(l.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(l.emoji, 30.dp)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(l.title, style = MaterialTheme.typography.titleMedium)
                            if (l.id == com.dasein.poryadok.data.WatchTop.listId(ctx)) Text("обновляется сам из «${com.dasein.poryadok.data.MediaStatus.names(0)[0]}»", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Text(
                                "${mine.size} ${plural(mine.size, "пункт", "пункта", "пунктов")}" +
                                    (mine.firstOrNull()?.let { " · №1 ${it.title}" } ?: ""),
                                fontSize = 12.sp, color = extra.dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    TopPosters(mine.mapNotNull { links[it.id]?.let { id -> mediaById[id] } })
                }
            }
            item { ReadyTops(nav, media, lists) }
            if (lists.isNotEmpty()) item {
                Text(btnLabel("Новый топ по идее"), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    TOP_IDEAS.filter { (_, t) -> lists.none { it.title == t } }.forEach { (e, t) ->
                        Pill(t, false, glyph = e) { io { Graph.dao.upsertTopList(TopList(title = t, emoji = e, sort = lists.size)) } }
                    }
                }
            }
            item { HowTo("tops") }
        }
    }
    if (create) TopListDialog(TopList(title = "", sort = lists.size)) { create = false }
}

@Composable
private fun TopListDialog(l: TopList, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(l.title) }
    var emoji by remember { mutableStateOf(l.emoji) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (l.id == 0L) "Новый топ" else "Топ") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextInput(title, { title = it }, "Название")
                Gap(8.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlyphRow(listOf("ui:trophy", "habit/01", "habit/11", "habit/14", "fest/29", "cal/35", "habit/03", "habit/20", "fest/01", "habit/22", "habit/28", "habit/27", "books/12", "habit/08"), emoji) { emoji = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isNotBlank()) io { Graph.dao.upsertTopList(l.copy(title = title.trim(), emoji = emoji)) }
                onDismiss()
            }) { Text(btnLabel("Сохранить")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) } },
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TopScreen(nav: NavHostController, id: Long) {
    val extra = LocalExtra.current
    val lists by observe(emptyList()) { Graph.dao.topLists() }
    val all by observe(emptyList()) { Graph.dao.topItems() }
    val l = lists.firstOrNull { it.id == id } ?: return
    val entries = all.filter { it.listId == id }
    var newText by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<TopItem?>(null) }
    var editList by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val isWatch = id == com.dasein.poryadok.data.WatchTop.listId(ctx)
    val media by observe(emptyList()) { Graph.extra.media() }
    val links = remember(all) { com.dasein.poryadok.data.TopLinks.all(ctx) }
    fun linked(item: TopItem) = links[item.id]?.let { x -> media.firstOrNull { it.id == x } }
    var rankMode by remember { mutableStateOf(false) }
    var fromCollection by remember { mutableStateOf(false) }
    var randomPick by remember { mutableStateOf<TopItem?>(null) }
    fun moveTo(item: TopItem, place: Int) {
        val m = entries.filter { it.id != item.id }.toMutableList()
        m.add((place - 1).coerceIn(0, m.size), item)
        io { Graph.dao.upsertTopItems(m.mapIndexed { k, e -> e.copy(sort = k) }) }
    }
    fun share() {
        val text = l.title + "\n" + entries.mapIndexed { i, e -> "${i + 1}. ${e.title}" + (if (e.rating > 0) " — ${e.rating}/10" else "") + (e.note.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") }.joinToString("\n")
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
        runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Поделиться топом")) }
    }
    fun move(i: Int, d: Int) {
        val j = i + d
        if (j !in entries.indices) return
        val m = entries.toMutableList()
        val tmp = m[i]; m[i] = m[j]; m[j] = tmp
        io { Graph.dao.upsertTopItems(m.mapIndexed { k, e -> e.copy(sort = k) }) }
    }
    fun add() {
        if (newText.isBlank()) return
        val t = newText.trim(); newText = ""
        if (entries.any { it.title.equals(t, ignoreCase = true) }) {
            android.widget.Toast.makeText(ctx, "«$t» уже есть в топе", android.widget.Toast.LENGTH_SHORT).show(); return
        }
        io { Graph.dao.upsertTopItem(TopItem(listId = id, title = t, sort = entries.size)) }
    }
    Screen(
        title = l.title,
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { editList = true }) { Icon(Icons.Default.Checklist, "Переименовать") }
            IconAction(Ic.trash, "Удалить") { confirm = true }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).imePadding().cardViewport(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                OutlinedTextField(
                    newText, { newText = it }, placeholder = { Text(btnLabel("Добавить в топ…")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
                    trailingIcon = { IconButton(onClick = { add() }) { Icon(Icons.Default.Add, "Добавить") } },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                    if (media.isNotEmpty()) Pill("+ Из коллекции", false, glyph = "books/12") { fromCollection = true }
                    if (entries.size >= 2) Pill("Что лучше?", false, glyph = "tops/01") { rankMode = true }
                    if (entries.size >= 2) Pill("Случайный", false, glyph = "tops/00") { randomPick = entries.random() }
                    if (entries.isNotEmpty()) Pill("Поделиться", false) { share() }
                }
            }
            if (isWatch) item {
                Text(
                    "Сюда сами попадают фильмы и сериалы со статусом «${com.dasein.poryadok.data.MediaStatus.names(0)[0]}». Расставьте их по порядку стрелками; " +
                        "просмотренные уходят из топа автоматически. Нажатие открывает карточку фильма.",
                    fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            if (entries.isEmpty()) item { Text(if (isWatch) "В «${com.dasein.poryadok.data.MediaStatus.names(0)[0]}» пока ничего нет." else "Пока пусто — добавьте первый пункт.", color = extra.dim) }
            items(entries.size, key = { entries[it].id }) { i ->
                val item = entries[i]
                val medal = when (i) { 0 -> Color(0xFFC79246); 1 -> Color(0xFFA7A9AC); 2 -> Color(0xFFB07A4F); else -> null }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(extra.card)
                        .combinedClickable(
                            onClick = {
                                val m = linked(item)
                                if (m != null) nav.navigate(Routes.media(m.id, m.kind)) else edit = item
                            },
                            onLongClick = { edit = item },
                        ).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(width = 34.dp, height = 28.dp), contentAlignment = Alignment.CenterStart) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(medal ?: Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${i + 1}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (medal != null) Color(0xFF1B1812) else MaterialTheme.colorScheme.primary)
                        }
                    }
                    linked(item)?.let { m -> com.dasein.poryadok.ui.media.Poster(m, 34.dp); HGapSmall() }
                    Column(Modifier.weight(1f)) {
                        Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val sub = listOfNotNull(if (item.rating > 0) "★ ${item.rating}/10" else null, item.note.takeIf { n -> n.isNotBlank() }).joinToString(" · ")
                        if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = extra.dim, maxLines = 1)
                    }
                    IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Default.ArrowUpward, "Выше", Modifier.size(18.dp)) }
                    IconButton(onClick = { move(i, 1) }, enabled = i < entries.size - 1) { Icon(Icons.Default.ArrowDownward, "Ниже", Modifier.size(18.dp)) }
                }
            }
            if (entries.count { it.rating > 0 } >= 2) item {
                TextButton(onClick = {
                    io { Graph.dao.upsertTopItems(entries.sortedByDescending { it.rating }.mapIndexed { k, e -> e.copy(sort = k) }) }
                }) { Text(btnLabel("Упорядочить по оценке")) }
            }
        }
    }
    if (rankMode) TopRankDialog(entries, { linked(it) }, onDone = { r ->
        io { Graph.dao.upsertTopItems(r.mapIndexed { k, e -> e.copy(sort = k) }) }; rankMode = false
    }) { rankMode = false }
    if (fromCollection) AddFromCollectionDialog(id, media, entries.mapNotNull { links[it.id] }.toSet()) { fromCollection = false }
    randomPick?.let { r ->
        val m = linked(r)
        AlertDialog(
            onDismissRequest = { randomPick = null },
            title = { Text(btnLabel("Случайный выбор")) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    m?.let { com.dasein.poryadok.ui.media.Poster(it, 70.dp); HGapSmall() }
                    Column {
                        Text("№${entries.indexOf(r) + 1} · ${r.title}", fontWeight = FontWeight.SemiBold)
                        if (r.note.isNotBlank()) Text(r.note, fontSize = 12.sp, color = extra.dim)
                    }
                }
            },
            confirmButton = {
                com.dasein.poryadok.ui.common.ButtonsRow {
                    TextButton(onClick = { randomPick = (entries - r).randomOrNull() ?: r }) { Text(btnLabel("Другой")) }
                    if (m != null) TextButton(onClick = { randomPick = null; nav.navigate(Routes.media(m.id, m.kind)) }) { Text(btnLabel("Открыть")) }
                }
            },
            dismissButton = { TextButton(onClick = { randomPick = null }) { Text(btnLabel("Закрыть")) } },
        )
    }
    edit?.let { it0 ->
        var place by remember(it0) { mutableStateOf("${entries.indexOf(it0) + 1}") }
        var title by remember(it0) { mutableStateOf(it0.title) }
        var note by remember(it0) { mutableStateOf(it0.note) }
        var rating by remember(it0) { mutableStateOf(it0.rating) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(btnLabel("Пункт")) },
            text = {
                Column {
                    TextInput(title, { title = it }, "Название")
                    Gap(8.dp)
                    TextInput(note, { note = it }, "Комментарий")
                    Gap(8.dp)
                    Text("Оценка: ${if (rating > 0) "$rating/10" else "нет"}")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..10).forEach { r -> Pill("$r", rating == r) { rating = if (rating == r) 0 else r } }
                    }
                    Gap(8.dp)
                    com.dasein.poryadok.ui.common.NumberField(place, { place = it.filter { c -> c.isDigit() }.take(4) }, "Место в топе (1–${entries.size})", decimal = false)
                    linked(it0)?.let { m -> TextButton(onClick = { edit = null; nav.navigate(Routes.media(m.id, m.kind)) }) { Text("Открыть карточку «${m.title}»") } }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val updated = it0.copy(title = title.trim(), note = note, rating = rating)
                    io { Graph.dao.upsertTopItem(updated) }
                    val p = place.toIntOrNull()
                    if (p != null && p != entries.indexOf(it0) + 1) moveTo(updated, p)
                    edit = null
                }) { Text(btnLabel("Сохранить")) }
            },
            dismissButton = {
                com.dasein.poryadok.ui.common.ButtonsRow {
                    TextButton(onClick = { io { Graph.dao.deleteTopItem(it0) }; edit = null }) { Text(btnLabel("Удалить"), color = extra.danger) }
                    TextButton(onClick = { edit = null }) { Text(btnLabel("Отмена")) }
                }
            },
        )
    }
    if (editList) TopListDialog(l) { editList = false }
    if (confirm) ConfirmDialog("Удалить топ «${l.title}»?", "Все пункты тоже удалятся.", onDismiss = { confirm = false }) {
        com.dasein.poryadok.data.WatchTop.onDeleted(ctx, l.id)
        io { Graph.dao.deleteTopItemsOf(l.id); Graph.dao.deleteTopList(l) }
        nav.popBackStack()
    }
}

@Composable
private fun HGapSmall() = androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
