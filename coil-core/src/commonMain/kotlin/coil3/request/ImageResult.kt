package coil3.request

import coil3.Image
import coil3.ImageLoader
import coil3.annotation.Poko
import coil3.decode.DataSource
import coil3.memory.MemoryCache

/**
 * Represents the result of an executed [ImageRequest].
 *
 * @see ImageLoader.enqueue
 * @see ImageLoader.execute
 */
sealed interface ImageResult {
    val image: Image?
    val request: ImageRequest
}

/**
 * Indicates that the request completed successfully.
 */
@Poko
class SuccessResult(
    /**
     * The success drawable.
     */
    override val image: Image,

    /**
     * The request that was executed to create this result.
     */
    override val request: ImageRequest,

    /**
     * The data source that the image was loaded from.
     */
    val dataSource: DataSource = DataSource.MEMORY,

    /**
     * The cache key for the image in the memory cache.
     * It is 'null' if the image was not written to the memory cache.
     */
    val memoryCacheKey: MemoryCache.Key? = null,

    /**
     * The cache key for the image in the disk cache.
     * It is 'null' if the image was not written to the disk cache.
     */
    val diskCacheKey: String? = null,

    /**
     * 'true' if the image is sampled (i.e. loaded into memory at less than its original size).
     */
    val isSampled: Boolean = false,

    /**
     * 'true' if [ImageRequest.placeholderMemoryCacheKey] was present in the memory cache.
     */
    val isPlaceholderCached: Boolean = false,
) : ImageResult {

    fun copy(
        image: Image = this.image,
        request: ImageRequest = this.request,
        dataSource: DataSource = this.dataSource,
        memoryCacheKey: MemoryCache.Key? = this.memoryCacheKey,
        diskCacheKey: String? = this.diskCacheKey,
        isSampled: Boolean = this.isSampled,
        isPlaceholderCached: Boolean = this.isPlaceholderCached,
    ) = SuccessResult(
        image = image,
        request = request,
        dataSource = dataSource,
        memoryCacheKey = memoryCacheKey,
        diskCacheKey = diskCacheKey,
        isSampled = isSampled,
        isPlaceholderCached = isPlaceholderCached,
    )

    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is SuccessResult &&
            image == other.image &&
            request == other.request &&
            dataSource == other.dataSource &&
            memoryCacheKey == other.memoryCacheKey &&
            diskCacheKey == other.diskCacheKey &&
            isSampled == other.isSampled &&
            isPlaceholderCached == other.isPlaceholderCached
    }

    override fun hashCode(): Int {
        var result = image.hashCode()
        result = 31 * result + request.hashCode()
        result = 31 * result + dataSource.hashCode()
        result = 31 * result + memoryCacheKey.hashCode()
        result = 31 * result + diskCacheKey.hashCode()
        result = 31 * result + isSampled.hashCode()
        result = 31 * result + isPlaceholderCached.hashCode()
        return result
    }

    override fun toString(): String = "SuccessResult(" +
        "image=$image, " +
        "request=$request, " +
        "dataSource=$dataSource, " +
        "memoryCacheKey=$memoryCacheKey, " +
        "diskCacheKey=$diskCacheKey, " +
        "isSampled=$isSampled, " +
        "isPlaceholderCached=$isPlaceholderCached)"
}

/**
 * Indicates that an error occurred while executing the request.
 */
@Poko
class ErrorResult(
    /**
     * The error drawable.
     */
    override val image: Image?,

    /**
     * The request that was executed to create this result.
     */
    override val request: ImageRequest,

    /**
     * The error that failed the request.
     */
    val throwable: Throwable,
) : ImageResult {

    fun copy(
        image: Image? = this.image,
        request: ImageRequest = this.request,
        throwable: Throwable = this.throwable,
    ) = ErrorResult(
        image = image,
        request = request,
        throwable = throwable,
    )

    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is ErrorResult &&
            image == other.image &&
            request == other.request &&
            throwable == other.throwable
    }

    override fun hashCode(): Int {
        var result = image.hashCode()
        result = 31 * result + request.hashCode()
        result = 31 * result + throwable.hashCode()
        return result
    }

    override fun toString(): String = "ErrorResult(" +
        "image=$image, " +
        "request=$request, " +
        "throwable=$throwable)"
}
