package app.sabr.blocklist

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicSuffixListTest {

    private val list = PublicSuffixList.parse(
        """
        // ===BEGIN ICANN DOMAINS===
        com
        cz
        co.cz
        jp
        tochigi.jp
        *.kawasaki.jp
        !city.kawasaki.jp
        公司.cn

        // ===BEGIN PRIVATE DOMAINS===
        // ngrok : https://ngrok.com
        ngrok.io
        *.compute-1.amazonaws.com
        """.trimIndent(),
    )

    @Test
    fun `listed rules are public suffixes`() {
        listOf("co.cz", "tochigi.jp", "ngrok.io", "com").forEach { assertTrue(it, list.isPublicSuffix(it)) }
    }

    @Test
    fun `registered sites under a suffix are not public suffixes`() {
        listOf("example.co.cz", "city.utsunomiya.tochigi.jp", "abc.ngrok.io", "example.com").forEach {
            assertFalse(it, list.isPublicSuffix(it))
        }
    }

    @Test
    fun `wildcard rules make every direct child a public suffix`() {
        assertTrue(list.isPublicSuffix("anything.kawasaki.jp"))
        assertTrue(list.isPublicSuffix("ec2-1-2-3-4.compute-1.amazonaws.com"))
        assertFalse(list.isPublicSuffix("site.anything.kawasaki.jp"))
    }

    @Test
    fun `exception rules override wildcards`() {
        assertFalse(list.isPublicSuffix("city.kawasaki.jp"))
    }

    @Test
    fun `every top-level domain is a public suffix even when unlisted`() {
        assertTrue(list.isPublicSuffix("xxx"))
    }

    @Test
    fun `internationalised rules are compared in their ASCII form`() {
        assertTrue(list.isPublicSuffix("xn--55qx5d.cn"))
    }

    @Test(expected = IntegrityException::class)
    fun `an unreadable rule fails instead of being skipped`() {
        PublicSuffixList.parse("com\nbad..rule\n")
    }

    @Test(expected = IntegrityException::class)
    fun `an empty list fails`() {
        PublicSuffixList.parse("// nothing here\n")
    }
}
