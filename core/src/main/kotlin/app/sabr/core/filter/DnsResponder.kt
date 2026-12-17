package app.sabr.core.filter

import app.sabr.core.dns.DnsMessageReader
import app.sabr.core.dns.DnsMessageWriter
import app.sabr.core.dns.DnsQuery
import app.sabr.core.dns.DomainName

fun interface UpstreamExchange {
    fun exchange(message: ByteArray): ByteArray?
}

fun interface BlockListener {
    fun onBlocked(reason: BlockReason)
}

class DnsResponder(
    private val decider: DnsQueryDecider,
    private val upstream: UpstreamExchange,
    private val blockListener: BlockListener,
) {

    fun respond(message: ByteArray): ByteArray? {
        val query = DnsMessageReader.readQuery(message) ?: return null
        return when (val decision = decider.decide(query.name, query.type)) {
            is DnsDecision.Block -> block(query, decision.reason)
            DnsDecision.EmptyAnswer -> DnsMessageWriter.emptyAnswer(query)
            DnsDecision.Forward -> forward(query)
            is DnsDecision.SafeRewrite -> rewrite(query, decision.target)
        }
    }

    private fun block(query: DnsQuery, reason: BlockReason): ByteArray {
        blockListener.onBlocked(reason)
        return DnsMessageWriter.nameError(query)
    }

    private fun forward(query: DnsQuery): ByteArray {
        val response = exchangeFor(query, query.bytes) ?: return DnsMessageWriter.serverFailure(query)
        val answers = DnsMessageReader.readAnswers(response) ?: return DnsMessageWriter.serverFailure(query)
        val aliasesBlockedName = answers.any { record -> record.canonicalName?.let(decider::isBlockedAlias) == true }
        return if (aliasesBlockedName) block(query, BlockReason.ADULT) else response
    }

    private fun rewrite(query: DnsQuery, target: DomainName): ByteArray {
        val targetMessage = DnsMessageWriter.newQuery(target, query.type)
        val targetQuery = DnsMessageReader.readQuery(targetMessage) ?: return DnsMessageWriter.serverFailure(query)
        val response = exchangeFor(targetQuery, targetMessage) ?: return DnsMessageWriter.serverFailure(query)
        val answer = DnsMessageReader.addressAnswer(response, query.type) ?: return DnsMessageWriter.serverFailure(query)
        return DnsMessageWriter.addressAnswer(query, answer)
    }

    private fun exchangeFor(query: DnsQuery, message: ByteArray): ByteArray? =
        upstream.exchange(message)?.takeIf { DnsMessageReader.isResponseTo(it, query) }
}
