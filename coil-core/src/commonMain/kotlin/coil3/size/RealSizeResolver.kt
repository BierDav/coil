package coil3.size

import coil3.annotation.Poko

@Poko
internal class RealSizeResolver(private val size: Size) : SizeResolver {
    override suspend fun size() = size

    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is RealSizeResolver &&
            size == other.size
    }

    override fun hashCode(): Int {
        var result = size.hashCode()
        return result
    }

    override fun toString(): String = "RealSizeResolver(" +
        "size=$size)"
}
