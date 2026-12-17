package app.sabr.core.dns

import java.net.IDN
import java.util.Locale

@JvmInline
value class DomainName private constructor(val value: String) {

    fun selfAndParents(): Sequence<String> = generateSequence(value) { current ->
        val separator = current.indexOf(LABEL_SEPARATOR)
        if (separator < 0) null else current.substring(separator + 1)
    }

    fun isSameOrSubdomainOf(parent: String): Boolean =
        value == parent || value.endsWith(LABEL_SEPARATOR + parent)

    override fun toString(): String = value

    companion object {
        private const val LABEL_SEPARATOR = '.'
        private const val MAX_NAME_LENGTH = 253
        private const val MAX_LABEL_LENGTH = 63
        private const val ASCII_LIMIT = 128

        fun parse(raw: String): DomainName? {
            val withoutRoot = raw.trim().removeSuffix(LABEL_SEPARATOR.toString())
            if (withoutRoot.isEmpty() || withoutRoot.length > MAX_NAME_LENGTH) return null
            val ascii = toAscii(withoutRoot) ?: return null
            val normalized = ascii.lowercase(Locale.ROOT)
            val isValid = normalized.length <= MAX_NAME_LENGTH &&
                normalized.split(LABEL_SEPARATOR).all(::isValidLabel)
            return if (isValid) DomainName(normalized) else null
        }

        private fun toAscii(name: String): String? = if (name.all { it.code < ASCII_LIMIT }) {
            name
        } else {
            runCatching { IDN.toASCII(name, IDN.ALLOW_UNASSIGNED) }.getOrNull()
        }

        private fun isValidLabel(label: String): Boolean =
            label.length in 1..MAX_LABEL_LENGTH && label.all(::isHostnameCharacter)

        private fun isHostnameCharacter(character: Char): Boolean =
            character in 'a'..'z' || character in '0'..'9' || character == '-' || character == '_'
    }
}
