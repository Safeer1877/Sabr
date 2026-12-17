package app.sabr.blocklist

import app.sabr.core.blocklist.GolombCodedSet
import app.sabr.core.blocklist.GolombDomainMatcher
import app.sabr.core.dns.DomainName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer

class BlocklistCompilerTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private val upstream = mapOf(
        "https://lists.test/adult.txt" to "adult.example\nco.cz\nshop.co.cz\nsex.hu\n",
        "https://lists.test/bypass.txt" to "ngrok.io\nproxy.example\n",
        "https://lists.test/psl.dat" to "com\nexample\ncz\nco.cz\nio\nngrok.io\nhu\nsex.hu\nuk\nco.uk\n",
    )

    private val fetcher = SourceFetcher { source -> upstream.getValue(source.url) }

    private val allSources = """
        adult 00 https://lists.test/adult.txt
        bypass 00 https://lists.test/bypass.txt
        public-suffix-list 00 https://lists.test/psl.dat
    """.trimIndent()

    private val goodDecisions = "drop adult co.cz\nkeep adult sex.hu\nkeep bypass ngrok.io\n"

    private fun compiler(
        sources: String = allSources,
        decisions: String? = goodDecisions,
        mustNeverBlock: String? = "probe.co.cz\nbbc.co.uk\n",
    ): Pair<BlocklistCompiler, File> {
        val root = temporary.newFolder()
        val curated = File(root, "curated").apply { mkdirs() }
        listOf("safesearch.txt", "resolver-routes.txt", "unlockable.txt").forEach { File(curated, it).writeText("") }
        File(curated, "social.txt").writeText("social.example\n")
        decisions?.let { File(curated, PublicSuffixGuard.DECISIONS_FILE).writeText(it) }
        mustNeverBlock?.let { File(curated, BlocklistCompiler.NEVER_BLOCK_FILE).writeText(it) }
        val sourcesFile = File(root, "sources.txt").apply { writeText(sources) }
        val output = File(root, "output")
        return BlocklistCompiler(sourcesFile, curated, output, fetcher) to output
    }

    private fun matcher(output: File, category: String): GolombDomainMatcher {
        val bytes = File(
            output,
            "${BlocklistCompiler.ASSET_FOLDER}/$category${BlocklistCompiler.SET_EXTENSION}",
        ).readBytes()
        return GolombDomainMatcher(GolombCodedSet.read(ByteBuffer.wrap(bytes)))
    }

    private fun GolombDomainMatcher.blocks(name: String) = matches(DomainName.parse(name)!!)

    @Test
    fun `a dropped public suffix stops blocking its namespace but its listed sites stay blocked`() {
        val (compiler, output) = compiler()
        compiler.compile()
        val adult = matcher(output, "adult")
        assertFalse(adult.blocks("probe.co.cz"))
        assertFalse(adult.blocks("co.cz"))
        assertTrue(adult.blocks("shop.co.cz"))
        assertTrue(adult.blocks("www.shop.co.cz"))
        assertTrue(adult.blocks("adult.example"))
    }

    @Test
    fun `kept public suffixes block their whole namespace`() {
        val (compiler, output) = compiler()
        val compiled = compiler.compile()
        assertTrue(matcher(output, "adult").blocks("anything.sex.hu"))
        assertTrue(matcher(output, "bypass").blocks("tunnel.ngrok.io"))
        assertEquals(listOf("co.cz"), compiled.single { it.name == "adult" }.droppedPublicSuffixes)
    }

    @Test
    fun `an undecided public suffix fails the build and writes nothing`() {
        val (compiler, output) = compiler(decisions = "keep adult sex.hu\nkeep bypass ngrok.io\n")
        assertThrows(PublicSuffixException::class.java) { compiler.compile() }
        assertFalse(output.exists())
    }

    @Test
    fun `a blocked must-never-block name fails the build and writes nothing`() {
        val (compiler, output) = compiler(mustNeverBlock = "probe.co.cz\nlogin.adult.example\n")
        val error = assertThrows(NeverBlockException::class.java) { compiler.compile() }
        assertTrue(error.message!!, error.message!!.contains("adult: login.adult.example"))
        assertFalse(output.exists())
    }

    @Test
    fun `keeping a suffix that a must-never-block name lives under fails the build`() {
        val (compiler, _) = compiler(decisions = "keep adult co.cz\nkeep adult sex.hu\nkeep bypass ngrok.io\n")
        assertThrows(NeverBlockException::class.java) { compiler.compile() }
    }

    @Test
    fun `missing curated safety files fail the build`() {
        assertThrows(IntegrityException::class.java) { compiler(decisions = null).first.compile() }
        assertThrows(IntegrityException::class.java) { compiler(mustNeverBlock = null).first.compile() }
        assertThrows(NeverBlockException::class.java) { compiler(mustNeverBlock = "# empty\n").first.compile() }
    }

    @Test
    fun `the public suffix list must be pinned exactly once`() {
        val withoutList = allSources.lines().filterNot { it.startsWith("public-suffix-list") }.joinToString("\n")
        assertThrows(PublicSuffixException::class.java) { compiler(sources = withoutList).first.compile() }
    }

    @Test
    fun `an unknown source category fails instead of being ignored`() {
        assertThrows(IllegalArgumentException::class.java) {
            compiler(sources = "$allSources\nadlt 00 https://lists.test/adult.txt").first.compile()
        }
    }

    @Test
    fun `the repository pins the public suffix list and has a must-never-block list`() {
        val sources = PinnedSource.parseAll(File("../blocklists/sources.txt").readText())
        val psl = sources.single { it.category == BlocklistCompiler.PUBLIC_SUFFIX_CATEGORY }
        assertTrue(
            psl.url,
            psl.url.matches(Regex("https://raw\\.githubusercontent\\.com/publicsuffix/list/[0-9a-f]{40}/.+")),
        )
        assertEquals(64, psl.sha256.length)
        val mustNeverBlock = DomainListParser.parse(
            File("../blocklists/curated/${BlocklistCompiler.NEVER_BLOCK_FILE}").readText(),
        )
        assertTrue(mustNeverBlock.containsAll(listOf("sabr-probe.co.cz", "sabr-probe.city.tochigi.jp")))
    }
}
