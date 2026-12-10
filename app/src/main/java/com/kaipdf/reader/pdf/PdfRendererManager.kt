package com.kaipdf.reader.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class PageSizeInfo(
    val width: Int,
    val height: Int
) {
    val aspectRatio: Float
        get() = if (height > 0) width.toFloat() / height.toFloat() else 0.707f
}

class PdfRendererManager {
    private val mutex = Mutex()
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var currentFilePath: String? = null

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 5).coerceIn(16 * 1024, 96 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount / 1024
        }
    }

    var pageCount: Int = 0
        private set

    var pageSizes: List<PageSizeInfo> = emptyList()
        private set

    suspend fun openFile(file: File): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfRenderer = PdfRenderer(pfd)
            fileDescriptor = pfd
            renderer = pdfRenderer
            currentFilePath = file.absolutePath
            pageCount = pdfRenderer.pageCount

            val sizes = ArrayList<PageSizeInfo>(pageCount)
            for (i in 0 until pageCount) {
                pdfRenderer.openPage(i).use { page ->
                    sizes.add(PageSizeInfo(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1)))
                }
            }
            pageSizes = sizes
            pageCount
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val clampedWidth = targetWidthPx.coerceIn(180, 2200)
        val cacheKey = "${currentFilePath}_${pageIndex}_$clampedWidth"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        mutex.withLock {
            val r = renderer ?: return@withContext null
            if (pageIndex < 0 || pageIndex >= r.pageCount) return@withContext null

            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withContext cached
            }

            r.openPage(pageIndex).use { page ->
                val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                val targetHeight = (clampedWidth * ratio).toInt().coerceIn(180, 3200)
                val bitmap = Bitmap.createBitmap(clampedWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmapCache.put(cacheKey, bitmap)
                bitmap
            }
        }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
        }
    }

    private fun closeInternal() {
        bitmapCache.evictAll()
        try {
            renderer?.close()
        } catch (_: Exception) {
        }
        try {
            fileDescriptor?.close()
        } catch (_: Exception) {
        }
        renderer = null
        fileDescriptor = null
        currentFilePath = null
        pageCount = 0
        pageSizes = emptyList()
    }
}
