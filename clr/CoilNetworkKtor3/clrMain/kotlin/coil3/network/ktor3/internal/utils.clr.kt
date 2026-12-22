package coil3.network.ktor3.internal

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import okio.BufferedSink
import okio.FileSystem
import okio.Path

internal actual suspend fun ByteReadChannel.writeTo(sink: BufferedSink) {
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = readAvailable(buffer, 0, buffer.size)
        if (count < 0) break
        sink.write(buffer, 0, count)
    }
}

internal actual suspend fun ByteReadChannel.writeTo(fileSystem: FileSystem, path: Path) {
    fileSystem.write(path) {
        writeTo(this)
    }
}
