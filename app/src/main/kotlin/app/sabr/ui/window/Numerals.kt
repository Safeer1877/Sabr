package app.sabr.ui.window

import java.util.Locale

/**
 * The window holds sculpted digits in the Latin, Arabic and Urdu forms. Any other digits become Latin
 * ones, and whatever a phone writes between hours and minutes becomes a colon.
 */
fun sculpted(text: String): String = text.map { character ->
    when (character) {
        in '0'..'9', in ARABIC_ZERO..ARABIC_ZERO + LAST, in URDU_ONLY -> character
        // The other Urdu digits look the same as the Arabic ones.
        in URDU_ZERO..URDU_ZERO + LAST -> ARABIC_ZERO + (character - URDU_ZERO)
        else -> if (character.isDigit()) '0' + Character.getNumericValue(character) else ':'
    }
}.joinToString("")

/** [number] in the digits of the user's language. */
fun sculpted(number: Int): String = sculpted(String.format(Locale.getDefault(), "%d", number))

/** Only the hours and minutes of a [clock] time, without "AM", "PM" or direction marks around them. */
fun sculptedTime(clock: String): String =
    clock.split(NOT_DIGITS).filter(String::isNotEmpty).joinToString(":") { sculpted(it) }

private val NOT_DIGITS = Regex("[^\\p{Nd}]+")
private const val ARABIC_ZERO = '\u0660'
private const val URDU_ZERO = '\u06F0'
private const val URDU_ONLY = "\u06F4\u06F5\u06F6\u06F7"
private const val LAST = 9
