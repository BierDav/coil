package coil3.util

import coil3.PlatformContext
import kotlin.experimental.ExperimentalNativeApi

// CLR replacements for coil-core/src/nativeMain/kotlin/coil3/util/utils.native.kt (WeakReference) and
// linuxMain/kotlin/coil3/util/contexts.linux.kt (memory budget).

@ExperimentalNativeApi
internal actual class WeakReference<T : Any> actual constructor(referred: T) {
    private var clrReference: System.WeakReference? = System.WeakReference(referred)

    @Suppress("UNCHECKED_CAST")
    actual fun get(): T? = clrReference?.Target as T?

    actual fun clear() {
        clrReference = null
    }
}

internal actual fun PlatformContext.totalAvailableMemoryBytes(): Long {
    // Same budget as Linux/Native; Samsung TVs have 1.5-3 GB of RAM.
    return 512L * 1024 * 1024 // 512 MB
}
