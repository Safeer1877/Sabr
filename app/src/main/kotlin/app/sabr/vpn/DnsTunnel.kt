package app.sabr.vpn

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import app.sabr.core.filter.DnsResponder
import app.sabr.core.filter.QueryGate
import app.sabr.core.packet.UdpPacketCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.FileDescriptor

class DnsTunnel(
    private val tunnel: ParcelFileDescriptor,
    private val responder: DnsResponder,
    workers: CoroutineScope,
    private val filterReady: Job,
    private val gate: QueryGate,
    private val onUnexpectedStop: (Throwable?) -> Unit,
) {
    /** This session's queries only, so stopping the session cancels its backlog too. */
    private val queries = CoroutineScope(workers.coroutineContext + SupervisorJob(workers.coroutineContext[Job]))
    private val wakePipe: Array<FileDescriptor> = Os.pipe()
    private val writeLock = Any()

    @Volatile
    private var isRunning = true

    fun run() {
        val failure = runCatching { pumpPackets() }.exceptionOrNull()
        if (isRunning) onUnexpectedStop(failure)
    }

    private fun pumpPackets() {
        val tunnelPoll = pollFor(tunnel.fileDescriptor)
        val wakePoll = pollFor(wakePipe[0])
        val buffer = ByteArray(MAX_PACKET_BYTES)
        while (isRunning && awaitPacket(tunnelPoll, wakePoll)) {
            if (tunnelPoll.revents.toInt() and OsConstants.POLLIN != 0) readPacket(buffer)
        }
    }

    fun stop() {
        isRunning = false
        queries.cancel()
        runCatching { Os.write(wakePipe[1], WAKE_SIGNAL, 0, WAKE_SIGNAL.size) }
    }

    fun release() {
        wakePipe.forEach { runCatching { Os.close(it) } }
    }

    private fun awaitPacket(tunnelPoll: StructPollfd, wakePoll: StructPollfd): Boolean {
        tunnelPoll.revents = 0
        wakePoll.revents = 0
        try {
            Os.poll(arrayOf(tunnelPoll, wakePoll), NO_TIMEOUT)
        } catch (error: ErrnoException) {
            if (error.errno != OsConstants.EINTR) throw error
        }
        val tunnelFailed = tunnelPoll.revents.toInt() and (OsConstants.POLLERR or OsConstants.POLLHUP) != 0
        return wakePoll.revents.toInt() == 0 && !tunnelFailed
    }

    private fun readPacket(buffer: ByteArray) {
        val length = try {
            Os.read(tunnel.fileDescriptor, buffer, 0, buffer.size)
        } catch (error: ErrnoException) {
            if (error.errno != OsConstants.EAGAIN) throw error
            return
        }
        val datagram = UdpPacketCodec.readUdp(buffer, length) ?: return
        if (datagram.destinationPort != UpstreamDnsResolver.DNS_PORT) return
        val ticket = gate.tryAdmit() ?: return
        queries.launch {
            filterReady.join()
            if (gate.isStale(ticket)) return@launch
            responder.respond(datagram.payload)?.let { answer -> write(UdpPacketCodec.buildReply(datagram, answer)) }
        }.invokeOnCompletion { gate.release(ticket) }
    }

    private fun write(packet: ByteArray) = synchronized(writeLock) {
        runCatching { Os.write(tunnel.fileDescriptor, packet, 0, packet.size) }
    }

    private fun pollFor(descriptor: FileDescriptor): StructPollfd = StructPollfd().apply {
        fd = descriptor
        events = OsConstants.POLLIN.toShort()
    }

    private companion object {
        const val MAX_PACKET_BYTES = 32_767
        const val NO_TIMEOUT = -1
        val WAKE_SIGNAL = byteArrayOf(1)
    }
}
