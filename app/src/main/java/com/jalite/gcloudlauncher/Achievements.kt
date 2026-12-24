package com.jalite.gcloudlauncher

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// v1.8 Achievements integration.
//
// RetroAchievements: official Web API (api-docs.retroachievements.org).
// Every call needs the user's own username + web API key (from their
// RA control panel / Settings -> Keys). The key is stored ONLY in this
// app's private SharedPreferences, masked in UI, never logged or shared.
//
// TrueAchievements: no public/official API exists for third-party apps
// (their data export is a Pro-only CSV; scraping would violate their
// terms). So TA is an honest profile link + optional manual score entry,
// clearly labeled as manual in the UI. No scraping, no credentials.
object AchievementPrefs {
    private fun sp(c: Context) =
        c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)

    fun raUser(c: Context) = sp(c).getString("ra_user", "") ?: ""
    fun raKey(c: Context) = sp(c).getString("ra_key", "") ?: ""
    fun raConnected(c: Context) = raUser(c).isNotBlank() && raKey(c).isNotBlank()
    fun setRa(c: Context, user: String, key: String) =
        sp(c).edit().putString("ra_user", user.trim())
            .putString("ra_key", key.trim()).apply()
    fun disconnectRa(c: Context) = sp(c).edit()
        .remove("ra_user").remove("ra_key")
        .remove("ra_cache").remove("ra_cache_at").apply()

    fun taGamertag(c: Context) = sp(c).getString("ta_gamertag", "") ?: ""
    fun setTaGamertag(c: Context, v: String) =
        sp(c).edit().putString("ta_gamertag", v.trim()).apply()
    fun taScore(c: Context) = sp(c).getString("ta_score", "") ?: ""
    fun taRatio(c: Context) = sp(c).getString("ta_ratio", "") ?: ""
    fun taGamerscore(c: Context) = sp(c).getString("ta_gamerscore", "") ?: ""
    fun setTaManual(c: Context, score: String, ratio: String, gamerscore: String) =
        sp(c).edit().putString("ta_score", score.trim())
            .putString("ta_ratio", ratio.trim())
            .putString("ta_gamerscore", gamerscore.trim()).apply()
    fun disconnectTa(c: Context) = sp(c).edit()
        .remove("ta_gamertag").remove("ta_score")
        .remove("ta_ratio").remove("ta_gamerscore").apply()

    fun taProfileUrl(c: Context): String? {
        val gt = taGamertag(c)
        if (gt.isBlank()) return null
        return "https://www.trueachievements.com/gamer/" +
            URLEncoder.encode(gt, "UTF-8").replace("+", "%20")
    }
    fun raProfileUrl(c: Context): String? {
        val u = raUser(c)
        if (u.isBlank()) return null
        return "https://retroachievements.org/user/" +
            URLEncoder.encode(u, "UTF-8").replace("+", "%20")
    }

    // Cached RA summary (raw JSON + fetch time) so the tab renders
    // instantly and offline, then refreshes in the background.
    fun cacheRa(c: Context, json: String) = sp(c).edit()
        .putString("ra_cache", json)
        .putLong("ra_cache_at", System.currentTimeMillis()).apply()
    fun cachedRa(c: Context): JSONObject? = try {
        sp(c).getString("ra_cache", null)?.let { JSONObject(it) }
    } catch (e: Exception) { null }
    fun raCacheAgeMs(c: Context): Long {
        val at = sp(c).getLong("ra_cache_at", 0L)
        return if (at == 0L) Long.MAX_VALUE else System.currentTimeMillis() - at
    }
}

object RetroAchievementsApi {
    sealed class Result {
        data class Ok(val json: JSONObject) : Result()
        data class Err(val message: String) : Result()
    }

    // Blocking — call from a background thread only.
    // API_GetUserSummary with recent games + achievements: points, true
    // points, rank, recent unlocks, per-game awarded progress.
    fun fetchSummary(user: String, key: String): Result {
        val u = URLEncoder.encode(user.trim(), "UTF-8")
        val y = URLEncoder.encode(key.trim(), "UTF-8")
        val url = URL("https://retroachievements.org/API/" +
            "API_GetUserSummary.php?u=$u&g=5&a=10&y=$y")
        var conn: HttpURLConnection? = null
        return try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000; readTimeout = 20000
                setRequestProperty("User-Agent", "JaliteLauncher/1.8 (Android)")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream
                        else conn.errorStream)
                ?.bufferedReader()?.readText() ?: ""
            when {
                code == 401 || code == 403 ->
                    Result.Err("RetroAchievements rejected that username/API key. " +
                        "Check the key in RA Settings → Keys (it's not your password).")
                code == 404 ->
                    Result.Err("RetroAchievements user not found. Check the username.")
                code !in 200..299 ->
                    Result.Err("RetroAchievements error (HTTP $code). Try again later.")
                else -> {
                    val json = JSONObject(body)
                    if (json.optString("User").isBlank())
                        Result.Err("Unexpected response from RetroAchievements.")
                    else Result.Ok(json)
                }
            }
        } catch (e: Exception) {
            Result.Err("Couldn't reach RetroAchievements. Check your connection.")
        } finally { conn?.disconnect() }
    }
}
