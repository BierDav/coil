package coil3.request

import coil3.Extras
import coil3.PlatformContext
import coil3.annotation.Poko
import coil3.decode.Decoder
import coil3.fetch.Fetcher
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import coil3.util.defaultFileSystem
import okio.FileSystem

/**
 * A set of configuration options for fetching and decoding an image.
 *
 * [Fetcher]s and [Decoder]s should respect these options as best as possible.
 */
@Poko
class Options(
    /**
     * The [PlatformContext] used to execute this request.
     */
    val context: PlatformContext,

    /**
     * The requested output size for the image request.
     */
    val size: Size = Size.ORIGINAL,

    /**
     * The scaling algorithm for how to fit the source image's dimensions into the target's
     * dimensions.
     */
    val scale: Scale = Scale.FIT,

    /**
     * [Precision.EXACT] if the output image needs to fit/fill the target's dimensions exactly.
     *
     * For instance, if [Precision.INEXACT] `BitmapFactoryDecoder` will not decode an image at a
     * larger size than its source dimensions as an optimization.
     */
    val precision: Precision = Precision.EXACT,

    /**
     * The cache key to use when persisting images to the disk cache or 'null' if the component can
     * compute its own.
     */
    val diskCacheKey: String? = null,

    /**
     * The [FileSystem] that will be used to perform any disk read/write operations.
     */
    val fileSystem: FileSystem = defaultFileSystem(),

    /**
     * Determines if this request is allowed to read/write from/to memory.
     */
    val memoryCachePolicy: CachePolicy = CachePolicy.ENABLED,

    /**
     * Determines if this request is allowed to read/write from/to disk.
     */
    val diskCachePolicy: CachePolicy = CachePolicy.ENABLED,

    /**
     * Determines if this request is allowed to read from the network.
     */
    val networkCachePolicy: CachePolicy = CachePolicy.ENABLED,

    /**
     * Extras that are used to configure/extend an image loader's base functionality.
     */
    val extras: Extras = Extras.EMPTY,
) {

    fun copy(
        context: PlatformContext = this.context,
        size: Size = this.size,
        scale: Scale = this.scale,
        precision: Precision = this.precision,
        diskCacheKey: String? = this.diskCacheKey,
        fileSystem: FileSystem = this.fileSystem,
        memoryCachePolicy: CachePolicy = this.memoryCachePolicy,
        diskCachePolicy: CachePolicy = this.diskCachePolicy,
        networkCachePolicy: CachePolicy = this.networkCachePolicy,
        extras: Extras = this.extras,
    ) = Options(
        context = context,
        size = size,
        scale = scale,
        precision = precision,
        diskCacheKey = diskCacheKey,
        fileSystem = fileSystem,
        memoryCachePolicy = memoryCachePolicy,
        diskCachePolicy = diskCachePolicy,
        networkCachePolicy = networkCachePolicy,
        extras = extras,
    )

    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is Options &&
            context == other.context &&
            size == other.size &&
            scale == other.scale &&
            precision == other.precision &&
            diskCacheKey == other.diskCacheKey &&
            fileSystem == other.fileSystem &&
            memoryCachePolicy == other.memoryCachePolicy &&
            diskCachePolicy == other.diskCachePolicy &&
            networkCachePolicy == other.networkCachePolicy &&
            extras == other.extras
    }

    override fun hashCode(): Int {
        var result = context.hashCode()
        result = 31 * result + size.hashCode()
        result = 31 * result + scale.hashCode()
        result = 31 * result + precision.hashCode()
        result = 31 * result + diskCacheKey.hashCode()
        result = 31 * result + fileSystem.hashCode()
        result = 31 * result + memoryCachePolicy.hashCode()
        result = 31 * result + diskCachePolicy.hashCode()
        result = 31 * result + networkCachePolicy.hashCode()
        result = 31 * result + extras.hashCode()
        return result
    }

    override fun toString(): String = "Options(" +
        "context=$context, " +
        "size=$size, " +
        "scale=$scale, " +
        "precision=$precision, " +
        "diskCacheKey=$diskCacheKey, " +
        "fileSystem=$fileSystem, " +
        "memoryCachePolicy=$memoryCachePolicy, " +
        "diskCachePolicy=$diskCachePolicy, " +
        "networkCachePolicy=$networkCachePolicy, " +
        "extras=$extras)"
}
