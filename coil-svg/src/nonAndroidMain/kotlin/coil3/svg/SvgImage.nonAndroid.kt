package coil3.svg

import coil3.Canvas
import coil3.Image
import coil3.annotation.Poko
import coil3.svg.internal.SVG_SIZE_BYTES
import org.jetbrains.skia.svg.SVGDOM

@Poko
class SvgImage(
    val svg: SVGDOM,
    override val width: Int,
    override val height: Int,
) : Image {

    init {
        // TODO: Use `canvas.width/height` in `draw` once it's public.
        svg.setContainerSize(width.toFloat(), height.toFloat())
    }

    override val size: Long
        get() = SVG_SIZE_BYTES

    override val shareable: Boolean
        get() = true

    override fun draw(canvas: Canvas) {
        svg.render(canvas)
    }

    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is SvgImage &&
            svg == other.svg &&
            width == other.width &&
            height == other.height
    }

    override fun hashCode(): Int {
        var result = svg.hashCode()
        result = 31 * result + width.hashCode()
        result = 31 * result + height.hashCode()
        return result
    }

    override fun toString(): String = "SvgImage(" +
        "svg=$svg, " +
        "width=$width, " +
        "height=$height)"
}
