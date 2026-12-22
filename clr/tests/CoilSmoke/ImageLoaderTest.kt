import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.Path

/** Answers with the URL's last path segment as the body, or with 404 for ".../missing". */
private class FakeNetworkClient : NetworkClient {
    val urls = System.Collections.Concurrent.ConcurrentQueue<String>()

    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (response: NetworkResponse) -> T): T {
        urls.Enqueue(request.url)
        val name = request.url.substringAfterLast('/')
        val headers = NetworkHeaders.Builder().set("Content-Type", "image/fake").build()
        return block(NetworkResponse(if (name == "missing") 404 else 200, headers = headers, body = NetworkResponseBody(Buffer().writeUtf8(name))))
    }
}

/**
 * The whole ImageLoader pipeline without Skia: network fetcher, disk cache, memory cache and interceptors. The
 * decoder turns a body like "20x10" into a [ColorImage] of that size.
 */
@OptIn(ExperimentalCoilApi::class)
fun imageLoaderTest(cacheDirectory: Path, expect: (String, Any?, Any?) -> Unit) = runBlocking {
    val network = FakeNetworkClient()
    val context = PlatformContext.INSTANCE
    fun loader() = ImageLoader.Builder(context)
        .components {
            add(NetworkFetcher.Factory(networkClient = { network }))
            add(Decoder.Factory { result, _, _ ->
                Decoder {
                    val (width, height) = result.source.source().readUtf8().split('x').map { it.toInt() }
                    DecodeResult(ColorImage(color = 1, width = width, height = height, size = 100L), isSampled = false)
                }
            })
        }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(10_000L).build() }
        .diskCache { DiskCache.Builder().directory(cacheDirectory).maxSizeBytes(1024L * 1024).build() }
        .build()

    fun request(name: String) = ImageRequest.Builder(context).data("https://images.test/$name").build()
    fun describe(result: Any?) = when (result) {
        is SuccessResult -> "${result.image.width}x${result.image.height} from ${result.dataSource}"
        is ErrorResult -> "error ${result.throwable.stackTraceToString()}"
        else -> "$result"
    }

    val first = loader()
    expect("load from the network", describe(first.execute(request("20x10"))), "20x10 from NETWORK")
    expect("load from the memory cache", describe(first.execute(request("20x10"))), "20x10 from MEMORY_CACHE")
    expect("HTTP error", (first.execute(request("missing")) as? ErrorResult)?.throwable?.message?.contains("404"), true)
    expect("decoder error", first.execute(request("broken")) is ErrorResult, true)
    val sizes = (1..30).map { async { describe(first.execute(request("${it}x1"))) } }.awaitAll()
    expect("30 loads at once", sizes, (1..30).map { "${it}x1 from NETWORK" })
    first.shutdown()

    network.urls.Clear()
    val second = loader()
    expect("load from the disk cache", describe(second.execute(request("20x10"))), "20x10 from DISK")
    expect("no request for a cached image", network.urls.Count, 0)
    second.shutdown()
}
