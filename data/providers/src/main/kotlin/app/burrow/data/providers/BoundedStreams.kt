package app.burrow.data.providers

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** InputStream.readNBytes is not available on all supported Android versions. */
internal fun InputStream.readAtMost(limit: Int): ByteArray {
    require(limit >= 0)
    val result = ByteArrayOutputStream(minOf(limit, 8_192))
    val buffer = ByteArray(minOf(limit, 8_192))
    while (result.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - result.size()))
        if (count < 0) break
        if (count == 0) continue
        result.write(buffer, 0, count)
    }
    return result.toByteArray()
}
