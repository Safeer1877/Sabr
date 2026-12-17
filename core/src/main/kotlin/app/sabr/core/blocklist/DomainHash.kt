package app.sabr.core.blocklist

object DomainHash {
    private const val FNV_OFFSET_BASIS = -0x340d631b7bdddcdbL
    private const val FNV_PRIME = 0x100000001b3L
    private const val MIX_SHIFT = 33
    private const val MIX_MULTIPLIER_A = -0xae502812aa7333L
    private const val MIX_MULTIPLIER_B = -0x3b314601e57a13adL

    fun of(domain: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (character in domain) {
            hash = (hash xor character.code.toLong()) * FNV_PRIME
        }
        return finalize(hash)
    }

    private fun finalize(value: Long): Long {
        var mixed = value xor (value ushr MIX_SHIFT)
        mixed *= MIX_MULTIPLIER_A
        mixed = mixed xor (mixed ushr MIX_SHIFT)
        mixed *= MIX_MULTIPLIER_B
        return mixed xor (mixed ushr MIX_SHIFT)
    }
}
