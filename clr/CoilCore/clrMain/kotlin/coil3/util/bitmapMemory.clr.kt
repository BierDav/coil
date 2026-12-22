package coil3.util

import System.GC
import System.IntPtr
import System.Runtime.CompilerServices.ConditionalWeakTable
import System.Runtime.InteropServices.SafeHandle
import org.jetbrains.skia.Bitmap

private val reported = ConditionalWeakTable<Bitmap, BitmapMemory>()

/**
 * Tells the garbage collector how much native memory this bitmap holds, until the bitmap is collected. It only sees the
 * small object that owns the pixels, so without this it lets hundreds of evicted bitmaps pile up before it collects them.
 *
 * Temporary: remove this once the skiko port reports the memory itself, or bitmaps count twice.
 */
internal fun Bitmap.reportMemory() {
    val bytes = computeByteSize().toLong()
    if (bytes <= 0L) return
    val memory = BitmapMemory(bytes)
    if (!reported.TryAdd(this, memory)) memory.Dispose()
}

/** A SafeHandle, because the runtime calls [ReleaseHandle] exactly once: when it is disposed or finalized. */
private class BitmapMemory(private val bytes: Long) : SafeHandle(IntPtr.Zero, true) {
    init {
        SetHandle(IntPtr(1))
        GC.AddMemoryPressure(bytes)
    }

    override val IsInvalid: Boolean
        get() = this.handle == IntPtr.Zero

    override fun ReleaseHandle(): Boolean {
        GC.RemoveMemoryPressure(bytes)
        return true
    }
}
