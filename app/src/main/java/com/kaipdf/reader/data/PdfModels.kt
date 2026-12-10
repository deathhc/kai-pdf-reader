package com.kaipdf.reader.data

import java.util.UUID

data class RecentDocument(
    val uriString: String,
    val displayName: String,
    val pageCount: Int,
    val lastPage: Int = 0,
    val fileSizeBytes: Long = 0L,
    val lastOpenedMillis: Long = System.currentTimeMillis(),
    val bookmarks: List<Int> = emptyList(),
    val localPath: String? = null
)

enum class ReadingMode(val label: String) {
    NORMAL("Normal"),
    NIGHT("Malam"),
    SEPIA("Sepia")
}

enum class EditorTool(val label: String) {
    NONE("Baca"),
    PEN("Pena"),
    HIGHLIGHTER("Stabilo"),
    TEXT("Teks"),
    SIGNATURE("Tanda Tangan"),
    ERASER("Hapus")
}

data class NormPoint(
    val x: Float,
    val y: Float
)

sealed interface PdfAnnotation {
    val id: String
    val pageIndex: Int
}

data class StrokeAnnotation(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val points: List<NormPoint>,
    val colorArgb: Long,
    val strokeWidthNorm: Float,
    val isHighlight: Boolean = false
) : PdfAnnotation

data class TextAnnotation(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val text: String,
    val colorArgb: Long,
    val fontSizeRatio: Float = 0.028f // Relative to displayed page width
) : PdfAnnotation

data class SignatureAnnotation(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val widthNorm: Float = 0.30f,
    val heightNorm: Float = 0.12f,
    val pngBytes: ByteArray
) : PdfAnnotation {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SignatureAnnotation) return false
        return id == other.id &&
            pageIndex == other.pageIndex &&
            xNorm == other.xNorm &&
            yNorm == other.yNorm &&
            widthNorm == other.widthNorm &&
            heightNorm == other.heightNorm &&
            pngBytes.contentEquals(other.pngBytes)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + pageIndex
        result = 31 * result + xNorm.hashCode()
        result = 31 * result + yNorm.hashCode()
        result = 31 * result + widthNorm.hashCode()
        result = 31 * result + heightNorm.hashCode()
        result = 31 * result + pngBytes.contentHashCode()
        return result
    }
}

data class SearchMatch(
    val pageIndex: Int,
    val snippet: String
)

data class ManagedPageItem(
    val id: String = UUID.randomUUID().toString(),
    val originalPageIndex: Int, // -1 for blank or newly inserted image
    val extraRotation: Int = 0, // 0, 90, 180, 270
    val isBlank: Boolean = false,
    val imagePath: String? = null
)
