package com.example.data.ai

import com.example.data.local.WebSourceRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class WebSearchService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {

    /**
     * Executes a real web search. Uses Tavily Search API if an API key is configured;
     * otherwise queries DuckDuckGo Instant Answer + Wikipedia REST API as live fallback.
     */
    suspend fun search(query: String, tavilyApiKey: String?): WebSearchBundle =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim().take(300)
            if (cleanQuery.isBlank()) {
                return@withContext WebSearchBundle("", emptyList())
            }

            if (!tavilyApiKey.isNullOrBlank()) {
                val tavilyResult = runCatching { searchTavily(cleanQuery, tavilyApiKey) }.getOrNull()
                if (tavilyResult != null && tavilyResult.sources.isNotEmpty()) {
                    return@withContext tavilyResult
                }
            }

            val sources = mutableListOf<WebSourceRef>()
            runCatching { sources.addAll(searchDuckDuckGo(cleanQuery)) }
            if (sources.size < 3) {
                runCatching { sources.addAll(searchWikipedia(cleanQuery)) }
            }

            val distinct = sources.distinctBy { it.url }.take(5)
            val contextText = if (distinct.isEmpty()) {
                ""
            } else {
                buildString {
                    appendLine("Live Web Search Results for: \"$cleanQuery\"")
                    distinct.forEachIndexed { idx, src ->
                        appendLine("[${idx + 1}] ${src.title} (${src.url})")
                        if (src.snippet.isNotBlank()) {
                            appendLine("    ${src.snippet}")
                        }
                    }
                    appendLine("Use these live web findings to answer accurately and cite relevant sources.")
                }
            }
            WebSearchBundle(promptContext = contextText, sources = distinct)
        }

    private fun searchTavily(query: String, apiKey: String): WebSearchBundle {
        val bodyJson = JSONObject().apply {
            put("api_key", apiKey)
            put("query", query)
            put("search_depth", "basic")
            put("max_results", 5)
            put("include_answer", true)
        }
        val request = Request.Builder()
            .url("https://api.tavily.com/search")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Tavily HTTP ${resp.code}")
            }
            val raw = resp.body?.string().orEmpty()
            val json = JSONObject(raw)
            val results = json.optJSONArray("results") ?: JSONArray()
            val list = mutableListOf<WebSourceRef>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("title", "").trim()
                val url = item.optString("url", "").trim()
                val content = item.optString("content", "").trim()
                if (url.isNotBlank()) {
                    list.add(WebSourceRef(title = title.ifBlank { url }, url = url, snippet = content.take(350)))
                }
            }
            val answer = json.optString("answer", "").trim()
            val promptCtx = buildString {
                if (answer.isNotBlank()) {
                    appendLine("Web Search Summary: $answer")
                }
                list.forEachIndexed { idx, src ->
                    appendLine("[${idx + 1}] ${src.title} (${src.url})")
                    if (src.snippet.isNotBlank()) appendLine("    ${src.snippet}")
                }
            }
            return WebSearchBundle(promptContext = promptCtx, sources = list)
        }
    }

    private fun searchDuckDuckGo(query: String): List<WebSourceRef> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NexaChat-Android/1.0")
            .get()
            .build()

        val list = mutableListOf<WebSourceRef>()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val raw = resp.body?.string().orEmpty()
            val json = JSONObject(raw)
            val abstractText = json.optString("AbstractText", "").trim()
            val abstractUrl = json.optString("AbstractURL", "").trim()
            val heading = json.optString("Heading", "").trim()
            if (abstractText.isNotBlank() && abstractUrl.isNotBlank()) {
                list.add(
                    WebSourceRef(
                        title = heading.ifBlank { "DuckDuckGo Answer" },
                        url = abstractUrl,
                        snippet = abstractText.take(350)
                    )
                )
            }
            val related = json.optJSONArray("RelatedTopics") ?: JSONArray()
            for (i in 0 until minOf(related.length(), 4)) {
                val obj = related.optJSONObject(i) ?: continue
                val firstUrl = obj.optString("FirstURL", "").trim()
                val text = obj.optString("Text", "").trim()
                if (firstUrl.isNotBlank() && text.isNotBlank()) {
                    list.add(
                        WebSourceRef(
                            title = text.substringBefore(" - ").take(60),
                            url = firstUrl,
                            snippet = text.take(280)
                        )
                    )
                }
            }
        }
        return list
    }

    private fun searchWikipedia(query: String): List<WebSourceRef> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url =
            "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=3"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NexaChat-Android/1.0")
            .get()
            .build()

        val list = mutableListOf<WebSourceRef>()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val raw = resp.body?.string().orEmpty()
            val json = JSONObject(raw)
            val searchArr = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            for (i in 0 until searchArr.length()) {
                val item = searchArr.optJSONObject(i) ?: continue
                val title = item.optString("title", "").trim()
                val snippet = item.optString("snippet", "")
                    .replace(Regex("<[^>]*>"), "")
                    .replace("&quot;", "\"")
                    .trim()
                if (title.isNotBlank()) {
                    val pageUrl = "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    list.add(WebSourceRef(title = "Wikipedia: $title", url = pageUrl, snippet = snippet))
                }
            }
        }
        return list
    }
}
