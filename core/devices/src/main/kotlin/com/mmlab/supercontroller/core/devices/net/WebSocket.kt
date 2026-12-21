@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.net

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * عميل WebSocket صغير (RFC 6455) لأجهزة الشبكة المحلية: نص فقط، مع ping/pong والإغلاق.
 * أصغر من مكتبة كاملة، ويعمل فوق [LanSocket] فيبقى حارس الشبكة المحلية وتثبيت الشهادة.
 */
class WebSocket private constructor(private val socket: Socket) : Closeable {
    private val input = DataInputStream(socket.getInputStream().buffered())
    private val output: OutputStream = socket.getOutputStream()
    private val random = SecureRandom()

    fun sendText(text: String) = send(OP_TEXT, text.toByteArray())

    /** الرسالة النصية التالية، أو null عند إغلاق الطرف الآخر. ترمي SocketTimeoutException عند انتهاء المهلة. */
    fun receiveText(): String? {
        val message = ByteArrayOutputStream()
        while (true) {
            val b0 = input.readUnsignedByte()
            val b1 = input.readUnsignedByte()
            val op = b0 and 0x0F
            var len = (b1 and 0x7F).toLong()
            if (len == LEN_16) {
                len = input.readUnsignedShort().toLong()
            } else if (len == LEN_64) {
                len = input.readLong()
            }
            if (len < 0 || len > MAX_MESSAGE) throw IOException("frame too large")
            val mask = if (b1 and 0x80 != 0) ByteArray(MASK_SIZE).also { input.readFully(it) } else null
            val payload = ByteArray(len.toInt()).also { input.readFully(it) }
            if (mask != null) payload.indices.forEach { payload[it] = (payload[it].toInt() xor mask[it % MASK_SIZE].toInt()).toByte() }
            when (op) {
                OP_CLOSE -> return null

                OP_PING -> send(OP_PONG, payload)

                OP_PONG -> Unit

                else -> {
                    message.write(payload)
                    if (message.size() > MAX_MESSAGE) throw IOException("message too large")
                    if (b0 and FIN != 0) return message.toString(Charsets.UTF_8.name())
                }
            }
        }
    }

    // إطارات العميل مقنّعة دائمًا كما يتطلب المعيار
    @Synchronized
    private fun send(op: Int, data: ByteArray) {
        val out = ByteArrayOutputStream()
        out.write(FIN or op)
        when {
            data.size < LEN_16 -> out.write(0x80 or data.size)

            data.size <= 0xFFFF -> {
                out.write(0x80 or LEN_16.toInt())
                out.write(data.size shr 8)
                out.write(data.size and 0xFF)
            }

            else -> {
                out.write(0x80 or LEN_64.toInt())
                repeat(8) { i -> out.write(((data.size.toLong() shr (56 - 8 * i)) and 0xFF).toInt()) }
            }
        }
        val mask = ByteArray(MASK_SIZE).also { random.nextBytes(it) }
        out.write(mask)
        out.write(ByteArray(data.size) { (data[it].toInt() xor mask[it % MASK_SIZE].toInt()).toByte() })
        output.write(out.toByteArray())
        output.flush()
    }

    override fun close() {
        runCatching { send(OP_CLOSE, ByteArray(0)) }
        runCatching { socket.close() }
    }

    companion object {
        private const val FIN = 0x80
        private const val OP_TEXT = 0x1
        private const val OP_CLOSE = 0x8
        private const val OP_PING = 0x9
        private const val OP_PONG = 0xA
        private const val LEN_16 = 126L
        private const val LEN_64 = 127L
        private const val MASK_SIZE = 4
        private const val MAX_MESSAGE = 1L shl 20
        private const val MAX_HEADER_LINE = 8192
        private const val GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

        /** المصافحة على مقبس مفتوح مسبقًا (عادي أو TLS). [path] يبدأ بـ "/". */
        fun handshake(socket: Socket, host: String, port: Int, path: String): WebSocket {
            val key = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })
            val request = "GET $path HTTP/1.1\r\nHost: $host:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n"
            socket.getOutputStream().apply {
                write(request.toByteArray())
                flush()
            }
            val ws = WebSocket(socket)
            val status = ws.readLine()
            if (!status.startsWith("HTTP/1.1 101")) throw IOException("upgrade refused")
            var accept: String? = null
            while (true) {
                val line = ws.readLine()
                if (line.isEmpty()) break
                if (line.startsWith("Sec-WebSocket-Accept:", ignoreCase = true)) accept = line.substringAfter(':').trim()
            }
            if (accept != acceptFor(key)) throw IOException("bad accept")
            return ws
        }

        fun acceptFor(key: String): String = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + GUID).toByteArray()))
    }

    private fun readLine(): String {
        val sb = StringBuilder()
        while (true) {
            val c = input.readUnsignedByte()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
            if (sb.length > MAX_HEADER_LINE) throw IOException("header too long")
        }
    }
}
