@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.net

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * ترميز Protocol Buffers الأدنى الذي تحتاجه بروتوكولات التلفاز (أعداد varint وحقول بطول).
 * أصغر من مكتبة protobuf كاملة، ويكفي رسائل صغيرة معروفة الحقول.
 */
object Proto {
    private const val VARINT = 0
    private const val LENGTH = 2
    private const val MAX_FRAME = 64 * 1024

    class Writer {
        private val out = ByteArrayOutputStream()

        fun int(field: Int, value: Long) = apply {
            tag(field, VARINT)
            raw(value)
        }

        fun bytes(field: Int, value: ByteArray) = apply {
            tag(field, LENGTH)
            raw(value.size.toLong())
            out.write(value)
        }

        fun string(field: Int, value: String) = bytes(field, value.toByteArray())

        fun message(field: Int, value: Writer) = bytes(field, value.toByteArray())

        fun toByteArray(): ByteArray = out.toByteArray()

        private fun tag(field: Int, type: Int) = raw(((field shl 3) or type).toLong())

        private fun raw(value: Long) = out.write(varint(value))
    }

    fun varint(value: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return out.toByteArray()
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }

    /** الحقول المقروءة: رقم الحقل ← قائمة قيمه (Long لـ varint، ByteArray للحقول بطول). */
    class Message(val fields: Map<Int, List<Any>>) {
        fun int(field: Int): Long? = fields[field]?.firstOrNull() as? Long
        fun bytes(field: Int): ByteArray? = fields[field]?.firstOrNull() as? ByteArray
        fun nested(field: Int): Message? = bytes(field)?.let(::parse)
        fun has(field: Int) = fields.containsKey(field)
    }

    fun parse(data: ByteArray): Message {
        val fields = mutableMapOf<Int, MutableList<Any>>()
        var i = 0
        fun read(): Long {
            var shift = 0
            var result = 0L
            while (true) {
                if (i >= data.size || shift > 63) throw IOException("bad varint")
                val b = data[i++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
        }
        while (i < data.size) {
            val key = read()
            val field = (key ushr 3).toInt()
            when ((key and 7).toInt()) {
                VARINT -> fields.getOrPut(field) { mutableListOf() } += read()

                LENGTH -> {
                    val len = read().toInt()
                    if (len < 0 || i + len > data.size) throw IOException("bad length")
                    fields.getOrPut(field) { mutableListOf() } += data.copyOfRange(i, i + len)
                    i += len
                }

                else -> throw IOException("unsupported wire type")
            }
        }
        return Message(fields)
    }

    /** رسالة مسبوقة بطولها (varint)، كما يرسلها تلفاز Android. */
    fun frame(message: ByteArray): ByteArray = varint(message.size.toLong()) + message

    fun readFrame(input: InputStream): ByteArray {
        var shift = 0
        var len = 0
        while (true) {
            val b = input.read()
            // انقطاع، أو طول أطول من 4 بايتات، أو أكبر من الحد: كلها إطار غير صالح
            if (b < 0 || shift > 28) throw IOException("bad frame")
            len = len or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        if (len > MAX_FRAME) throw IOException("frame too large")
        val data = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = input.read(data, read, len - read)
            if (n < 0) throw IOException("bad frame")
            read += n
        }
        return data
    }
}
