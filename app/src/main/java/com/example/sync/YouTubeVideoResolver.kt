package com.example.sync

import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Resolves a currently playing YouTube / YouTube Music track title & channel
 * into playable YouTube video IDs when MediaMetadata does not supply the ID directly.
 */
object YouTubeVideoResolver {
    private const val TAG = "YouTubeVideoResolver"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, List<String>>()
    private val videoIdPattern = Pattern.compile("\"videoId\"\\s*:\\s*\"([a-zA-Z0-9_-]{11})\"")
    private val watchUrlPattern = Pattern.compile("watch\\?v=([a-zA-Z0-9_-]{11})")

    suspend fun resolveVideoIds(title: String, artistOrChannel: String): List<String> {
        val cleanQuery = listOf(title.trim(), artistOrChannel.trim())
            .filter { it.isNotEmpty() && !it.equals("YouTube", ignoreCase = true) }
            .joinToString(" ")
            .trim()

        if (cleanQuery.isEmpty()) return emptyList()

        cache[cleanQuery]?.let { cached ->
            if (cached.isNotEmpty()) return cached
        }

        return withContext(Dispatchers.IO) {
            try {
                val url = "https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}"
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Cookie", "SOCS=CAI;")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "YouTube search failed with HTTP ${response.code}")
                        return@withContext emptyList()
                    }
                    val body = response.body?.string().orEmpty()
                    val ids = extractIdsFromHtml(body)
                    if (ids.isNotEmpty()) {
                        cache[cleanQuery] = ids
                    }
                    ids
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resolving YouTube video ID for '$cleanQuery'", e)
                emptyList()
            }
        }
    }

    internal fun extractIdsFromHtml(html: String): List<String> {
        if (html.isEmpty()) return emptyList()
        val unique = LinkedHashSet<String>()
        val matcher = videoIdPattern.matcher(html)
        while (matcher.find() && unique.size < 5) {
            matcher.group(1)?.let { unique.add(it) }
        }
        if (unique.isEmpty()) {
            val watchMatcher = watchUrlPattern.matcher(html)
            while (watchMatcher.find() && unique.size < 5) {
                watchMatcher.group(1)?.let { unique.add(it) }
            }
        }
        return unique.toList()
    }
}
