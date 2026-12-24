package app.sabr.guard

import android.content.res.AssetManager
import app.sabr.core.guard.SearchTerms
import app.sabr.core.guard.ShortVideoRules

/** The guard's rule files. They are data, so a change is easy to read and is covered by unit tests. */
open class GuardRules(private val assets: AssetManager) {

    open val shortVideos: ShortVideoRules by lazy { ShortVideoRules.parse(text("short-video.txt")) }
    val searchTerms: SearchTerms by lazy { SearchTerms.parse(text("search-terms.txt")) }

    /** Browser package to the names of the views that can hold its address. */
    open val addressBars: Map<String, List<String>> by lazy {
        text("browsers.txt").lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .map { it.split(whitespace) }
            .groupBy({ it.first() }, { it.last() })
    }

    open fun loadScorer(): PictureScorer = ImageClassifier(assets)

    open fun loadSecondLook(): SecondLook = SecondClassifier(assets)

    private fun text(name: String): String = assets.open("guard/$name").bufferedReader().use { it.readText() }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}
