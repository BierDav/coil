package coil3

import coil3.annotation.Poko
import org.jetbrains.skia.Paint

@Poko
actual class ColorImage actual constructor(
    actual val color: Int,
    actual override val width: Int,
    actual override val height: Int,
    actual override val size: Long,
    actual override val shareable: Boolean,
) : Image {
    private var lazyPaint: Paint? = null

    actual override fun draw(canvas: Canvas) {
        val paint = lazyPaint ?: run {
            Paint()
                .apply { color = this@ColorImage.color }
                .also { lazyPaint = it }
        }
        if (width >= 0 && height >= 0) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        } else {
            canvas.drawPaint(paint)
        }
    }

    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is ColorImage &&
            color == other.color &&
            width == other.width &&
            height == other.height &&
            size == other.size &&
            shareable == other.shareable
    }

    override fun hashCode(): Int {
        var result = color.hashCode()
        result = 31 * result + width.hashCode()
        result = 31 * result + height.hashCode()
        result = 31 * result + size.hashCode()
        result = 31 * result + shareable.hashCode()
        return result
    }

    override fun toString(): String = "ColorImage(" +
        "color=$color, " +
        "width=$width, " +
        "height=$height, " +
        "size=$size, " +
        "shareable=$shareable)"
}
