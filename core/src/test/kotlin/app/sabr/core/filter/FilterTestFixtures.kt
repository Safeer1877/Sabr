package app.sabr.core.filter

import app.sabr.core.blocklist.BlockCategoryFixtures
import app.sabr.core.blocklist.ExactSuffixMatcher
import java.io.File

object FilterTestFixtures {
    val safeSearch: SafeSearchRules = SafeSearchRules.parse(File("../blocklists/curated/safesearch.txt").readText())

    fun readyRules(): FilterRules.Ready = FilterRules.Ready(
        matchers = mapOf(
            BlockCategory.ADULT to ExactSuffixMatcher(BlockCategoryFixtures.ADULT),
            BlockCategory.BYPASS to ExactSuffixMatcher(BlockCategoryFixtures.BYPASS),
            BlockCategory.SOCIAL to ExactSuffixMatcher(BlockCategoryFixtures.SOCIAL),
        ),
        safeSearch = safeSearch,
    )
}
