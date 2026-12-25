package com.invi.app.data.repository

import android.net.Uri
import com.invi.app.core.AppLogger
import com.invi.app.core.DateTimeFormatters
import com.invi.app.core.ImageHashUtil
import com.invi.app.data.local.ScannedInvitationDao
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.ocr.InvitationImageLoader
import com.invi.app.data.ocr.TextRecognizerEngine
import com.invi.app.data.parser.InvitationParser
import com.invi.app.data.parser.ParsedInvitation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Locale

enum class ScanStage(val label: String, val subtitle: String) {
    LOADING_IMAGE("Loading image", "Decoding invitation and correcting orientation"),
    EXTRACTING_TEXT("Extracting text", "Running on-device ML Kit text recognition"),
    UNDERSTANDING("Understanding invitation", "Separating event date, deadlines, time & venue"),
    PREPARING_SUMMARY("Preparing summary", "Building editable review & checking duplicates")
}

sealed class ScanPipelineEvent {
    data class InProgress(val stage: ScanStage) : ScanPipelineEvent()
    data class Completed(
        val entityId: Long,
        val entity: ScannedInvitationEntity,
        val parsed: ParsedInvitation,
        val duplicateWarning: String? = null
    ) : ScanPipelineEvent()
    data class Failed(
        val stage: ScanStage,
        val message: String
    ) : ScanPipelineEvent()
}

/**
 * Executes the real end-to-end local scanning pipeline with zero simulation or hardcoded responses.
 */
class ScanPipeline(
    private val imageLoader: InvitationImageLoader,
    private val textRecognizer: TextRecognizerEngine,
    private val parser: InvitationParser,
    private val dao: ScannedInvitationDao
) {
    companion object {
        private const val TAG = "ScanPipeline"

        /**
         * Builds a deterministic fingerprint from normalized title + event date + start time + venue
         * so accidental duplicate saves to Google Calendar are prevented.
         */
        fun computeEventFingerprint(parsed: ParsedInvitation): String {
            val normalizedName = parsed.eventName.trim().lowercase(Locale.ENGLISH).replace(Regex("\\s+"), " ")
            val datePart = DateTimeFormatters.formatIsoDate(parsed.eventDate)
            val timePart = DateTimeFormatters.formatIsoTime(parsed.startTime)
            val venuePart = parsed.venue.trim().lowercase(Locale.ENGLISH).replace(Regex("\\s+"), " ")
            return ImageHashUtil.sha256Hex("$normalizedName|$datePart|$timePart|$venuePart")
        }
    }

    fun processImage(
        uri: Uri,
        defaultReminderMinutes: Int = ParsedInvitation.DEFAULT_REMINDER_MINUTES
    ): Flow<ScanPipelineEvent> = flow {
        var currentStage = ScanStage.LOADING_IMAGE
        var decodedBitmap: android.graphics.Bitmap? = null
        try {
            // Stage 1: Load actual image, verify format, apply EXIF orientation, persist copy
            emit(ScanPipelineEvent.InProgress(currentStage))
            val loaded = imageLoader.loadAndPersist(uri)
            decodedBitmap = loaded.bitmap

            // Stage 2: On-device ML Kit OCR
            currentStage = ScanStage.EXTRACTING_TEXT
            emit(ScanPipelineEvent.InProgress(currentStage))
            val ocrResult = textRecognizer.recognize(loaded.bitmap, rotationDegrees = 0)

            // Recycle bitmap once OCR finishes to free memory promptly
            runCatching { loaded.bitmap.recycle() }
            decodedBitmap = null

            // Stage 3: Contextual event understanding
            currentStage = ScanStage.UNDERSTANDING
            emit(ScanPipelineEvent.InProgress(currentStage))
            val parsedBase = parser.parse(ocrResult)
            val parsed = parsedBase.copy(reminderMinutesBefore = defaultReminderMinutes)

            // Stage 4: Duplicate check + local Room persistence
            currentStage = ScanStage.PREPARING_SUMMARY
            emit(ScanPipelineEvent.InProgress(currentStage))
            val fingerprint = computeEventFingerprint(parsed)

            val existingByImage = dao.findByImageHash(loaded.sha256)
            val existingSynced = dao.findSyncedByFingerprint(fingerprint)

            val duplicateWarning = when {
                existingSynced != null ->
                    "This event appears to already be saved in Google Calendar (\"${existingSynced.eventName}\")."
                existingByImage != null ->
                    "You previously scanned this exact invitation image."
                else -> null
            }

            val entity = ScannedInvitationEntity.fromParsed(
                parsed = parsed,
                imagePath = loaded.localFile.absolutePath,
                imageHash = loaded.sha256,
                eventFingerprint = fingerprint
            )
            val insertedId = dao.insert(entity)
            val savedEntity = entity.copy(id = insertedId)

            AppLogger.i(
                TAG,
                "Scan complete id=$insertedId name='${parsed.eventName}' " +
                    "date=${parsed.eventDate} rsvp=${parsed.rsvpDeadline} ocrChars=${ocrResult.fullText.length}"
            )

            emit(
                ScanPipelineEvent.Completed(
                    entityId = insertedId,
                    entity = savedEntity,
                    parsed = parsed,
                    duplicateWarning = duplicateWarning
                )
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "Scan failed at stage $currentStage: ${e.message}", e)
            runCatching { decodedBitmap?.recycle() }
            emit(
                ScanPipelineEvent.Failed(
                    stage = currentStage,
                    message = e.message ?: "Failed while ${currentStage.label.lowercase(Locale.ENGLISH)}."
                )
            )
        }
    }
}
