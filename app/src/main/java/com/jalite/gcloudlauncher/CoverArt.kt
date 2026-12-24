package com.jalite.gcloudlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// v1.5 online cover art. No API keys, no Google Images scraping.
// Sources (both verified live without keys):
//  - Steam store search (store.steampowered.com/api/storesearch) ->
//    library portrait capsule art on Steam's CDN for PC/console games.
//  - Apple iTunes Search (itunes.apple.com/search, entity=software) ->
//    artwork/screenshots for mobile games and apps.
// Limits: title matching is fuzzy, some titles have no match, Steam
// portrait art doesn't exist for every app id (we verify by downloading),
// and results can occasionally be a different edition/remake.
object CoverArt {

    data class Candidate(val title: String, val url: String, val source: String)

    // Strip emulator suffixes, version numbers, brackets, edition noise.
    fun cleanTitle(raw: String): String {
        var t = raw
        t = t.replace(Regex("\\[[^]]*]"), " ")
        t = t.replace(Regex("\\([^)]*\\)"), " ")
        t = t.replace(Regex("(?i)\\b(emulator|emu|pro|premium|gold|full|free|hd|remastered edition)\\b"), " ")
        t = t.replace(Regex("(?i)\\bv?\\d+(\\.\\d+)+\\b"), " ")
        t = t.replace(Regex("(?i)\\b(version|ver|build|beta|alpha)\\b.*$"), " ")
        t = t.replace(Regex("[^A-Za-z0-9:+'&! -]"), " ")
        t = t.replace(Regex("\\s+"), " ").trim()
        return if (t.isEmpty()) raw.trim() else t
    }

    private fun httpGet(url: String, timeoutMs: Int = 12000): String? {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = timeoutMs; conn.readTimeout = timeoutMs
            conn.setRequestProperty("User-Agent", "JaliteLauncher/1.5")
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader().readText()
        } catch (e: Exception) { null }
    }

    // Relevance of a result name to the searched title, so an exact app
    // match (e.g. "Microsoft Edge") outranks a fuzzy game match
    // (e.g. "Mirror's Edge").
    private fun relevance(query: String, name: String): Int {
        fun norm(v: String) = v.lowercase().replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val q = norm(query); val n = norm(name)
        if (q.isEmpty() || n.isEmpty()) return 0
        if (n == q) return 100
        if (n.startsWith(q) || q.startsWith(n)) return 85
        val qTokens = q.split(" ").filter { it.length > 1 }.toSet()
        val nTokens = n.split(" ").filter { it.length > 1 }.toSet()
        if (qTokens.isEmpty()) return 0
        val hit = qTokens.intersect(nTokens).size
        var score = hit * 60 / qTokens.size
        if (hit == qTokens.size) score += 20 // every searched word present
        return score
    }

    // Blocking: call on a background thread. Returns up to ~6 candidates,
    // best title match first. preferAppStore puts iTunes/App Store artwork
    // ahead of Steam for non-game apps (browsers, tools, etc.).
    fun search(rawTitle: String, preferAppStore: Boolean = false): List<Candidate> {
        val title = cleanTitle(rawTitle)
        val out = mutableListOf<Candidate>()
        val seen = mutableSetOf<String>()
        fun add(c: Candidate) {
            if (c.url.startsWith("https://") && seen.add(c.url) && out.size < 12) out.add(c)
        }
        // Steam first: best portrait game covers.
        try {
            val q = URLEncoder.encode(title, "UTF-8")
            val body = httpGet(
                "https://store.steampowered.com/api/storesearch/?term=$q&l=english&cc=US")
            if (body != null) {
                val items = JSONObject(body).optJSONArray("items")
                if (items != null) {
                    for (i in 0 until minOf(items.length(), 3)) {
                        val item = items.optJSONObject(i) ?: continue
                        val id = item.optInt("id", 0)
                        val name = item.optString("name", title)
                        if (id <= 0) continue
                        add(Candidate(name,
                            "https://cdn.cloudflare.steamstatic.com/steam/apps/$id/library_600x900_2x.jpg",
                            "Steam"))
                        add(Candidate(name,
                            "https://cdn.cloudflare.steamstatic.com/steam/apps/$id/capsule_616x353.jpg",
                            "Steam"))
                    }
                }
            }
        } catch (e: Exception) { /* fall through to iTunes */ }
        // iTunes fallback: mobile games / apps artwork + screenshots.
        try {
            val q = URLEncoder.encode(title, "UTF-8")
            val body = httpGet(
                "https://itunes.apple.com/search?term=$q&entity=software&limit=4")
            if (body != null) {
                val results = JSONObject(body).optJSONArray("results")
                if (results != null) {
                    for (i in 0 until minOf(results.length(), 3)) {
                        val r = results.optJSONObject(i) ?: continue
                        val name = r.optString("trackName", title)
                        val art = r.optString("artworkUrl512", "")
                            .ifEmpty { r.optString("artworkUrl100", "")
                                .replace("100x100bb", "512x512bb") }
                        if (art.isNotEmpty()) add(Candidate(name, art, "App Store"))
                        val shots = r.optJSONArray("screenshotUrls")
                        if (shots != null && shots.length() > 0) {
                            val shot = shots.optString(0, "")
                                .replace("406x228bb", "1024x576bb")
                            if (shot.isNotEmpty())
                                add(Candidate(name, shot, "App Store"))
                        }
                    }
                }
            }
        } catch (e: Exception) { /* no results */ }
        val sourceRank = if (preferAppStore)
            mapOf("App Store" to 0, "Steam" to 1)
        else mapOf("Steam" to 0, "App Store" to 1)
        return out.sortedWith(
            compareByDescending<Candidate> { relevance(title, it.title) }
                .thenBy { sourceRank[it.source] ?: 2 }
        ).take(6)
    }

    // Blocking download with validation + size cap. Null on any failure.
    fun downloadBitmap(url: String, maxBytes: Long = 12L * 1024 * 1024): Bitmap? {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 12000; conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", "JaliteLauncher/1.5")
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16384)
                var total = 0L
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return null
                    buf.write(chunk, 0, n)
                }
                buf.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth < 100 || bounds.outHeight < 100) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1200) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) { null }
    }

    fun coverFile(c: Context, key: String): File {
        val dir = File(c.filesDir, "covers").apply { mkdirs() }
        return File(dir, key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".img")
    }

    // Save as the tile's custom cover (same store as photo-picker covers).
    fun saveCover(c: Context, key: String, bmp: Bitmap): Boolean {
        return try {
            coverFile(c, key).outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            LibraryPrefs.setCover(c, key, true)
            true
        } catch (e: Exception) { false }
    }
}
