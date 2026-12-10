package com.kaipdf.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.kaipdf.reader.data.ManagedPageItem
import com.kaipdf.reader.data.PdfAnnotation
import com.kaipdf.reader.data.SearchMatch
import com.kaipdf.reader.data.SignatureAnnotation
import com.kaipdf.reader.data.StrokeAnnotation
import com.kaipdf.reader.data.TextAnnotation
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream

object PdfEditorEngine {

    fun getFileName(context: Context, uri: Uri): String {
        var name = "Dokumen.pdf"
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(idx)?.let { if (it.isNotBlank()) name = it }
                }
            }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/')?.let { if (it.isNotBlank()) name = it }
        }
        return name
    }

    fun getFileSize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getLong(idx) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun copyUriToTempFile(context: Context, uri: Uri, targetFile: File): File =
        withContext(Dispatchers.IO) {
            targetFile.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Tidak dapat membuka file PDF dari URI.")
            targetFile
        }

    suspend fun copyFileToUri(context: Context, sourceFile: File, targetUri: Uri) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(targetUri, "wt")?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Tidak dapat menyimpan file PDF ke lokasi tujuan.")
        }

    suspend fun searchText(pdfFile: File, query: String): List<SearchMatch> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            val results = mutableListOf<SearchMatch>()
            PDDocument.load(pdfFile).use { doc ->
                val stripper = PDFTextStripper()
                val total = doc.numberOfPages
                for (i in 1..total) {
                    stripper.startPage = i
                    stripper.endPage = i
                    val text = try {
                        stripper.getText(doc) ?: ""
                    } catch (_: Exception) {
                        ""
                    }
                    val idx = text.indexOf(trimmed, ignoreCase = true)
                    if (idx >= 0) {
                        val start = (idx - 35).coerceAtLeast(0)
                        val end = (idx + trimmed.length + 55).coerceAtMost(text.length)
                        val snippet = text.substring(start, end)
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        results.add(SearchMatch(pageIndex = i - 1, snippet = snippet))
                    }
                }
            }
            results
        }

    /**
     * Flattens all annotations (freehand pen, highlighter, text notes, and signature PNGs)
     * directly into standard PDF content streams while preserving vector page fidelity.
     */
    suspend fun flattenAnnotations(
        sourceFile: File,
        outputFile: File,
        annotations: List<PdfAnnotation>
    ): File = withContext(Dispatchers.IO) {
        if (annotations.isEmpty()) {
            if (sourceFile.absolutePath != outputFile.absolutePath) {
                sourceFile.copyTo(outputFile, overwrite = true)
            }
            return@withContext outputFile
        }

        val tempOut = File(outputFile.parentFile, "tmp_ann_${System.currentTimeMillis()}.pdf")
        PDDocument.load(sourceFile).use { document ->
            val grouped = annotations.groupBy { it.pageIndex }
            for ((pageIdx, pageAnnotations) in grouped) {
                if (pageIdx < 0 || pageIdx >= document.numberOfPages) continue
                val page = document.getPage(pageIdx)
                val box = page.cropBox ?: page.mediaBox
                val rot = ((page.rotation % 360) + 360) % 360
                val displayWidth = if (rot == 90 || rot == 270) box.height else box.width
                val displayHeight = if (rot == 90 || rot == 270) box.width else box.height

                PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.saveGraphicsState()
                    cs.transform(displayToPdfMatrix(box, rot))

                    for (ann in pageAnnotations) {
                        when (ann) {
                            is StrokeAnnotation -> drawStroke(cs, ann, displayWidth, displayHeight)
                            is TextAnnotation -> drawText(cs, ann, displayWidth, displayHeight)
                            is SignatureAnnotation -> drawSignature(
                                document,
                                cs,
                                ann,
                                displayWidth,
                                displayHeight
                            )
                        }
                    }

                    cs.restoreGraphicsState()
                }
            }
            document.save(tempOut)
        }

        if (outputFile.exists()) outputFile.delete()
        tempOut.renameTo(outputFile)
        outputFile
    }

    private fun displayToPdfMatrix(box: PDRectangle, rotation: Int): Matrix {
        val x0 = box.lowerLeftX
        val y0 = box.lowerLeftY
        val w = box.width
        val h = box.height
        return when (rotation) {
            90 -> Matrix(0f, 1f, -1f, 0f, x0 + w, y0)
            180 -> Matrix(-1f, 0f, 0f, -1f, x0 + w, y0 + h)
            270 -> Matrix(0f, -1f, 1f, 0f, x0, y0 + h)
            else -> Matrix(1f, 0f, 0f, 1f, x0, y0)
        }
    }

    private fun drawStroke(
        cs: PDPageContentStream,
        ann: StrokeAnnotation,
        displayWidth: Float,
        displayHeight: Float
    ) {
        if (ann.points.size < 2) return
        cs.saveGraphicsState()
        val (r, g, b) = argbToRgb(ann.colorArgb)
        if (ann.isHighlight) {
            val gs = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = 0.35f
                strokingAlphaConstant = 0.35f
            }
            cs.setGraphicsStateParameters(gs)
        }
        cs.setStrokingColor(r, g, b)
        cs.setLineWidth((ann.strokeWidthNorm * displayWidth).coerceAtLeast(1f))
        cs.setLineCapStyle(1) // Round cap
        cs.setLineJoinStyle(1) // Round join

        val first = ann.points.first()
        cs.moveTo(first.x * displayWidth, (1f - first.y) * displayHeight)
        for (i in 1 until ann.points.size) {
            val pt = ann.points[i]
            cs.lineTo(pt.x * displayWidth, (1f - pt.y) * displayHeight)
        }
        cs.stroke()
        cs.restoreGraphicsState()
    }

    private fun drawText(
        cs: PDPageContentStream,
        ann: TextAnnotation,
        displayWidth: Float,
        displayHeight: Float
    ) {
        val sanitizedLines = ann.text
            .replace("\r\n", "\n")
            .split("\n")
            .map { line ->
                // Strip non-WinAnsi characters safely so Type1 Helvetica never throws
                line.map { ch -> if (ch.code in 32..255) ch else '?' }.joinToString("")
            }
        if (sanitizedLines.all { it.isBlank() }) return

        cs.saveGraphicsState()
        val (r, g, b) = argbToRgb(ann.colorArgb)
        val fontSize = (ann.fontSizeRatio * displayWidth).coerceIn(8f, 64f)
        val startX = ann.xNorm * displayWidth
        val startY = (1f - ann.yNorm) * displayHeight - fontSize

        cs.setNonStrokingColor(r, g, b)
        cs.beginText()
        cs.setFont(PDType1Font.HELVETICA_BOLD, fontSize)
        cs.setLeading(fontSize * 1.25f)
        cs.newLineAtOffset(startX, startY)
        sanitizedLines.forEachIndexed { index, line ->
            if (index > 0) cs.newLine()
            cs.showText(line)
        }
        cs.endText()
        cs.restoreGraphicsState()
    }

    private fun drawSignature(
        document: PDDocument,
        cs: PDPageContentStream,
        ann: SignatureAnnotation,
        displayWidth: Float,
        displayHeight: Float
    ) {
        val bmp = BitmapFactory.decodeStream(ByteArrayInputStream(ann.pngBytes)) ?: return
        try {
            val pdImage = LosslessFactory.createFromImage(document, bmp)
            val w = ann.widthNorm * displayWidth
            val h = ann.heightNorm * displayHeight
            val x = ann.xNorm * displayWidth
            val y = (1f - ann.yNorm) * displayHeight - h
            cs.drawImage(pdImage, x, y, w, h)
        } finally {
            bmp.recycle()
        }
    }

    private fun argbToRgb(colorArgb: Long): Triple<Int, Int, Int> {
        val r = ((colorArgb shr 16) and 0xFF).toInt()
        val g = ((colorArgb shr 8) and 0xFF).toInt()
        val b = (colorArgb and 0xFF).toInt()
        return Triple(r, g, b)
    }

    /**
     * Rebuilds a PDF according to the Page Manager layout (reorder, rotate, delete, insert blank/image).
     */
    suspend fun applyPageEdits(
        sourceFile: File,
        outputFile: File,
        pages: List<ManagedPageItem>
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Minimal harus ada 1 halaman dalam dokumen PDF." }
        val tempOut = File(outputFile.parentFile, "tmp_pages_${System.currentTimeMillis()}.pdf")

        PDDocument.load(sourceFile).use { srcDoc ->
            PDDocument().use { dstDoc ->
                for (item in pages) {
                    when {
                        item.isBlank -> {
                            val blank = PDPage(PDRectangle.A4)
                            blank.rotation = ((item.extraRotation % 360) + 360) % 360
                            dstDoc.addPage(blank)
                        }
                        item.imagePath != null -> {
                            val bmp = BitmapFactory.decodeFile(item.imagePath)
                            if (bmp != null) {
                                try {
                                    addBitmapAsPage(dstDoc, bmp, item.extraRotation)
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                        item.originalPageIndex in 0 until srcDoc.numberOfPages -> {
                            val original = srcDoc.getPage(item.originalPageIndex)
                            val imported = dstDoc.importPage(original)
                            val newRot = ((imported.rotation + item.extraRotation) % 360 + 360) % 360
                            imported.rotation = newRot
                        }
                    }
                }
                dstDoc.save(tempOut)
            }
        }

        if (outputFile.exists()) outputFile.delete()
        tempOut.renameTo(outputFile)
        outputFile
    }

    /**
     * Merges multiple PDF URIs into a single output file.
     */
    suspend fun mergePdfs(
        context: Context,
        uris: List<Uri>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(uris.size >= 2) { "Pilih minimal 2 file PDF untuk digabungkan." }
        outputFile.parentFile?.mkdirs()
        val tempFiles = mutableListOf<File>()
        try {
            val merger = PDFMergerUtility()
            merger.destinationFileName = outputFile.absolutePath
            uris.forEachIndexed { idx, uri ->
                val tmp = File(context.cacheDir, "merge_src_${idx}_${System.currentTimeMillis()}.pdf")
                copyUriToTempFile(context, uri, tmp)
                tempFiles.add(tmp)
                merger.addSource(tmp)
            }
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            outputFile
        } finally {
            tempFiles.forEach { it.delete() }
        }
    }

    /**
     * Converts selected images into a clean A4-scaled PDF document.
     */
    suspend fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(imageUris.isNotEmpty()) { "Pilih minimal 1 gambar." }
        outputFile.parentFile?.mkdirs()
        PDDocument().use { doc ->
            for (uri in imageUris) {
                val bmp = decodeScaledBitmap(context, uri, maxSide = 2000) ?: continue
                try {
                    addBitmapAsPage(doc, bmp, 0)
                } finally {
                    bmp.recycle()
                }
            }
            if (doc.numberOfPages == 0) {
                throw IllegalStateException("Tidak ada gambar yang berhasil diproses.")
            }
            doc.save(outputFile)
        }
        outputFile
    }

    /**
     * Extracts specific 1-based pages (e.g. "1-3, 5, 8") into a new PDF file.
     */
    suspend fun extractPages(
        sourceFile: File,
        pageRangeExpr: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        PDDocument.load(sourceFile).use { srcDoc ->
            val indices = parsePageRanges(pageRangeExpr, srcDoc.numberOfPages)
            require(indices.isNotEmpty()) {
                "Format halaman tidak valid. Contoh: 1-3, 5"
            }
            PDDocument().use { dstDoc ->
                for (zeroBased in indices) {
                    dstDoc.importPage(srcDoc.getPage(zeroBased))
                }
                dstDoc.save(outputFile)
            }
        }
        outputFile
    }

    fun parsePageRanges(expr: String, totalPages: Int): List<Int> {
        val result = mutableListOf<Int>()
        val parts = expr.split(",", ";", " ").map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if (part.contains("-")) {
                val bounds = part.split("-")
                if (bounds.size == 2) {
                    val start = bounds[0].trim().toIntOrNull()
                    val end = bounds[1].trim().toIntOrNull()
                    if (start != null && end != null && start in 1..totalPages && end in 1..totalPages) {
                        val range = if (start <= end) start..end else start downTo end
                        range.forEach { result.add(it - 1) }
                    }
                }
            } else {
                val num = part.toIntOrNull()
                if (num != null && num in 1..totalPages) {
                    result.add(num - 1)
                }
            }
        }
        return result.distinct()
    }

    private fun addBitmapAsPage(doc: PDDocument, bitmap: Bitmap, extraRotation: Int) {
        val isLandscape = bitmap.width > bitmap.height
        val pageRect = if (isLandscape) {
            PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
        } else {
            PDRectangle.A4
        }
        val page = PDPage(pageRect)
        page.rotation = ((extraRotation % 360) + 360) % 360
        doc.addPage(page)

        val margin = 24f
        val availW = pageRect.width - margin * 2
        val availH = pageRect.height - margin * 2
        val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val offsetX = (pageRect.width - drawW) / 2f
        val offsetY = (pageRect.height - drawH) / 2f

        val pdImage = LosslessFactory.createFromImage(doc, bitmap)
        PDPageContentStream(doc, page).use { cs ->
            cs.drawImage(pdImage, offsetX, offsetY, drawW, drawH)
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, optsBounds)
        }
        val rawW = optsBounds.outWidth
        val rawH = optsBounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (rawW / sampleSize > maxSide || rawH / sampleSize > maxSide) {
            sampleSize *= 2
        }
        val optsDecode = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, optsDecode)
        }
    }
}
