package app.sabr.filter

import android.content.res.AssetManager
import app.sabr.core.blocklist.GolombCodedSet
import app.sabr.core.blocklist.GolombDomainMatcher
import app.sabr.core.filter.Allowlist
import app.sabr.core.filter.BlockCategory
import app.sabr.core.filter.FilterRules
import app.sabr.core.filter.SafeSearchRules
import app.sabr.core.network.IpRoute
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale

interface BlocklistAssets {
    fun map(path: String): ByteBuffer
    fun text(path: String): String
}

class AndroidBlocklistAssets(private val assets: AssetManager) : BlocklistAssets {

    override fun map(path: String): ByteBuffer {
        val descriptor = assets.openFd(path)
        return descriptor.createInputStream().use { stream ->
            stream.channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.declaredLength)
        }
    }

    override fun text(path: String): String = assets.open(path).bufferedReader().use { it.readText() }
}

class FilterRulesLoader(private val assets: BlocklistAssets) {

    fun load(): FilterRules = runCatching {
        FilterRules.Ready(
            matchers = BlockCategory.entries.associateWith { category ->
                GolombDomainMatcher(GolombCodedSet.read(assets.map(setPath(category))))
            },
            safeSearch = SafeSearchRules.parse(assets.text(SAFE_SEARCH_PATH)),
            unlockableBypassHosts = runCatching { Allowlist.parseUnlockable(assets.text(UNLOCKABLE_PATH)) }
                .getOrDefault(emptySet()),
        )
    }.getOrElse { FilterRules.Unavailable }

    fun resolverRoutes(): List<IpRoute> = runCatching {
        IpRoute.parseList(
            assets.text(RESOLVER_ROUTES_PATH),
        )
    }.getOrDefault(emptyList())

    private fun setPath(category: BlockCategory): String = "$FOLDER/${category.name.lowercase(Locale.ROOT)}.gcs"

    private companion object {
        const val FOLDER = "blocklists"
        const val SAFE_SEARCH_PATH = "$FOLDER/safesearch.txt"
        const val RESOLVER_ROUTES_PATH = "$FOLDER/resolver-routes.txt"
        const val UNLOCKABLE_PATH = "$FOLDER/unlockable.txt"
    }
}
