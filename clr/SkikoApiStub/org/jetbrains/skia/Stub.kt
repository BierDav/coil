// COMPILE-ONLY PLACEHOLDER for org.jetbrains.skia (skiko 0.156.x signatures). See SkikoApiStub.ktproj.
package org.jetbrains.skia

import org.jetbrains.skia.impl.Managed

private fun stub(): Nothing = throw UnsupportedOperationException("DotKtX.JetBrains.Skiko placeholder: link the real skiko port")

class ColorSpace : Managed()

enum class ColorType {
    UNKNOWN, ALPHA_8, RGB_565, ARGB_4444, RGBA_8888, RGB_888X, BGRA_8888, RGBA_1010102, BGRA_1010102,
    RGB_101010X, BGR_101010X, GRAY_8, RGBA_F16NORM, RGBA_F16, RGBA_F32, R8G8_UNORM, A16_FLOAT,
    R16G16_FLOAT, A16_UNORM, R16G16_UNORM, R16G16B16A16_UNORM;

    companion object {
        val N32: ColorType get() = BGRA_8888
    }
}

enum class ColorAlphaType { UNKNOWN, OPAQUE, PREMUL, UNPREMUL }

class ColorInfo(val colorType: ColorType, val alphaType: ColorAlphaType, val colorSpace: ColorSpace?)

class ImageInfo(val colorInfo: ColorInfo, val width: Int, val height: Int) {
    val colorType: ColorType get() = colorInfo.colorType
    val colorAlphaType: ColorAlphaType get() = colorInfo.alphaType
    val colorSpace: ColorSpace? get() = colorInfo.colorSpace
    fun computeMinByteSize(): Int = stub()
}

interface SamplingMode {
    companion object {
        val DEFAULT: SamplingMode get() = stub()
    }
}

class Paint : Managed() {
    var color: Int
        get() = stub()
        set(@Suppress("UNUSED_PARAMETER") value) = stub()
}

class Bitmap : Managed() {
    companion object
    val width: Int get() = stub()
    val height: Int get() = stub()
    val colorType: ColorType get() = stub()
    val colorSpace: ColorSpace? get() = stub()
    val imageInfo: ImageInfo get() = stub()
    fun allocPixels(imageInfo: ImageInfo): Boolean = stub()
    fun allocN32Pixels(width: Int, height: Int, opaque: Boolean = false): Boolean = stub()
    fun setImmutable(): Bitmap = stub()
}

class Image : Managed() {
    companion object {
        fun makeFromEncoded(bytes: ByteArray): Image = stub()
        fun makeFromBitmap(bitmap: Bitmap): Image = stub()
    }
    val width: Int get() = stub()
    val height: Int get() = stub()
}

class Canvas(bitmap: Bitmap) : Managed() {
    fun drawImageRect(
        image: Image,
        srcLeft: Float, srcTop: Float, srcRight: Float, srcBottom: Float,
        dstLeft: Float, dstTop: Float, dstRight: Float, dstBottom: Float,
        samplingMode: SamplingMode,
        paint: Paint?,
        strict: Boolean,
    ): Canvas = stub()
    fun readPixels(bitmap: Bitmap, srcX: Int, srcY: Int): Boolean = stub()
    fun writePixels(bitmap: Bitmap, x: Int, y: Int): Boolean = stub()
    fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint): Canvas = stub()
    fun drawPaint(paint: Paint): Canvas = stub()
}
