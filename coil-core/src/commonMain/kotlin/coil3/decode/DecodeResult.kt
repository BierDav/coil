package coil3.decode

import coil3.Image
import coil3.annotation.Poko

/**
 * The result of [Decoder.decode].
 *
 * @param image The decoded [Image].
 * @param isSampled 'true' if [image] is sampled
 *  (i.e. loaded into memory at less than its original size).
 *
 * @see Decoder
 */
@Poko
class DecodeResult(
    val image: Image,
    val isSampled: Boolean,
) {
    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is DecodeResult &&
            image == other.image &&
            isSampled == other.isSampled
    }

    override fun hashCode(): Int {
        var result = image.hashCode()
        result = 31 * result + isSampled.hashCode()
        return result
    }

    override fun toString(): String = "DecodeResult(" +
        "image=$image, " +
        "isSampled=$isSampled)"
}
