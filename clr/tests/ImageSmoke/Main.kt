import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.host.ClrComposeHost
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.HttpException
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.svg.SvgDecoder
import coil3.toBitmap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.Path.Companion.toPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.NativeReleaseQueue

private var failures = 0
private fun check(name: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println(if (ok) "ok   $name" else "FAIL $name: expected <$expected> but was <$actual>")
}

private fun file(name: String): ByteArray {
    if (name == "text") return "not an image".encodeToByteArray()
    val bytes = System.IO.File.ReadAllBytes(System.IO.Path.Combine(System.AppContext.BaseDirectory, "images", name))
    return ByteArray(bytes.size) { bytes[it].toByte() }
}

/** Serves the files in images, and "text". */
private class FileNetworkClient : NetworkClient {
    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (response: NetworkResponse) -> T): T {
        delay(20)
        val name = request.url.substringAfterLast('/').substringBefore('?')
        val headers = NetworkHeaders.Builder().set("Content-Type", "application/octet-stream").build()
        return block(NetworkResponse(200, headers = headers, body = NetworkResponseBody(Buffer().write(file(name)))))
    }
}

private fun hex(argb: Int) = argb.toUInt().toString(16).padStart(8, '0')

/** The colours in the middle of the four quarters, with each channel rounded to 0, 80 or ff. */
private fun quarters(bitmap: Bitmap, left: Int = 0, top: Int = 0, width: Int = bitmap.width, height: Int = bitmap.height): String {
    val colors = ArrayList<String>()
    for (y in listOf(height / 4, height * 3 / 4)) for (x in listOf(width / 4, width * 3 / 4)) {
        val argb = bitmap.getColor(left + x, top + y)
        val channels = listOf(24, 16, 8, 0).map { shift -> (argb ushr shift) and 0xff }
        colors.add(channels.joinToString("") { if (it < 0x18) "00" else if (it > 0xe8) "ff" else if (it in 0x70..0x90) "80" else hex(it).takeLast(2) })
    }
    return colors.joinToString(" ")
}

private const val OPAQUE = "ffff0000 ff00ff00 ff0000ff ffffff00"
private const val TRANSLUCENT = "ffff0000 ff00ff00 ff0000ff 80ffff00"

private fun decoding(loader: ImageLoader) = runBlocking {
    fun request(name: String, block: ImageRequest.Builder.() -> Unit = {}) =
        ImageRequest.Builder(PlatformContext.INSTANCE).data("https://images.test/$name").apply(block).build()
    suspend fun load(name: String, block: ImageRequest.Builder.() -> Unit = {}): String = when (val result = loader.execute(request(name, block))) {
        is SuccessResult -> (result.image as BitmapImage).bitmap.let { "${it.width}x${it.height} ${quarters(it)}" }
        is ErrorResult -> result.throwable.stackTraceToString()
    }
    check("PNG", load("quarters.png"), "64x48 $TRANSLUCENT")
    check("WebP", load("quarters.webp"), "64x48 $TRANSLUCENT")
    check("GIF", load("quarters.gif"), "64x48 $OPAQUE")
    check("JPEG", load("quarters.jpg"), "64x48 $OPAQUE")
    check("scaled down", load("large.jpg") { size(480, 270); precision(Precision.EXACT) }, "480x270 $OPAQUE")
    for (type in listOf("jpg", "png", "webp")) {
        check("2000x3000 poster decoded small, $type", load("poster.$type") { size(200, 300); precision(Precision.EXACT) }, "200x300 $OPAQUE")
    }
    check("equal requests are equal", request("a.png") == request("a.png") && request("a.png").hashCode() == request("a.png").hashCode(), true)
    check("other requests are not", request("a.png") == request("b.png"), false)
    // These compare maps, which crashed a native program with ilc 11.0.0 (dotnet/runtime#136073).
    fun withUser(user: String) = request("a.png") { memoryCacheKeyExtra("user", user); memoryCacheKeyExtra("theme", "dark") }
    check("requests with equal extras are equal", withUser("1") == withUser("1"), true)
    check("requests with other extras are not", withUser("1") == withUser("2"), false)
    fun key(user: String) = MemoryCache.Key("a.png", mapOf("user" to user, "theme" to "dark"))
    check("cache keys compare their extras", listOf(key("1") == key("1"), key("1") == key("2"), hashSetOf(key("1")).contains(key("1"))), listOf(true, false, true))
    val text = loader.execute(request("text"))
    check("not an image", (text as? ErrorResult)?.throwable is IllegalArgumentException || (text as? ErrorResult)?.throwable is IllegalStateException, true)
    println("     ${(text as? ErrorResult)?.throwable?.message}")
    val many = (1..60).map { async { load("large.jpg?$it") { size(192, 108); precision(Precision.EXACT) } } }.awaitAll()
    check("60 large images at once", many.distinct(), listOf("192x108 $OPAQUE"))
}

private fun collectGarbage() {
    repeat(3) {
        System.GC.Collect()
        System.GC.WaitForPendingFinalizers()
    }
}

/** coil-network-ktor3 against a real server, and coil-svg. */
private fun ktorAndSvg() {
    val server = System.Net.HttpListener()
    val url = "http://127.0.0.1:18391/"
    server.Prefixes.Add(url)
    server.Start()
    val thread = System.Threading.Thread(System.Threading.ThreadStart {
        while (true) {
            val context = try { server.GetContext() } catch (e: System.Exception) { break }
            val name = context.Request.Url!!.AbsolutePath!!.substringAfterLast('/')
            val bytes = try { System.IO.File.ReadAllBytes(System.IO.Path.Combine(System.AppContext.BaseDirectory, "images", name)) } catch (e: System.IO.IOException) { null }
            if (bytes == null) context.Response.StatusCode = 404 else context.Response.OutputStream.Write(bytes, 0, bytes.size)
            context.Response.Close()
        }
    })
    thread.IsBackground = true
    thread.Start()
    val disk = System.IO.Path.Combine(System.IO.Path.GetTempPath(), "coil-image-smoke-" + System.Guid.NewGuid().ToString())
    val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components {
            add(KtorNetworkFetcherFactory())
            add(SvgDecoder.Factory())
        }
        .memoryCache(null)
        .diskCache { DiskCache.Builder().directory(disk.toPath()).build() }
        .build()
    fun load(name: String): String = runBlocking {
        val request = ImageRequest.Builder(PlatformContext.INSTANCE).data(url + name).size(200, 300).precision(Precision.EXACT).build()
        when (val result = loader.execute(request)) {
            is SuccessResult -> {
                val bitmap = result.image.toBitmap()
                "${result.dataSource} ${bitmap.width}x${bitmap.height} ${quarters(bitmap)}"
            }
            is ErrorResult -> "error ${(result.throwable as? HttpException)?.response?.code?.toString() ?: result.throwable.stackTraceToString()}"
        }
    }
    check("poster through ktor", load("poster.jpg"), "NETWORK 200x300 $OPAQUE")
    check("poster from the disk cache", load("poster.jpg"), "DISK 200x300 $OPAQUE")
    check("404 through ktor", load("missing.jpg"), "error 404")
    check("SVG", load("quarters.svg"), "NETWORK 200x300 $OPAQUE")
    server.Stop()
    loader.shutdown()
    System.IO.Directory.Delete(disk, true)
}

/** Resident memory outside the .NET heap, in KB. */
private fun nativeKb(): Long {
    val process = System.Diagnostics.Process.GetCurrentProcess()
    val resident = process.WorkingSet64
    process.Dispose()
    return (resident - System.GC.GetGCMemoryInfo().TotalCommittedBytes) / 1024L
}

/**
 * Loads [count] posters, each 262 KB as a bitmap, one after the other, and returns the most native objects alive at once.
 * In a function of its own, so that no local keeps the last bitmap.
 */
private fun loadPosters(loader: ImageLoader, from: Int, count: Int): Int = runBlocking {
    var peak = 0
    for (i in from until from + count) {
        val request = ImageRequest.Builder(PlatformContext.INSTANCE).data("https://images.test/large.jpg?$i").size(320, 210).precision(Precision.EXACT).build()
        val result = loader.execute(request)
        if (result is ErrorResult) throw result.throwable
        peak = maxOf(peak, NativeReleaseQueue.liveCount)
    }
    peak
}

/** Nothing closes a decoded bitmap: it has to go with the garbage collection once the memory cache drops it. */
private fun freeing() {
    for (cacheKb in listOf(0L, 2048L)) {
        val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
            .components { add(NetworkFetcher.Factory(networkClient = { FileNetworkClient() })) }
            .memoryCache { if (cacheKb == 0L) null else MemoryCache.Builder().maxSizeBytes(cacheKb * 1024).build() }
            .diskCache(null)
            .build()
        loadPosters(loader, 0, 60)
        collectGarbage()
        val live = NativeReleaseQueue.liveCount
        val kb = nativeKb()
        val peak = loadPosters(loader, 60, 240) - live
        collectGarbage()
        val moreLive = NativeReleaseQueue.liveCount - live
        val moreKb = nativeKb() - kb
        // Garbage waits for the next collection, which the runtime starts by itself after about 20 to 50 such bitmaps.
        // When it does not know their size, all 240 are alive at the end.
        val ok = moreLive < 10 && moreKb < 16_000L && peak < 120
        check("decoded bitmaps are freed, $cacheKb KB memory cache", ok, true)
        println("     after 60 and after 300 images: native objects $live, $moreLive more, $peak more at the peak; native memory $moreKb KB more; the 240 bitmaps hold ${240 * 320 * 210 * 4 / 1024} KB")
        loader.shutdown()
    }
}

private const val W = 200
private const val H = 100

private fun compose() {
    val queue = UiQueue()
    val surface = Surface.makeRasterN32Premul(W, H)
    val host = ClrComposeHost(post = { queue.post(it) }, widthPx = W, heightPx = H)
    var frameTime = 0L
    fun drawUntil(expected: (Bitmap) -> Boolean): Bitmap {
        val bitmap = Bitmap()
        bitmap.allocN32Pixels(W, H, false)
        for (attempt in 1..300) {
            queue.drain()
            frameTime += 16_000_000L
            surface.canvas.clear(0)
            host.render(surface.canvas, frameTime)
            surface.readPixels(bitmap, 0, 0)
            if (expected(bitmap)) break
            System.Threading.Thread.Sleep(10)
        }
        return bitmap
    }

    var name by mutableStateOf("quarters.gif")
    var tick by mutableStateOf(0)
    val states = ArrayList<String>()
    host.setContent {
        Row {
            AsyncImage(
                model = ImageRequest.Builder(PlatformContext.INSTANCE).data("https://images.test/$name?ui").build(),
                contentDescription = "$tick",
                modifier = Modifier.size(100.dp, 100.dp),
                placeholder = ColorPainter(androidx.compose.ui.graphics.Color.Magenta),
                contentScale = ContentScale.FillBounds,
                onLoading = { states.add("loading") },
                onSuccess = { states.add("success") },
                onError = { states.add("error ${it.result.throwable}") },
            )
            SubcomposeAsyncImage(
                model = "https://images.test/quarters.jpg",
                contentDescription = null,
                modifier = Modifier.size(100.dp, 100.dp),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
    val placeholder = drawUntil { hex(it.getColor(50, 50)) == "ffff00ff" }
    check("placeholder", hex(placeholder.getColor(50, 50)), "ffff00ff")
    val drawn = drawUntil { quarters(it, 0, 0, 100, 100) == OPAQUE && quarters(it, 100, 0, 100, 100) == OPAQUE }
    check("AsyncImage", quarters(drawn, 0, 0, 100, 100), OPAQUE)
    check("SubcomposeAsyncImage", quarters(drawn, 100, 0, 100, 100), OPAQUE)
    check("states", states, listOf("loading", "success"))

    tick++
    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    var frames = 0
    drawUntil { ++frames > 20 }
    check("an equal model does not load again", states, listOf("loading", "success"))

    name = "large.jpg"
    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    drawUntil { states.size >= 4 }
    check("a new model loads", states, listOf("loading", "success", "loading", "success"))
    val second = drawUntil { quarters(it, 0, 0, 100, 100) == OPAQUE }
    check("the new image is drawn", quarters(second, 0, 0, 100, 100), OPAQUE)
    host.close()
}

fun main() {
    val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components { add(NetworkFetcher.Factory(networkClient = { FileNetworkClient() })) }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(32L * 1024 * 1024).build() }
        .diskCache(null)
        .build()
    SingletonImageLoader.setSafe { loader }
    decoding(loader)
    ktorAndSvg()
    freeing()
    compose()
    println(if (failures == 0) "IMAGE SMOKE PASSED" else "IMAGE SMOKE FAILED ($failures)")
    System.Environment.Exit(if (failures == 0) 0 else 1)
}
