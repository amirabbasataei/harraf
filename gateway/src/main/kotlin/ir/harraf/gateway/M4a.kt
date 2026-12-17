package ir.harraf.gateway

import java.nio.ByteBuffer

/** Length of an M4A file in seconds, from its `moov/mvhd` box. Null when this is not a readable M4A file. */
fun m4aSeconds(bytes: ByteArray): Double? {
    val moov = findBox(ByteBuffer.wrap(bytes), "moov") ?: return null
    val header = findBox(moov, "mvhd") ?: return null
    // Version and flags, then creation and modification time, then timescale and duration.
    val long = header.remaining() >= 32 && header.get(header.position()).toInt() == 1
    if (!long && header.remaining() < 20) return null
    val start = header.position()
    val timescale = header.getInt(start + if (long) 20 else 12).toUInt().toDouble()
    val duration = if (long) header.getLong(start + 24).toDouble() else header.getInt(start + 16).toUInt().toDouble()
    return (duration / timescale).takeIf { timescale > 0 && duration > 0 }
}

/** The content of the first box of this [type], without its header. */
private fun findBox(boxes: ByteBuffer, type: String): ByteBuffer? {
    var position = boxes.position()
    while (boxes.limit() - position >= 8) {
        val available = (boxes.limit() - position).toLong()
        var headerSize = 8
        var size = boxes.getInt(position).toUInt().toLong()
        if (size == 1L) {
            if (available < 16) return null
            headerSize = 16
            size = boxes.getLong(position + 8)
        } else if (size == 0L) {
            size = available
        }
        if (size < headerSize || size > available) return null
        val name = String(ByteArray(4) { boxes.get(position + 4 + it) }, Charsets.ISO_8859_1)
        if (name == type) {
            return boxes.duplicate().apply {
                limit(position + size.toInt())
                position(position + headerSize)
            }
        }
        position += size.toInt()
    }
    return null
}
