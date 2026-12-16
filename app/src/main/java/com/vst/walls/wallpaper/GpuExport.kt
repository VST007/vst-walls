package com.vst.walls.wallpaper

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import java.time.Duration

/** Runs a filter's shader over a finished bitmap. Shaders don't work on the normal, software canvas. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
object GpuExport {
    /** A new bitmap that can be drawn on, or null if the GPU couldn't do it. Call it off the main thread. */
    fun filter(src: Bitmap, filter: WallpaperFilter, colors: DuotoneColors): Bitmap? =
        runCatching { draw(src, filter, colors) }
            .onFailure { Log.w("GpuExport", "Using the simple filter instead", it) }
            .getOrNull()

    private fun draw(src: Bitmap, filter: WallpaperFilter, colors: DuotoneColors): Bitmap {
        val effect = checkNotNull(FilterShaders().effect(filter, colors, src.width)) { "nothing to do" }
        val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        return ImageReader.newInstance(src.width, src.height, PixelFormat.RGBA_8888, 1, usage).use { reader ->
            drawInto(reader, src, effect).use { image ->
                image.fence.use { if (it.isValid) check(it.await(Duration.ofSeconds(3))) { "timed out" } }
                checkNotNull(image.hardwareBuffer) { "no buffer" }.use(::toSoftware)
            }
        }
    }

    /** Draws [src] with [effect]. Close the image when done. */
    internal fun drawInto(reader: ImageReader, src: Bitmap, effect: RenderEffect): Image {
        val node = RenderNode("filter")
        val renderer = HardwareRenderer()
        try {
            node.setPosition(0, 0, src.width, src.height)
            node.setRenderEffect(effect)
            node.beginRecording(src.width, src.height).drawBitmap(src, 0f, 0f, null)
            node.endRecording()
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            val status = renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            check(status == HardwareRenderer.SYNC_OK || status == HardwareRenderer.SYNC_REDRAW_REQUESTED) { "status $status" }
            return checkNotNull(reader.acquireNextImage()) { "no image" }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
        }
    }

    private fun toSoftware(buffer: HardwareBuffer): Bitmap {
        val onGpu = checkNotNull(Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))) { "not readable" }
        try {
            val out = checkNotNull(onGpu.copy(Bitmap.Config.ARGB_8888, true)) { "copy failed" }
            // A buffer that was never drawn on is see-through. Never set that as a wallpaper.
            check(Color.alpha(out.getPixel(out.width / 2, out.height / 2)) == 255) { "empty picture" }
            return out
        } finally {
            onGpu.recycle()
        }
    }
}
