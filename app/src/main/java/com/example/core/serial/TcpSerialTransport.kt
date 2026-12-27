package com.example.core.serial

import com.example.core.model.TransportKind
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

class TcpSerialTransport private constructor(
    private val socket: Socket,
    override val deviceLabel: String
) : SerialTransport {
    override val kind = TransportKind.WIFI
    override val driverName = "TCP"
    override val baudRate = 0
    private val lines = Channel<String>(Channel.UNLIMITED)
    private val lost = Channel<String>(Channel.UNLIMITED)
    override val incomingLines: Flow<String> = lines.receiveAsFlow()
    override val disconnectEvents: Flow<String> = lost.receiveAsFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var closed = false

    init {
        scope.launch {
            try {
                socket.getInputStream().bufferedReader().forEachLine {
                    if (it.isNotBlank()) lines.trySend(it.trim())
                }
            } catch (e: java.io.IOException) {
            } finally {
                if (!closed) lost.trySend("ارتباط وای‌فای قطع شد")
            }
        }
    }

    override suspend fun writeLine(line: String) = withContext(Dispatchers.IO) {
        val out = socket.getOutputStream()
        out.write((line.trim() + "\n").toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        closed = true
        runCatching { socket.close() }
        scope.cancel()
    }

    companion object {
        suspend fun open(host: String, port: Int): TcpSerialTransport = withContext(Dispatchers.IO) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(host, port), 5000)
            } catch (e: Exception) {
                socket.close()
                throw e
            }
            TcpSerialTransport(socket, "$host:$port")
        }

        suspend fun scan(port: Int): String? = withContext(Dispatchers.IO) {
            val local = NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.name.startsWith("wlan") }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull()?.hostAddress ?: return@withContext null
            val prefix = local.substringBeforeLast('.')
            (1..254).map { n ->
                async {
                    val host = "$prefix.$n"
                    val ok = host != local && runCatching {
                        Socket().use { it.connect(InetSocketAddress(host, port), 600) }
                    }.isSuccess
                    if (ok) host else null
                }
            }.awaitAll().filterNotNull().firstOrNull()
        }
    }
}
