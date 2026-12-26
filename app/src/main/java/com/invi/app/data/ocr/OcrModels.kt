package com.invi.app.data.ocr

/**
 * Spatial bounding box for an OCR line or block, stored in image pixel coordinates.
 */
data class OcrBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerY: Int get() = top + height / 2
}

/**
 * A single OCR text line preserving bounding geometry and recognition confidence (when provided).
 */
data class OcrLine(
    val text: String,
    val bounds: OcrBounds? = null,
    val confidence: Float? = null
)

/**
 * A logical paragraph/block of OCR lines grouped by ML Kit Text Recognition.
 */
data class OcrBlock(
    val text: String,
    val lines: List<OcrLine>,
    val bounds: OcrBounds? = null
)

/**
 * Complete output from scanning an actual image via ML Kit Text Recognition.
 */
data class OcrResult(
    val fullText: String,
    val blocks: List<OcrBlock>,
    val imageWidth: Int,
    val imageHeight: Int,
    val durationMs: Long,
    val enhancedPassUsed: Boolean = false
) {
    /**
     * Returns all lines ordered top-to-bottom (with minor horizontal tie-breaking for multi-column cards).
     */
    fun orderedLines(): List<OcrLine> {
        val allLines = blocks.flatMap { it.lines }
        if (allLines.none { it.bounds != null }) return allLines
        return allLines.sortedWith(
            compareBy<OcrLine>(
                { (it.bounds?.top ?: Int.MAX_VALUE) / 16 },
                { it.bounds?.left ?: Int.MAX_VALUE }
            )
        )
    }

    val isEmpty: Boolean get() = fullText.isBlank()
}
