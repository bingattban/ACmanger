package com.najimwifi.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.najimwifi.app.data.local.entity.CardMovementEntity
import com.najimwifi.app.data.local.entity.ArchiveBatchEntity
import com.najimwifi.app.data.local.entity.ArchiveMembershipEntity
import kotlinx.coroutines.flow.Flow
import com.najimwifi.app.domain.model.SiteHistoryRow

private const val SITE_HISTORY_QUERY = """
    WITH history AS (
        SELECT m.id AS rowId, m.packageId AS packageId,
            m.committedAtEpochMillis AS occurredAt,
            CASE WHEN m.kind = 'DELIVERY' THEN 'DELIVERY'
                 WHEN m.effect = 'INCREASE' THEN 'MANUAL_INCREASE'
                 ELSE 'MANUAL_DECREASE' END AS operation,
            CASE WHEN m.kind = 'MANUAL_ADJUSTMENT' AND m.effect = 'DECREASE'
                 THEN -m.quantity ELSE m.quantity END AS quantity,
            NULL AS remaining, NULL AS amountDueMinor,
            m.package_name AS packageName, m.customer_name AS customerName,
            EXISTS (SELECT 1 FROM card_movements r WHERE r.reversesMovementId = m.id) AS isReversed,
            EXISTS (SELECT 1 FROM archive_memberships a WHERE a.recordId = m.id
              AND a.recordType = CASE WHEN m.kind = 'DELIVERY' THEN 'SITE_HISTORY_DELIVERY'
                                     ELSE 'SITE_HISTORY_MANUAL' END) AS isArchived
        FROM card_movements m
        WHERE m.customerId = :customerId AND m.kind IN ('DELIVERY', 'MANUAL_ADJUSTMENT')
        UNION ALL
        SELECT l.id AS rowId, l.packageId AS packageId,
            g.committedAtEpochMillis AS occurredAt, 'SETTLEMENT' AS operation,
            l.soldQuantity AS quantity, l.stockRemaining AS remaining,
            l.amountDueMinor AS amountDueMinor, l.package_name AS packageName, l.customer_name AS customerName,
            (EXISTS (SELECT 1 FROM audit_events a WHERE a.action = 'CORRECTION'
                AND a.outcome = 'COMMITTED' AND a.correctionOfId = g.id)
             OR EXISTS (SELECT 1 FROM card_movements s JOIN card_movements r
                 ON r.reversesMovementId = s.id WHERE s.operationId = g.operationId AND s.kind = 'SETTLEMENT_SALE')
             OR EXISTS (SELECT 1 FROM financial_entries f JOIN financial_entries r
                 ON r.reversesEntryId = f.id WHERE f.settlementGroupId = g.id AND f.kind = 'SETTLEMENT_RECEIVABLE')) AS isReversed,
            EXISTS (SELECT 1 FROM archive_memberships a
                WHERE a.recordType = 'SITE_HISTORY_SETTLEMENT' AND a.recordId = l.id) AS isArchived
        FROM settlement_lines l JOIN settlement_groups g ON g.id = l.settlementGroupId
        WHERE g.customerId = :customerId
    )
    SELECT rowId, packageId, occurredAt, operation, quantity, remaining, amountDueMinor,
        packageName, customerName, isReversed FROM history
    WHERE isArchived = :archived AND (:archived = 1 OR isReversed = 0)
    ORDER BY occurredAt DESC, operation, rowId DESC
"""
        SELECT m.id AS rowId, m.packageId AS packageId,
            m.committedAtEpochMillis AS occurredAt, 'DELIVERY' AS operation,
            m.quantity AS quantity, NULL AS remaining, NULL AS amountDueMinor
        FROM card_movements m
        WHERE m.customerId = :customerId AND m.kind = 'DELIVERY'
          AND NOT EXISTS (SELECT 1 FROM card_movements r WHERE r.reversesMovementId = m.id)
          AND NOT EXISTS (SELECT 1 FROM archive_memberships a
              WHERE a.recordType = 'SITE_HISTORY_DELIVERY' AND a.recordId = m.id)
        UNION ALL
        SELECT l.id AS rowId, l.packageId AS packageId,
            g.committedAtEpochMillis AS occurredAt, 'SETTLEMENT' AS operation,
            l.soldQuantity AS quantity, l.stockRemaining AS remaining,
            l.amountDueMinor AS amountDueMinor
        FROM settlement_lines l JOIN settlement_groups g ON g.id = l.settlementGroupId
        WHERE g.customerId = :customerId
          AND NOT EXISTS (SELECT 1 FROM archive_memberships a
              WHERE a.recordType = 'SITE_HISTORY_SETTLEMENT' AND a.recordId = l.id)
          AND NOT EXISTS (SELECT 1 FROM audit_events a WHERE a.action = 'CORRECTION'
              AND a.outcome = 'COMMITTED' AND a.correctionOfId = g.id)
          AND NOT EXISTS (SELECT 1 FROM card_movements s JOIN card_movements r
              ON r.reversesMovementId = s.id WHERE s.operationId = g.operationId
              AND s.kind = 'SETTLEMENT_SALE')
          AND NOT EXISTS (SELECT 1 FROM financial_entries f JOIN financial_entries r
              ON r.reversesEntryId = f.id WHERE f.settlementGroupId = g.id
              AND f.kind = 'SETTLEMENT_RECEIVABLE')
        ORDER BY occurredAt DESC, operation, rowId DESC
"""

/** A single aggregated query replaces one observer per card package. */
data class PackageConsignmentRow(
    val packageId: String,
    val quantity: Long
)

/** One row per (customer, package); one movements scan serves both home summaries. */
data class CustomerPackageConsignmentRow(
    val customerId: String,
    val packageId: String,
    val quantity: Long
)

@Dao
interface CardMovementDao {
    /** Read-only projection; historical price and counts are taken from the posted operation. */
    @Query(SITE_HISTORY_QUERY)
    fun observeSiteHistory(customerId: String, archived: Boolean = false): Flow<List<SiteHistoryRow>>

    @Query(SITE_HISTORY_QUERY)
    suspend fun readSiteHistory(customerId: String, archived: Boolean = false): List<SiteHistoryRow>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHistoryArchive(batch: ArchiveBatchEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHistoryMemberships(memberships: List<ArchiveMembershipEntity>)


    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(movement: CardMovementEntity)

    @Query("""
        SELECT * FROM card_movements
        WHERE id = :movementId LIMIT 1
    """)
    suspend fun findById(
        movementId: String
    ): CardMovementEntity?

    @Query("""
        SELECT * FROM card_movements
        WHERE reversesMovementId = :sourceId LIMIT 1
    """)
    suspend fun findReversalOf(
        sourceId: String
    ): CardMovementEntity?

    @Query("""
        SELECT * FROM card_movements
        WHERE operationId = :operationId
        ORDER BY committedAtEpochMillis, id
    """)
    suspend fun findByOperation(
        operationId: String
    ): List<CardMovementEntity>

    @Query("""
        SELECT * FROM card_movements
        WHERE customerId = :customerId
          AND packageId = :packageId
        ORDER BY committedAtEpochMillis DESC, id DESC
    """)
    fun observeJournal(
        customerId: String,
        packageId: String
    ): Flow<List<CardMovementEntity>>

    @Query("""
        SELECT COALESCE(SUM(CASE effect
            WHEN 'INCREASE' THEN quantity
            WHEN 'DECREASE' THEN -quantity
            ELSE 0 END), 0)
        FROM card_movements
        WHERE customerId = :customerId
          AND packageId = :packageId
    """)
    suspend fun currentBalance(
        customerId: String,
        packageId: String
    ): Long

    @Query("""
        SELECT COALESCE(SUM(CASE effect
            WHEN 'INCREASE' THEN quantity
            WHEN 'DECREASE' THEN -quantity
            ELSE 0 END), 0)
        FROM card_movements
        WHERE customerId = :customerId
          AND packageId = :packageId
    """)
    fun observeBalance(
        customerId: String,
        packageId: String
    ): Flow<Long>

    /** Replaces two independent full-history groupings on the home dashboard.
     *  Historical movements remain the single authoritative source of balances.
     */
    @Query("""
        SELECT customerId, packageId,
            SUM(CASE effect
                WHEN 'INCREASE' THEN quantity
                WHEN 'DECREASE' THEN -quantity
                ELSE 0 END) AS quantity
        FROM card_movements
        GROUP BY customerId, packageId
    """)
    fun observeCustomerPackageOverview(): Flow<List<CustomerPackageConsignmentRow>>

    @Query("""
        SELECT packageId,
            SUM(CASE effect
                WHEN 'INCREASE' THEN quantity
                WHEN 'DECREASE' THEN -quantity
                ELSE 0 END) AS quantity
        FROM card_movements
        GROUP BY packageId
    """)
    fun observePackageTotals(): Flow<List<PackageConsignmentRow>>

    @Query("""
        SELECT packageId,
            SUM(CASE effect
                WHEN 'INCREASE' THEN quantity
                WHEN 'DECREASE' THEN -quantity
                ELSE 0 END) AS quantity
        FROM card_movements
        WHERE customerId = :customerId
        GROUP BY packageId
    """)
    fun observeCustomerPackageTotals(customerId: String): Flow<List<PackageConsignmentRow>>
}