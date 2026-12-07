package com.kaisou.app.features.title.data

// Coroutines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
// JSON parsing
import org.json.JSONObject
// Project resources
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.net.Gates
import com.kaisou.app.core.net.HttpText

// How far a manga still coming out got and the volume each chapter is in, from MangaDex and MangaUpdates
class ChapterIndex(val latest: Int?, val volumes: Map<Int, String>) {
    // The volume of a chapter when a chapter beside it is in the same one, or when the ones around a gap agree, so a stray one is left
    fun volumeOf(number: Int): Int? {
        val own = volumes[number]
        val found = if (own != null) {
            own.takeIf { volumes[number - 1] == own || volumes[number + 1] == own }
        } else {
            val before = volumes.keys.filter { it < number }.maxOrNull()?.let(volumes::get)
            before?.takeIf { it == volumes.keys.filter { key -> key > number }.minOrNull()?.let(volumes::get) }
        }
        return found?.toIntOrNull()?.takeIf { it > 0 }
    }

    companion object {
        // Where the answers are kept, how long, the addresses and the base of the ids of MangaUpdates
        private const val DexSpace = "chapters-dex1"
        private const val UpdatesSpace = "chapters-mu1"
        private const val StoreMillis = 6L * 60L * 60L * 1000L
        private const val DexUrl = "https://api.mangadex.org/manga/"
        private const val UpdatesUrl = "https://api.mangaupdates.com/v1/series/"
        private const val IdBase = 36

        // The name MangaDex gives the chapters of no volume
        private const val NoVolume = "none"

        // Asks both sites by the ids MangaDex has for the manga, the one that got further saying how far it is
        suspend fun of(ids: MangaIds): ChapterIndex = coroutineScope {
            val dex = async { ids.mangaDex?.let { kept(DexSpace, it) { Gates.MangaDex.run { HttpText.get("$DexUrl$it/aggregate") } } } }
            val updates = async { ids.mangaUpdates?.let(::updatesId)?.let { kept(UpdatesSpace, it.toString()) { Gates.MangaUpdates.run { HttpText.get("$UpdatesUrl$it") } } } }
            val listed = dex.await()?.let { runCatching { parseDex(it) }.getOrNull() }
            val told = updates.await()?.let { runCatching { parseUpdates(it) }.getOrNull() }
            ChapterIndex(listOfNotNull(listed?.latest, told).maxOrNull(), listed?.volumes.orEmpty())
        }

        // The answer kept or asked again, null when the site fails
        private suspend fun kept(space: String, key: String, ask: () -> String?): String? = withContext(Dispatchers.IO) {
            AppStore.get(space, key, StoreMillis) ?: runCatching { ask() }.getOrNull()?.also { AppStore.put(space, key, it) } ?: AppStore.getAny(space, key)
        }

        // The id of MangaUpdates of a link of MangaDex, the old links of digits alone being of another count
        internal fun updatesId(link: String): Long? = link.takeUnless { text -> text.all(Char::isDigit) }?.toLongOrNull(IdBase)

        // The last chapter and the volumes of the chapters of an answer of MangaDex
        internal fun parseDex(body: String): ChapterIndex {
            val volumes = JSONObject(body).optJSONObject("volumes") ?: return ChapterIndex(null, emptyMap())
            val placed = LinkedHashMap<Int, String>()
            var latest: Int? = null
            volumes.keys().forEach { volume ->
                val chapters = volumes.getJSONObject(volume).optJSONObject("chapters") ?: return@forEach
                chapters.keys().forEach chapter@{ key ->
                    val number = key.toDoubleOrNull()?.toInt() ?: return@chapter
                    if (volume != NoVolume) placed[number] = volume
                    latest = maxOf(number, latest ?: number)
                }
            }
            return ChapterIndex(latest, placed)
        }

        // The last chapter MangaUpdates tells of, null when it tells of none
        internal fun parseUpdates(body: String): Int? = JSONObject(body).optInt("latest_chapter").takeIf { it > 0 }
    }
}
