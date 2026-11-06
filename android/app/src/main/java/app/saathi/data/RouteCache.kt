package app.saathi.data

import android.content.Context
import app.saathi.core.Fix
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Routes between saved places, kept on the phone, so her regular commute is watched for detours even offline.
 * Used when there's no signal: a fresh route is asked for first. Kept 30 days; roads change.
 */
object RouteCache {
    @Serializable
    data class Entry(val points: List<Fix>, val durationS: Long?, val savedAt: Long)

    private const val MAX_AGE_S = 30L * 86400
    private val json = Json { ignoreUnknownKeys = true }

    internal fun withinLimit(all: Map<String, Entry>, now: Long): Map<String, Entry> =
        all.filterValues { now - it.savedAt < MAX_AGE_S }

    @Synchronized
    fun get(ctx: Context, key: String, now: Long = System.currentTimeMillis() / 1000): Entry? {
        val all = all(ctx)
        val kept = withinLimit(all, now)
        if (kept.size != all.size) write(ctx, kept)
        return kept[key]
    }

    @Synchronized
    fun put(ctx: Context, key: String, e: Entry) = write(ctx, withinLimit(all(ctx), e.savedAt) + (key to e))

    private fun write(ctx: Context, all: Map<String, Entry>) = file(ctx).writeText(json.encodeToString(all))

    private fun all(ctx: Context): Map<String, Entry> =
        runCatching { json.decodeFromString<Map<String, Entry>>(file(ctx).readText()) }.getOrDefault(emptyMap())

    private fun file(ctx: Context) = File(ctx.filesDir, "routes.json")
}
