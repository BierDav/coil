package coil3.fetch

import coil3.Image
import coil3.annotation.Poko
import coil3.decode.DataSource
import coil3.decode.Decoder
import coil3.decode.ImageSource

/** The result of [Fetcher.fetch]. */
sealed interface FetchResult

/**
 * An [ImageSource] result, which will be consumed by a relevant [Decoder].
 *
 * @param source The [ImageSource] to read from.
 * @param mimeType An optional MIME type for the [source].
 * @param dataSource The source that [source] was fetched from.
 */
@Poko
class SourceFetchResult(
    val source: ImageSource,
    val mimeType: String?,
    val dataSource: DataSource,
) : FetchResult {
    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is SourceFetchResult &&
            source == other.source &&
            mimeType == other.mimeType &&
            dataSource == other.dataSource
    }

    override fun hashCode(): Int {
        var result = source.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + dataSource.hashCode()
        return result
    }

    override fun toString(): String = "SourceFetchResult(" +
        "source=$source, " +
        "mimeType=$mimeType, " +
        "dataSource=$dataSource)"
}

/**
 * An [Image] result. Return this from a [Fetcher] if its data cannot
 * be converted into an [ImageSource].
 *
 * @param image The fetched [Image].
 * @param isSampled 'true' if [image] is sampled (i.e. loaded into memory
 *  at less than its original size).
 * @param dataSource The source that [image] was fetched from.
 */
@Poko
class ImageFetchResult(
    val image: Image,
    val isSampled: Boolean,
    val dataSource: DataSource,
) : FetchResult {
    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is ImageFetchResult &&
            image == other.image &&
            isSampled == other.isSampled &&
            dataSource == other.dataSource
    }

    override fun hashCode(): Int {
        var result = image.hashCode()
        result = 31 * result + isSampled.hashCode()
        result = 31 * result + dataSource.hashCode()
        return result
    }

    override fun toString(): String = "ImageFetchResult(" +
        "image=$image, " +
        "isSampled=$isSampled, " +
        "dataSource=$dataSource)"
}
