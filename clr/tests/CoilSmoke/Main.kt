import coil3.ColorImage
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.SYSTEM
import okio.Path.Companion.toPath
import okio.use

private fun expect(name: String, actual: Any?, expected: Any?) {
    check(actual == expected) { "$name: expected <$expected> but was <$actual>" }
    println("ok $name")
}

fun main() {
    // Okio buffers and hashes (common code + nonJvm/hashFunctions actuals).
    println("step buffer")
    val buffer = Buffer()
    println("step writeUtf8")
    buffer.writeUtf8("hello, ").writeUtf8("tv")
    println("step writeInt")
    buffer.writeInt(42)
    println("step size=${buffer.size}")
    expect("buffer utf8", buffer.readUtf8(9), "hello, tv")
    expect("buffer int", buffer.readInt(), 42)
    expect("sha256", "hello".encodeUtf8().sha256().hex(), "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824")
    expect("md5", "hello".encodeUtf8().md5().hex(), "5d41402abc4b2a76b9719d911017c592")

    // Okio System.IO FileSystem.
    val fs = FileSystem.SYSTEM
    val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "coil-clr-smoke"
    fs.deleteRecursively(root)
    fs.createDirectories(root)
    val file = root / "a.txt"
    fs.write(file) { writeUtf8("0123456789") }
    expect("file read", fs.read(file) { readUtf8() }, "0123456789")
    expect("file size", fs.metadata(file).size, 10L)
    fs.appendingSink(file).use { sink -> Buffer().writeUtf8("ab").also { sink.write(it, it.size) } }
    expect("file append", fs.read(file) { readUtf8() }, "0123456789ab")
    // Larger than one Okio segment, with every byte value (signed/unsigned array views).
    val binary = ByteArray(100_000) { it.toByte() }
    fs.write(root / "bin") { write(binary) }
    expect("binary round trip", fs.read(root / "bin") { readByteArray() }.contentEquals(binary), true)
    fs.delete(root / "bin")
    fs.atomicMove(file, root / "b.txt")
    expect("list", fs.list(root).map { it.name }, listOf("b.txt"))
    expect("path", ("/data/app" .toPath() / "cache").toString(), "/data/app/cache")

    // coil DiskCache (DiskLruCache over okio).
    val diskCache = DiskCache.Builder()
        .directory(root / "disk_cache")
        .maxSizeBytes(1024L * 1024)
        .build()
    val editor = checkNotNull(diskCache.openEditor("key")) { "openEditor returned null" }
    fs.write(editor.data) { writeUtf8("image bytes") }
    fs.write(editor.metadata) { writeUtf8("headers") }
    val snapshot = checkNotNull(editor.commitAndOpenSnapshot()) { "commit returned null" }
    snapshot.use { expect("disk cache data", fs.read(it.data) { readUtf8() }, "image bytes") }
    diskCache.openSnapshot("key").use { expect("disk cache reopen", fs.read(checkNotNull(it).metadata) { readUtf8() }, "headers") }
    expect("disk cache size", diskCache.size > 0, true)

    // coil MemoryCache.
    val memoryCache = MemoryCache.Builder().maxSizeBytes(1000L).build()
    val image = ColorImage(color = 0xFF00FF00.toInt(), width = 10, height = 10, size = 400L)
    memoryCache[MemoryCache.Key("a")] = MemoryCache.Value(image)
    expect("memory cache hit", memoryCache[MemoryCache.Key("a")]?.image, image)
    memoryCache[MemoryCache.Key("b")] = MemoryCache.Value(ColorImage(size = 400L))
    memoryCache[MemoryCache.Key("c")] = MemoryCache.Value(ColorImage(size = 400L))
    expect("memory cache evicts LRU", memoryCache[MemoryCache.Key("a")] == null || memoryCache.size <= 1000L, true)

    // Copied maps: their entries are wrapped by private nested classes.
    val key = MemoryCache.Key("d", mapOf("size" to "10x10", "scale" to "FIT"))
    memoryCache[key] = MemoryCache.Value(ColorImage(size = 100L), mapOf("disk" to 1))
    expect("memory cache key extras", key.extras.entries.map { "${it.key}=${it.value}" }, listOf("size=10x10", "scale=FIT"))
    expect("memory cache value extras", memoryCache[key]?.extras?.entries?.single()?.value, 1)
    expect("memory cache keys", key in memoryCache.keys, true)
    memoryCache.trimToSize(0)
    expect("memory cache trim", memoryCache.size, 0L)

    // The editor and snapshot hand-over paths.
    val second = checkNotNull(diskCache.openSnapshot("key")).closeAndOpenEditor()
    second?.abort()
    expect("disk cache closeAndOpenEditor", second != null, true)
    expect("disk cache remove", diskCache.remove("key"), true)
    expect("disk cache miss", diskCache.openSnapshot("key"), null)
    diskCache.shutdown()

    imageLoaderTest(root / "loader_cache", ::expect)

    fs.deleteRecursively(root)
    println("coil-smoke: PASS")
}
