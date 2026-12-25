package com.mat.dev.urlcleaner.core

import android.content.Context
import android.net.Uri
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * Data class representing the result of a URL cleaning operation.
 *
 * @property url The sanitized URL with tracking parameters removed.
 * @property preferredPackages A list of Android package names capable of handling this URL,
 * extracted from the rules database.
 */
data class CleanResult(
    val url: String,
    val preferredPackages: List<String> = emptyList()
)

/**
 * UrlCleaner is a lightweight engine designed to strip tracking parameters from URLs
 * and provide routing information for specific platforms.
 *
 * It uses a JSON-based ruleset to identify global and platform-specific trackers.
 * Rules may remove exact parameter names, parameter-name prefixes, or, for known
 * content paths, every parameter except an explicit allowlist. The allowlist mode
 * is important for platforms that rotate share-token parameter names.
 */
object UrlCleaner {

    private const val TAG = "UrlCleaner"
    private val globalTrackers = mutableListOf<String>()
    private val globalTrackerPrefixes = mutableListOf<String>()
    private val platformRules = mutableListOf<PlatformRule>()

    /**
     * Internal representation of a platform-specific cleaning and routing rule.
     */
    private data class PlatformRule(
        val name: String,
        val hosts: List<String>,
        val packages: List<String>,
        val params: List<String>,
        val paramPrefixes: List<String>,
        val keepParams: List<String>,
        val stripUnknownOnPaths: List<String>
    )

    /**
     * Initializes the engine by loading the rules from the assets folder.
     * This should be called once, typically in the Application class or the main Activity.
     *
     * @param context The application context to access assets.
     */
    @Synchronized
    fun init(context: Context) {
        try {
            val jsonString = context.assets.open("rules.json").bufferedReader().use { it.readText() }
            val root = JSONObject(jsonString)

            globalTrackers.clear()
            globalTrackers.addAll(
                jsonArrayToList(root.optJSONArray("global_trackers"), lowercase = true)
            )

            globalTrackerPrefixes.clear()
            globalTrackerPrefixes.addAll(
                jsonArrayToList(root.optJSONArray("global_tracker_prefixes"), lowercase = true)
            )

            platformRules.clear()
            val platforms = root.optJSONArray("platform_rules")
            if (platforms != null) {
                for (i in 0 until platforms.length()) {
                    val item = platforms.getJSONObject(i)
                    platformRules.add(
                        PlatformRule(
                            name = item.optString("name", "Unknown"),
                            hosts = jsonArrayToList(item.optJSONArray("hosts"), lowercase = true),
                            packages = jsonArrayToList(item.optJSONArray("packages")),
                            params = jsonArrayToList(item.optJSONArray("params"), lowercase = true),
                            paramPrefixes = jsonArrayToList(
                                item.optJSONArray("param_prefixes"),
                                lowercase = true
                            ),
                            keepParams = jsonArrayToList(
                                item.optJSONArray("keep_params"),
                                lowercase = true
                            ),
                            stripUnknownOnPaths = jsonArrayToList(
                                item.optJSONArray("strip_unknown_on_paths"),
                                lowercase = true
                            )
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize UrlCleaner: ${e.message}")
        }
    }

    /**
     * Cleans the provided URL by removing known tracking parameters and identifies
     * the target mobile application.
     *
     * @param url The raw URL to be cleaned.
     * @return A [CleanResult] containing the sanitized URL and target package information.
     */
    fun clean(url: String): CleanResult {
        if (url.isBlank()) return CleanResult(url)

        return try {
            val uri = Uri.parse(url.trim())
            val host = uri.host?.lowercase() ?: return CleanResult(url)
            val path = uri.path?.lowercase().orEmpty()

            // Snapshot the rules so a concurrent init() cannot mutate them mid-clean.
            val globalExact = synchronized(this) { globalTrackers.toList() }
            val globalPrefixes = synchronized(this) { globalTrackerPrefixes.toList() }
            val rules = synchronized(this) { platformRules.toList() }

            // Match the exact host or a real subdomain, never a substring.
            // Prefer the longest matching host so specific rules win over parent rules.
            val matchedRule = rules.mapNotNull { rule ->
                val longestMatch = rule.hosts
                    .filter { platformHost -> host == platformHost || host.endsWith(".$platformHost") }
                    .maxOfOrNull { it.length }
                longestMatch?.let { rule to it }
            }.maxByOrNull { it.second }?.first

            val stripUnknown = matchedRule?.stripUnknownOnPaths?.any { prefix ->
                path.startsWith(prefix)
            } == true

            val builder = uri.buildUpon().clearQuery()

            for (param in uri.queryParameterNames) {
                val normalizedParam = param.lowercase()
                val keep = if (stripUnknown) {
                    normalizedParam in matchedRule.keepParams
                } else {
                    normalizedParam !in globalExact &&
                        normalizedParam !in (matchedRule?.params ?: emptyList()) &&
                        globalPrefixes.none { normalizedParam.startsWith(it) } &&
                        (matchedRule?.paramPrefixes ?: emptyList()).none {
                            normalizedParam.startsWith(it)
                        }
                }

                if (keep) {
                    // Preserve repeated parameters instead of keeping only the first value.
                    for (value in uri.getQueryParameters(param)) {
                        builder.appendQueryParameter(param, value)
                    }
                }
            }

            CleanResult(
                url = builder.build().toString(),
                preferredPackages = matchedRule?.packages ?: emptyList()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning URL: ${e.message}")
            CleanResult(url)
        }
    }

    /**
     * Utility function to convert a JSONArray into a List of Strings.
     */
    private fun jsonArrayToList(array: JSONArray?, lowercase: Boolean = false): List<String> {
        val list = mutableListOf<String>()
        if (array == null) return list
        for (i in 0 until array.length()) {
            val value = array.getString(i)
            list.add(if (lowercase) value.lowercase() else value)
        }
        return list
    }
}
