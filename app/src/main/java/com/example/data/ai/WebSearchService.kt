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

enum class WebSearchProviderType(
    val id: String,
    val displayName: String,
    val badge: String,
    val description: String
) {
    TAVILY(
        id = "tavily",
        displayName = "Tavily",
        badge = "Web Search",
        description = "Pencarian web umum & ringkasan jawaban real-time"
    ),
    EXA(
        id = "exa",
        displayName = "Exa",
        badge = "Semantic & Riset",
        description = "Pencarian semantik, riset mendalam & referensi teknis"
    ),
    FIRECRAWL(
        id = "firecrawl",
        displayName = "Firecrawl",
        badge = "Crawl & Scrape",
        description = "Ekstraksi URL, crawling & pembacaan halaman web penuh"
    )
}

data class WebSearchConfig(
    val tavilyApiKey: String? = null,
    val tavilyEnabled: Boolean = true,
    val exaApiKey: String? = null,
    val exaEnabled: Boolean = true,
    val firecrawlApiKey: String? = null,
    val firecrawlEnabled: Boolean = true
)

class WebSearchService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {

    /**
     * Backward-compatible convenience overload.
     */
    suspend fun search(query: String, tavilyApiKey: String?): WebSearchBundle =
        search(
            query = query,
            config = WebSearchConfig(
                tavilyApiKey = tavilyApiKey,
                tavilyEnabled = !tavilyApiKey.isNullOrBlank(),
                exaEnabled = false,
                firecrawlEnabled = false
            )
        )

    /**
     * Multi-provider search with intelligent task-based routing across Tavily, Exa, and Firecrawl,
     * automatic failover across enabled providers, and free DuckDuckGo + Wikipedia fallback.
     */
    suspend fun search(query: String, config: WebSearchConfig): WebSearchBundle =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim().take(360)
            if (cleanQuery.isBlank()) {
                return@withContext WebSearchBundle("", emptyList())
            }

            val orderedProviders = selectProviderOrder(cleanQuery, config)
            for (provider in orderedProviders) {
                val bundle = runCatching {
                    when (provider) {
                        WebSearchProviderType.FIRECRAWL -> {
                            val key = config.firecrawlApiKey.orEmpty().trim()
                            val urlMatch = URL_REGEX.find(cleanQuery)?.value
                            if (urlMatch != null) {
                                scrapeWithFirecrawl(urlMatch, key)
                            } else {
                                searchFirecrawl(cleanQuery, key)
                            }
                        }
                        WebSearchProviderType.EXA -> {
                            searchExa(cleanQuery, config.exaApiKey.orEmpty().trim())
                        }
                        WebSearchProviderType.TAVILY -> {
                            searchTavily(cleanQuery, config.tavilyApiKey.orEmpty().trim())
                        }
                    }
                }.getOrNull()

                if (bundle != null && (bundle.sources.isNotEmpty() || bundle.promptContext.isNotBlank())) {
                    return@withContext bundle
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
                    appendLine("Live Web Search Results (DuckDuckGo/Wikipedia) for: \"$cleanQuery\"")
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

    suspend fun testConnection(provider: WebSearchProviderType, apiKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            val trimmed = apiKey.trim()
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("API Key ${provider.displayName} masih kosong."))
            }
            runCatching {
                val start = System.currentTimeMillis()
                when (provider) {
                    WebSearchProviderType.TAVILY -> {
                        val body = JSONObject().apply {
                            put("api_key", trimmed)
                            put("query", "Android")
                            put("max_results", 1)
                            put("search_depth", "basic")
                        }
                        val req = Request.Builder()
                            .url("https://api.tavily.com/search")
                            .post(body.toString().toRequestBody(JSON_MEDIA))
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val elapsed = System.currentTimeMillis() - start
                            if (!resp.isSuccessful) throw IllegalStateException(parseSearchHttpError(provider.displayName, resp.code, resp.body?.string().orEmpty()))
                            "Tavily terhubung (${elapsed}ms)"
                        }
                    }
                    WebSearchProviderType.EXA -> {
                        val body = JSONObject().apply {
                            put("query", "Android")
                            put("numResults", 1)
                        }
                        val req = Request.Builder()
                            .url("https://api.exa.ai/search")
                            .header("x-api-key", trimmed)
                            .post(body.toString().toRequestBody(JSON_MEDIA))
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val elapsed = System.currentTimeMillis() - start
                            if (!resp.isSuccessful) throw IllegalStateException(parseSearchHttpError(provider.displayName, resp.code, resp.body?.string().orEmpty()))
                            "Exa terhubung (${elapsed}ms)"
                        }
                    }
                    WebSearchProviderType.FIRECRAWL -> {
                        val body = JSONObject().apply {
                            put("query", "Android")
                            put("limit", 1)
                        }
                        val req = Request.Builder()
                            .url("https://api.firecrawl.dev/v1/search")
                            .header("Authorization", "Bearer $trimmed")
                            .post(body.toString().toRequestBody(JSON_MEDIA))
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val elapsed = System.currentTimeMillis() - start
                            if (!resp.isSuccessful) throw IllegalStateException(parseSearchHttpError(provider.displayName, resp.code, resp.body?.string().orEmpty()))
                            "Firecrawl terhubung (${elapsed}ms)"
                        }
                    }
                }
            }
        }

    internal fun selectProviderOrder(query: String, config: WebSearchConfig): List<WebSearchProviderType> {
        val lower = query.lowercase()
        val hasUrl = URL_REGEX.containsMatchIn(query)
        val isCrawlOrExtractIntent = hasUrl || listOf(
            "crawl", "scrape", "ekstrak", "extract", "baca halaman", "read page", "website", "situs"
        ).any { lower.contains(it) }

        val isSemanticResearchIntent = listOf(
            "riset", "research", "paper", "jurnal", "journal", "dokumentasi", "docs",
            "referensi", "semantic", "mendalam", "bandingkan", "studi"
        ).any { lower.contains(it) }

        val preferred = when {
            isCrawlOrExtractIntent -> listOf(
                WebSearchProviderType.FIRECRAWL,
                WebSearchProviderType.TAVILY,
                WebSearchProviderType.EXA
            )
            isSemanticResearchIntent -> listOf(
                WebSearchProviderType.EXA,
                WebSearchProviderType.TAVILY,
                WebSearchProviderType.FIRECRAWL
            )
            else -> listOf(
                WebSearchProviderType.TAVILY,
                WebSearchProviderType.EXA,
                WebSearchProviderType.FIRECRAWL
            )
        }

        return preferred.filter { provider ->
            when (provider) {
                WebSearchProviderType.TAVILY -> config.tavilyEnabled && !config.tavilyApiKey.isNullOrBlank()
                WebSearchProviderType.EXA -> config.exaEnabled && !config.exaApiKey.isNullOrBlank()
                WebSearchProviderType.FIRECRAWL -> config.firecrawlEnabled && !config.firecrawlApiKey.isNullOrBlank()
            }
        }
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
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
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
                appendLine("Live Web Search Results via Tavily:")
                if (answer.isNotBlank()) {
                    appendLine("Summary: $answer")
                }
                list.forEachIndexed { idx, src ->
                    appendLine("[${idx + 1}] ${src.title} (${src.url})")
                    if (src.snippet.isNotBlank()) appendLine("    ${src.snippet}")
                }
            }
            return WebSearchBundle(promptContext = promptCtx, sources = list)
        }
    }

    private fun searchExa(query: String, apiKey: String): WebSearchBundle {
        val bodyJson = JSONObject().apply {
            put("query", query)
            put("type", "auto")
            put("numResults", 5)
            put(
                "contents",
                JSONObject().put(
                    "highlights",
                    JSONObject().put("numSentences", 3)
                )
            )
        }
        val request = Request.Builder()
            .url("https://api.exa.ai/search")
            .header("x-api-key", apiKey)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Exa HTTP ${resp.code}")
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            val results = json.optJSONArray("results") ?: JSONArray()
            val list = mutableListOf<WebSourceRef>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val url = item.optString("url", "").trim()
                val title = item.optString("title", "").trim()
                val highlights = item.optJSONArray("highlights")
                val snippet = buildString {
                    if (highlights != null) {
                        for (h in 0 until highlights.length()) {
                            append(highlights.optString(h)).append(" ")
                        }
                    }
                    if (isEmpty()) append(item.optString("text", ""))
                }.trim().take(360)
                if (url.isNotBlank()) {
                    list.add(WebSourceRef(title = title.ifBlank { url }, url = url, snippet = snippet))
                }
            }
            val promptCtx = buildString {
                appendLine("Semantic Research Results via Exa:")
                list.forEachIndexed { idx, src ->
                    appendLine("[${idx + 1}] ${src.title} (${src.url})")
                    if (src.snippet.isNotBlank()) appendLine("    ${src.snippet}")
                }
            }
            return WebSearchBundle(promptContext = promptCtx, sources = list)
        }
    }

    private fun searchFirecrawl(query: String, apiKey: String): WebSearchBundle {
        val bodyJson = JSONObject().apply {
            put("query", query)
            put("limit", 5)
        }
        val request = Request.Builder()
            .url("https://api.firecrawl.dev/v1/search")
            .header("Authorization", "Bearer $apiKey")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Firecrawl HTTP ${resp.code}")
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            val data = json.optJSONArray("data") ?: JSONArray()
            val list = mutableListOf<WebSourceRef>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val url = item.optString("url", "").trim()
                val title = item.optString("title", "").trim()
                val desc = item.optString("description", "").ifBlank { item.optString("markdown", "") }.trim().take(360)
                if (url.isNotBlank()) {
                    list.add(WebSourceRef(title = title.ifBlank { url }, url = url, snippet = desc))
                }
            }
            val promptCtx = buildString {
                appendLine("Web Crawl & Search Results via Firecrawl:")
                list.forEachIndexed { idx, src ->
                    appendLine("[${idx + 1}] ${src.title} (${src.url})")
                    if (src.snippet.isNotBlank()) appendLine("    ${src.snippet}")
                }
            }
            return WebSearchBundle(promptContext = promptCtx, sources = list)
        }
    }

    private fun scrapeWithFirecrawl(targetUrl: String, apiKey: String): WebSearchBundle {
        val bodyJson = JSONObject().apply {
            put("url", targetUrl)
            put("formats", JSONArray().put("markdown"))
        }
        val request = Request.Builder()
            .url("https://api.firecrawl.dev/v1/scrape")
            .header("Authorization", "Bearer $apiKey")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Firecrawl Scrape HTTP ${resp.code}")
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            val data = json.optJSONObject("data") ?: JSONObject()
            val markdown = data.optString("markdown", "").trim().take(2400)
            val meta = data.optJSONObject("metadata")
            val title = meta?.optString("title")?.takeIf { it.isNotBlank() } ?: targetUrl
            if (markdown.isBlank()) {
                return WebSearchBundle("", emptyList())
            }
            val source = WebSourceRef(title = title, url = targetUrl, snippet = markdown.take(320))
            val ctx = "Extracted Webpage Content via Firecrawl ($title — $targetUrl):\n$markdown"
            return WebSearchBundle(promptContext = ctx, sources = listOf(source))
        }
    }

    private fun parseSearchHttpError(providerName: String, code: Int, body: String): String {
        val parsed = runCatching {
            val json = JSONObject(body)
            json.optString("error").ifBlank { json.optString("message") }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return when (code) {
            401, 403 -> parsed ?: "API Key $providerName tidak valid atau ditolak (HTTP $code)."
            429 -> parsed ?: "Kuota / rate limit $providerName tercapai (HTTP 429)."
            else -> parsed ?: "$providerName error HTTP $code."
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

    companion object {
        private val JSON_MEDIA = "application/json".toMediaType()
        private val URL_REGEX = Regex("https?://[^\\s)]+", RegexOption.IGNORE_CASE)
    }
}
