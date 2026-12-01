// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource

class InstalledAppsProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.APPS

    private data class CachedApp(val label: String, val packageName: String)

    @Volatile
    private var cachedApps: List<CachedApp> = emptyList()

    @Volatile
    private var cachedAtMillis: Long = 0L

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        val apps = loadApps()
        val matched = apps.mapNotNull { app ->
            if (!parsed.matches(app.label, app.packageName)) return@mapNotNull null
            SearchResultItem(
                id = "app:${app.packageName}",
                title = app.label,
                subtitle = app.packageName,
                insertText = app.label,
                uriOrPath = "app://${app.packageName}",
                source = SearchSource.APPS,
            )
        }
        return SearchProviderResult(
            source = SearchSource.APPS,
            items = SearchRanker.rank(matched, parsed, limit),
        )
    }

    private fun loadApps(): List<CachedApp> {
        val now = System.currentTimeMillis()
        if (cachedApps.isNotEmpty() && (now - cachedAtMillis) < CACHE_TTL_MS) {
            return cachedApps
        }
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())

        val seen = HashSet<String>()
        val list = ArrayList<CachedApp>(resolveInfos.size)
        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            list.add(CachedApp(label = label, packageName = pkg))
        }
        list.sortBy { it.label.lowercase() }
        cachedApps = list
        cachedAtMillis = now
        return list
    }

    companion object {
        private const val CACHE_TTL_MS = 5 * 60_000L
    }
}
