// COMPILE-ONLY PLACEHOLDER for org.jetbrains.skia.impl (skiko 0.156.x signatures). See SkikoApiStub.ktproj.
package org.jetbrains.skia.impl

abstract class Managed : AutoCloseable {
    val isClosed: Boolean get() = false
    override fun close() {}
}

inline fun <T : Managed?, R> T.use(block: (T) -> R): R {
    try {
        return block(this)
    } finally {
        this?.close()
    }
}
