// CLR copy of coil-core/src/nonAndroidMain/kotlin/coil3/decode/SkiaImageDecoder.kt with the
// intermediate `expect fun decodeBitmap` replaced by the nativeMain actual (synchronous decode),
// because DotKt compiles a flat common/platform split.
package coil3.decode

import coil3.ImageLoader
import coil3.asImage
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.util.makeFromImage
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image

class SkiaImageDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {

    override suspend fun decode(): DecodeResult {
        // https://github.com/JetBrains/skiko/issues/741
        val bytes = source.source().use { it.readByteArray() }
        return decodeBitmap(options, bytes)
    }

    class Factory : Decoder.Factory {

        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder {
            return SkiaImageDecoder(result.source, options)
        }
    }
}

internal suspend fun decodeBitmap(options: Options, bytes: ByteArray): DecodeResult = decodeBitmapSync(options, bytes)

internal fun decodeBitmapSync(options: Options, bytes: ByteArray): DecodeResult {
    val image = Image.makeFromEncoded(bytes)

    val isSampled: Boolean
    val bitmap: Bitmap
    try {
        bitmap = Bitmap.makeFromImage(image, options)
        bitmap.setImmutable()
        isSampled = bitmap.width < image.width || bitmap.height < image.height
    } finally {
        image.close()
    }

    return DecodeResult(
        image = bitmap.asImage(),
        isSampled = isSampled,
    )
}
