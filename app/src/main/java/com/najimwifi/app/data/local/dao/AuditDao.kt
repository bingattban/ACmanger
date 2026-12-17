package com.najimwifi.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.najimwifi.app.data.local.entity.AuditEventEntity

/** Historical audit records and namespaced, reporting-only baseline marks share portable storage. */
@Dao
interface AuditDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: AuditEventEntity)

    @Query("""
        SELECT * FROM audit_events
        WHERE action = 'CORRECTION' AND outcome = 'COMMITTED'
          AND correctionOfId = :sourceId LIMIT 1
    """)
    suspend fun findCorrectionOf(sourceId: String): AuditEventEntity?

    @Query("SELECT * FROM audit_events WHERE id = :auditId LIMIT 1")
    suspend fun findById(auditId: String): AuditEventEntity?

    @Query("""
        SELECT * FROM audit_events WHERE operationId = :operationId
        ORDER BY occurredAtEpochMillis, id
    """)
    suspend fun findByOperation(operationId: String): List<AuditEventEntity>
}