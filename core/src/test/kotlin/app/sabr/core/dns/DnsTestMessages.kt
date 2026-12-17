package app.sabr.core.dns

import java.io.ByteArrayOutputStream

object DnsTestMessages {

    fun query(name: String, type: Int): ByteArray = DnsMessageWriter.newQuery(DomainName.parse(name)!!, type)

    fun response(query: ByteArray, records: List<TestRecord>, responseCode: Int = DnsResponseCode.NO_ERROR): ByteArray {
        val parsed = DnsMessageReader.readQuery(query)!!
        return ByteArrayOutputStream().apply {
            short(parsed.id)
            short(0x8180 or responseCode)
            short(1)
            short(records.size)
            short(0)
            short(0)
            write(query, 12, query.size - 12)
            records.forEach { record ->
                short(0xC00C)
                short(record.type)
                short(1)
                short(0)
                short(record.ttl)
                val data = record.data ?: encodeName(record.canonicalName!!)
                short(data.size)
                write(data)
            }
        }.toByteArray()
    }

    fun encodeName(name: String): ByteArray = ByteArrayOutputStream().apply {
        name.split('.').forEach { label ->
            write(label.length)
            write(label.toByteArray())
        }
        write(0)
    }.toByteArray()

    private fun ByteArrayOutputStream.short(value: Int) {
        write(value ushr 8 and 0xFF)
        write(value and 0xFF)
    }

    data class TestRecord(val type: Int, val data: ByteArray? = null, val canonicalName: String? = null, val ttl: Int = 60)
}
