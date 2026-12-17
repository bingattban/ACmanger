package com.najimwifi.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.najimwifi.app.domain.model.SalesSummaryTotals
import kotlinx.coroutines.flow.Flow

/** The same authoritative sale projection is used with or without the reporting-only baseline. */
@Dao
interface SalesSummaryDao {
    @Query("""
        SELECT
            (SELECT COALESCE(SUM(CASE effect WHEN 'INCREASE' THEN quantity WHEN 'DECREASE' THEN -quantity ELSE 0 END), 0)
             FROM card_movements WHERE (:customerId IS NULL OR customerId = :customerId)) AS currentCards,
            COALESCE(SUM(l.soldQuantity), 0) AS soldCards,
            COALESCE(SUM(l.amountDueMinor), 0) AS accountedMinor,
            (SELECT COUNT(*) FROM customers WHERE (:customerId IS NULL OR id = :customerId)) AS customerCount
        FROM settlement_lines l JOIN settlement_groups g ON g.id = l.settlementGroupId
        WHERE (:customerId IS NULL OR g.customerId = :customerId)
          AND g.committedAtEpochMillis >= :startInclusive AND g.committedAtEpochMillis < :endExclusive
          AND NOT EXISTS (SELECT 1 FROM audit_events a WHERE a.action = 'CORRECTION'
              AND a.outcome = 'COMMITTED' AND a.correctionOfId = g.id)
          AND NOT EXISTS (SELECT 1 FROM card_movements s JOIN card_movements r ON r.reversesMovementId = s.id
              WHERE s.operationId = g.operationId AND s.kind = 'SETTLEMENT_SALE')
          AND NOT EXISTS (SELECT 1 FROM financial_entries f JOIN financial_entries r ON r.reversesEntryId = f.id
              WHERE f.settlementGroupId = g.id AND f.kind = 'SETTLEMENT_RECEIVABLE')
          AND (:respectReset = 0 OR NOT EXISTS (
              SELECT 1 FROM audit_events a WHERE a.id = 'sales-summary-baseline:v1:' || g.id
                AND a.action = 'SALES_SUMMARY_BASELINE' AND a.outcome = 'COMMITTED'))
    """)
    fun observeTotals(customerId: String?, startInclusive: Long, endExclusive: Long, respectReset: Boolean): Flow<SalesSummaryTotals>

    /** Exact immutable membership watermark. Serialized with accounting writes; no timestamp tie or rowid dependency.
     * A global reset covers every existing group, an individual reset only that customer's groups.
     * Only new marks are inserted, so successive resets compose as the union of the effective baselines.
     * The original operation ID also makes existing explicitly authorized catalog purge paths clean up the mark.
     */
    @Query("""
        INSERT INTO audit_events (id, operationId, occurredAtEpochMillis, action, outcome, subjectId, description, actorId, correctionOfId)
        SELECT 'sales-summary-baseline:v1:' || g.id, g.operationId, :now, 'SALES_SUMMARY_BASELINE',
               'COMMITTED', g.id, 'reporting-only-v1', NULL, NULL
        FROM settlement_groups g
        WHERE (:customerId IS NULL OR g.customerId = :customerId)
          AND NOT EXISTS (SELECT 1 FROM audit_events a WHERE a.id = 'sales-summary-baseline:v1:' || g.id
              AND a.action = 'SALES_SUMMARY_BASELINE' AND a.outcome = 'COMMITTED')
    """)
    suspend fun markExistingGroups(customerId: String?, now: Long)
}
