package app.sabr.core.search

import java.text.Normalizer

/**
 * Makes words that mean the same look the same, in English, Arabic and Urdu: without vowel signs, with
 * one form for letters that people type in several ways, and without the commonest endings. It is only
 * used to find a text. What the reader sees is always the text as it was published.
 */
object Words {

    /** The words of [text] in the order they stand in. */
    fun of(text: String): List<String> {
        val words = mutableListOf<String>()
        val word = StringBuilder()
        for (character in Normalizer.normalize(text, Normalizer.Form.NFD)) {
            val letter = fold(character)
            when {
                letter == null -> Unit
                letter.isLetterOrDigit() -> word.append(letter)
                word.isNotEmpty() -> {
                    words += stem(word.toString())
                    word.clear()
                }
            }
        }
        if (word.isNotEmpty()) words += stem(word.toString())
        return words
    }

    /** The words of a question without those that say nothing about what is meant. */
    fun ofQuestion(text: String): List<String> {
        val all = of(text)
        return all.filter { it !in silent }.ifEmpty { all }
    }

    /** Null for a sign that is no letter of its own, such as a vowel sign. */
    private fun fold(character: Char): Char? = when {
        character in APOSTROPHES -> null
        Character.getType(character) == Character.NON_SPACING_MARK.toInt() -> null
        character in ARABIC_FORMS -> ARABIC_FORMS[character]
        else -> character.lowercaseChar()
    }

    private fun stem(word: String): String = if (word[0] in ARABIC) stemArabic(word) else stemLatin(word)

    private fun stemLatin(word: String): String {
        for ((ending, instead) in ENDINGS) {
            if (word.length - ending.length >= SHORTEST_LATIN && word.endsWith(ending)) {
                val rest = word.dropLast(ending.length) + instead
                val isDoubled = instead.isEmpty() && rest[rest.length - 1] == rest[rest.length - 2] && rest.last() !in "lsz"
                return if (isDoubled) rest.dropLast(1) else rest
            }
        }
        return if (word.length > SHORTEST_LATIN) word.removeSuffix("e") else word
    }

    private fun stemArabic(word: String): String {
        if (word in PARENTS) return PARENTS.first()
        val start = ARTICLES.firstOrNull { word.startsWith(it) && word.length - it.length >= 2 }
        val rest = if (start == null) word else word.drop(start.length)
        val end = ARABIC_ENDINGS.firstOrNull { rest.endsWith(it) && rest.length - it.length >= SHORTEST_ARABIC }
        return if (end == null) rest else rest.dropLast(end.length)
    }

    private const val SHORTEST_LATIN = 3
    private const val SHORTEST_ARABIC = 3
    private const val APOSTROPHES = "'’‘ʿʾ`ـ"
    private val ARABIC = '\u0600'..'\u06FF'
    private val ARABIC_FORMS = mapOf(
        'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ى' to 'ی', 'ي' to 'ی', 'ئ' to 'ی', 'ے' to 'ی', 'ؤ' to 'و',
        'ك' to 'ک', 'ة' to 'ه', 'ہ' to 'ه', 'ھ' to 'ه', 'ۃ' to 'ه', 'ۂ' to 'ه', 'ں' to 'ن', 'ء' to null,
    )
    private val ARTICLES = listOf("وال", "بال", "کال", "فال", "ال", "لل")

    /** These begin with letters that look like "and the", but the letters are their own. */
    private val PARENTS = setOf("والد", "والدہ", "والده", "والدین", "والدان", "والدتی", "والدی")
    private val ARABIC_ENDINGS = listOf("هما", "کما", "هم", "هن", "کم", "ها", "نا", "ون", "ین", "ات", "ه")
    private val ENDINGS = listOf(
        "iness" to "y", "ness" to "", "ings" to "", "ing" to "", "ies" to "y", "ied" to "y", "edly" to "",
        "ed" to "", "ers" to "", "ly" to "", "es" to "", "s" to "",
    )

    private val silent: Set<String> = of(
        """
        a an and are am as at be been but by can cannot could do does did dont for from get give had has have he her
        him his how i if in into is isnt it its just me my myself of on or our she should so some than that the their
        them then there these they this those to too us was we were what when where which who why will with would you
        your about after all also always any because being every feel feeling go going help keep like make making more
        much need not now please really stop still tell thing things very want way ways hadith hadiths hadeeth ayah
        verse verses quran islam islamic muslim say says said
        من في على عن الى ما ماذا كيف هل ان انا هو هي هذا هذه ذلك كل مع او لا لم لن قد حديث احاديث اية ايات اريد اشعر
        کا کی کے کو میں ہے ہیں سے پر اور یا نہ نہیں کیا کیسے کیوں مجھے میرا میری میرے ہوں تھا یہ وہ جو تو بھی ہی کر
        کرنا کریں کروں حدیث آیت محسوس چاہتا چاہتی
        """,
    ).toSet()
}
