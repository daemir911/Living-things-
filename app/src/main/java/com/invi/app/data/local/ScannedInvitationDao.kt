package com.invi.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScannedInvitationDao {
    @Query("SELECT * FROM scanned_invitations ORDER BY scannedAtEpochMs DESC")
    fun observeAll(): Flow<List<ScannedInvitationEntity>>

    @Query("SELECT * FROM scanned_invitations ORDER BY scannedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 10): Flow<List<ScannedInvitationEntity>>

    @Query("SELECT * FROM scanned_invitations WHERE syncStatus = 'SYNCED' ORDER BY eventDateIso ASC")
    fun observeSyncedEvents(): Flow<List<ScannedInvitationEntity>>

    @Query("SELECT * FROM scanned_invitations WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<ScannedInvitationEntity?>

    @Query("SELECT * FROM scanned_invitations WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScannedInvitationEntity?

    @Query("SELECT * FROM scanned_invitations WHERE imageHash = :imageHash ORDER BY scannedAtEpochMs DESC LIMIT 1")
    suspend fun findByImageHash(imageHash: String): ScannedInvitationEntity?

    @Query("SELECT * FROM scanned_invitations WHERE eventFingerprint = :fingerprint AND syncStatus = 'SYNCED' LIMIT 1")
    suspend fun findSyncedByFingerprint(fingerprint: String): ScannedInvitationEntity?

    @Query("SELECT * FROM scanned_invitations WHERE googleEventId = :googleEventId LIMIT 1")
    suspend fun findByGoogleEventId(googleEventId: String): ScannedInvitationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScannedInvitationEntity): Long

    @Update
    suspend fun update(entity: ScannedInvitationEntity)

    @Query(
        "UPDATE scanned_invitations SET syncStatus = :status, syncError = :error WHERE id = :id"
    )
    suspend fun updateSyncStatus(id: Long, status: String, error: String?)

    @Query(
        "UPDATE scanned_invitations SET " +
            "googleEventId = :googleEventId, " +
            "googleCalendarId = :googleCalendarId, " +
            "googleHtmlLink = :htmlLink, " +
            "syncStatus = :syncStatus, " +
            "syncError = NULL, " +
            "reminderVerified = :reminderVerified, " +
            "syncedAtEpochMs = :syncedAtEpochMs " +
            "WHERE id = :id"
    )
    suspend fun markSynced(
        id: Long,
        googleEventId: String,
        googleCalendarId: String,
        htmlLink: String?,
        syncStatus: String,
        reminderVerified: Boolean,
        syncedAtEpochMs: Long
    )

    @Delete
    suspend fun delete(entity: ScannedInvitationEntity)

    @Query("DELETE FROM scanned_invitations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scanned_invitations")
    suspend fun clearAll()
}
