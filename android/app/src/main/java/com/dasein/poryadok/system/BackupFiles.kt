package com.dasein.poryadok.system

import android.content.Context
import android.net.Uri
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BackupData
import com.dasein.poryadok.data.BackupSection
import com.dasein.poryadok.data.Settings
import com.dasein.poryadok.data.exportData
import com.dasein.poryadok.data.exportExtra
import com.dasein.poryadok.data.importData
import com.dasein.poryadok.data.importExtra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Что лежит в копии: для экрана загрузки, чтобы показать разделы с числом записей и файлов. */
@Serializable
data class BackupManifest(
    val format: Int = 2,
    val createdAt: Long = 0,
    val app: String = "",
    val sections: List<String> = emptyList(),
    val records: Map<String, Int> = emptyMap(),
    val files: Map<String, Int> = emptyMap(),
    val bytes: Long = 0,
)

/** Настройки приложения, вид виджета и состояние экранов. */
@Serializable
data class BackupPrefs(
    val settings: Settings? = null,
    val widget: Map<String, String> = emptyMap(),
    val ui: Map<String, String> = emptyMap(),
    /** Остальные настройки: ИИ (модель и ключи), цель чтения, факты из сети, город погоды. */
    val other: Map<String, Map<String, String>> = emptyMap(),
)

/**
 * Резервная копия — zip-архив:
 *  - manifest.json — какие разделы внутри;
 *  - data.json — записи выбранных разделов;
 *  - prefs.json — настройки, виджет, состояние экранов (раздел «Настройки»);
 *  - папки с файлами: фото, видео и GIF заметок, рецептов, гардероба, постеры, свои иконки.
 * Старые копии (только data.json) загружаются как раньше.
 */
object BackupFiles {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    /** Безопасные пути внутри архива: «папка/файл», без «..». */
    private val SAFE_ENTRY = Regex("^[a-z_]+(/[\\p{L}\\p{N}_. ()+\\-]+){1,4}$")
    /** Служебные папки и кэш, который сам загрузится заново (новости на месяц). */
    private val SKIP_DIRS = setOf("datastore", "profileInstalled", "offline")
    /** Дополнительные настройки, которые тоже переносятся (кроме widget и ui_state). */
    private val OTHER_PREFS = listOf("ai", "reading", "talk_online", "weather", "fin_accounts", "training_gear", "training_setup", "weight_goal", "recipe_translate", "fin_check")

    private fun safe(name: String) = SAFE_ENTRY.matches(name) && name.split('/').none { it == ".." || it == "." || it.isBlank() }
    private val SHARED = listOf("widget", "ui_state")

    /** Папки с файлами пользователя и их файлы (вместе с одной вложенной папкой, например recipes/video). */
    private fun userDirs(ctx: Context): Map<String, List<File>> =
        ctx.filesDir.listFiles().orEmpty().filter { it.isDirectory && it.name !in SKIP_DIRS && !it.name.startsWith(".") }
            .associate { d -> d.name to d.walkTopDown().maxDepth(4).filter { it.isFile && safe(d.name + "/" + it.relativeTo(d).invariantSeparatorsPath) }.toList() }

    /** Сколько записей и файлов в каждом разделе сейчас на телефоне. */
    suspend fun localSummary(ctx: Context): Map<BackupSection, Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val full = Graph.db.exportData(System.currentTimeMillis()).copy(extra = Graph.extraDb.exportExtra())
        val files = userDirs(ctx).entries.groupBy({ BackupSection.forDir(it.key) }, { it.value.size })
        BackupSection.entries.associateWith { it.count(full) to (files[it]?.sum() ?: 0) }
    }

    private fun sharedToMap(ctx: Context, name: String): Map<String, String> =
        ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
            when (v) {
                is String -> k to "s:$v"
                is Boolean -> k to "b:$v"
                is Int -> k to "i:$v"
                is Long -> k to "l:$v"
                is Float -> k to "f:$v"
                else -> null
            }
        }.toMap()

    private fun mapToShared(ctx: Context, name: String, m: Map<String, String>) {
        val e = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
        m.forEach { (k, v) ->
            val body = v.drop(2)
            when (v.take(2)) {
                "s:" -> e.putString(k, UiProfile.fixPaths(ctx, body))
                "b:" -> e.putBoolean(k, body.toBoolean())
                "i:" -> body.toIntOrNull()?.let { e.putInt(k, it) }
                "l:" -> body.toLongOrNull()?.let { e.putLong(k, it) }
                "f:" -> body.toFloatOrNull()?.let { e.putFloat(k, it) }
            }
        }
        e.apply()
    }

    /** Сохраняет копию выбранных разделов (по умолчанию — всех). Возвращает число файлов. */
    suspend fun export(ctx: Context, uri: Uri, sections: Set<BackupSection> = BackupSection.entries.toSet()): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val full = Graph.db.exportData(now).copy(extra = Graph.extraDb.exportExtra())
            val data = BackupSection.only(full, sections)
            val dirs = userDirs(ctx).filterKeys { BackupSection.forDir(it) in sections }
            var files = 0
            var bytes = 0L
            val out = ctx.contentResolver.openOutputStream(uri) ?: error("Не удалось открыть файл")
            ZipOutputStream(out.buffered()).use { zip ->
                val manifest = BackupManifest(
                    createdAt = now, app = appVersion(ctx), sections = sections.map { it.name },
                    records = sections.associate { it.name to it.count(data) },
                    files = dirs.entries.groupBy({ BackupSection.forDir(it.key).name }, { it.value.size }).mapValues { it.value.sum() },
                    bytes = dirs.values.flatten().sumOf { it.length() },
                )
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray())
                zip.closeEntry()
                if (BackupSection.SETTINGS in sections) {
                    val prefs = BackupPrefs(Graph.prefs.now(), sharedToMap(ctx, "widget"), sharedToMap(ctx, "ui_state"), OTHER_PREFS.associateWith { sharedToMap(ctx, it) })
                    zip.putNextEntry(ZipEntry("prefs.json"))
                    zip.write(json.encodeToString(BackupPrefs.serializer(), prefs).toByteArray())
                    zip.closeEntry()
                }
                dirs.forEach { (dir, list) ->
                    list.forEach { f ->
                        zip.putNextEntry(ZipEntry("$dir/${f.relativeTo(File(ctx.filesDir, dir)).invariantSeparatorsPath}"))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        files++; bytes += f.length()
                    }
                }
            }
            UiStateBackup.markDone(ctx, now)
            files
        }
    }

    /** Читает только описание копии: какие разделы, сколько записей и файлов. */
    suspend fun inspect(ctx: Context, uri: Uri): Result<BackupManifest> = withContext(Dispatchers.IO) {
        runCatching {
            var manifest: BackupManifest? = null
            var legacy: BackupData? = null
            val files = HashMap<String, Int>()
            var hasPrefs = false
            val input = ctx.contentResolver.openInputStream(uri) ?: error("Не удалось открыть файл")
            ZipInputStream(input.buffered()).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    when {
                        e.name == "manifest.json" -> manifest = json.decodeFromString(BackupManifest.serializer(), zip.readBytes().decodeToString())
                        e.name == "data.json" && manifest == null -> legacy = json.decodeFromString(BackupData.serializer(), zip.readBytes().decodeToString())
                        e.name == "prefs.json" -> hasPrefs = true
                        !e.isDirectory && safe(e.name) -> {
                            val s = BackupSection.forDir(e.name.substringBefore('/')).name
                            files[s] = (files[s] ?: 0) + 1
                        }
                    }
                    e = zip.nextEntry
                }
            }
            manifest ?: legacy?.let { d ->
                // Старая копия без описания: разделы определяем по данным.
                val secs = BackupSection.entries.filter { it.count(d) > 0 || (files[it.name] ?: 0) > 0 || (it == BackupSection.SETTINGS && hasPrefs) }
                BackupManifest(1, d.createdAt, "", secs.map { it.name }, secs.associate { it.name to it.count(d) }, files)
            } ?: error("В архиве нет данных — это не копия DASEIN")
        }
    }

    /**
     * Загружает выбранные разделы из копии. Остальные разделы на телефоне остаются как есть.
     * Файлы (фото, видео, GIF) выбранных разделов кладутся в папки приложения, пути в записях исправляются под этот телефон.
     */
    suspend fun import(ctx: Context, uri: Uri, sections: Set<BackupSection>? = null): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var dataText: String? = null
            var prefs: BackupPrefs? = null
            var files = 0
            fun wanted(s: BackupSection) = sections == null || s in sections
            val input = ctx.contentResolver.openInputStream(uri) ?: error("Не удалось открыть файл")
            ZipInputStream(input.buffered()).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    when {
                        e.name == "data.json" -> dataText = zip.readBytes().decodeToString()
                        e.name == "prefs.json" -> prefs = json.decodeFromString(BackupPrefs.serializer(), zip.readBytes().decodeToString())
                        !e.isDirectory && safe(e.name) && wanted(BackupSection.forDir(e.name.substringBefore('/'))) -> {
                            val target = File(ctx.filesDir, e.name)
                            if (target.canonicalPath.startsWith(ctx.filesDir.canonicalPath)) {
                                target.parentFile?.mkdirs()
                                if (target.extension == "json" && e.name.startsWith("iconsets/")) target.writeText(UiProfile.fixPaths(ctx, zip.readBytes().decodeToString()))
                                else target.outputStream().use { zip.copyTo(it) }
                                files++
                            }
                        }
                    }
                    e = zip.nextEntry
                }
            }
            val text = dataText ?: error("В архиве нет data.json — это не копия DASEIN")
            // Пути к файлам с другого телефона → папки этого приложения.
            val base = ctx.filesDir.absolutePath
            val fixed = Regex("\"(?!asset:)[^\"]*?/files/([a-z_]+)/").replace(text) { m -> "\"$base/${m.groupValues[1]}/" }
            val file = json.decodeFromString(BackupData.serializer(), fixed)
            val chosen = (sections ?: BackupSection.entries.toSet()) - BackupSection.SETTINGS
            if (chosen.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val current = Graph.db.exportData(now).copy(extra = Graph.extraDb.exportExtra())
                val merged = BackupSection.merge(current, file, chosen)
                Graph.db.importData(merged)
                merged.extra?.let { Graph.extraDb.importExtra(it) }
            }
            if (wanted(BackupSection.SETTINGS)) prefs?.let { p ->
                p.settings?.let { s ->
                    // Счётчик шагов датчика — свой у каждого телефона, его не переносим.
                    Graph.prefs.update { cur -> s.copy(sensorLast = cur.sensorLast, sensorDay = cur.sensorDay, sensorSteps = cur.sensorSteps) }
                }
                if (p.widget.isNotEmpty()) mapToShared(ctx, "widget", p.widget)
                if (p.ui.isNotEmpty()) mapToShared(ctx, "ui_state", p.ui)
                p.other.forEach { (name, m) -> if (name in OTHER_PREFS && m.isNotEmpty()) mapToShared(ctx, name, m) }
            }
            Alarms.rescheduleAll(ctx)
            Widgets.refresh(ctx)
            com.dasein.poryadok.ui.theme.Look.reload(ctx)
            com.dasein.poryadok.data.VacationStore.reload()
            com.dasein.poryadok.data.TrainingArchive.reload()
            com.dasein.poryadok.data.ExercisePrefs.reload()
            com.dasein.poryadok.ui.common.TabAnim.reload()
            com.dasein.poryadok.ui.theme.Holiday.reload(ctx)
            com.dasein.poryadok.ui.theme.Halloween.reload(ctx)
            ReaderStore.reload(ctx)
            files
        }
    }

    private fun appVersion(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }.getOrDefault("")
}

/** Когда в последний раз сохраняли копию. */
object UiStateBackup {
    fun markDone(ctx: Context, at: Long) = ctx.getSharedPreferences("ui_state", Context.MODE_PRIVATE).edit().putLong("backup_last", at).apply()
    fun last(ctx: Context): Long = ctx.getSharedPreferences("ui_state", Context.MODE_PRIVATE).getLong("backup_last", 0L)
}
