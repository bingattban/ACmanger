package com.najimwifi.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.najimwifi.app.domain.model.SalesSummaryTotals
import com.najimwifi.app.domain.model.SalesReportRow
import kotlinx.coroutines.flow.Flow

// Single canonical predicate for both the live summary and historical reporting.
// Neither display archive memberships nor reporting-only reset marks invalidate a sale.
private const val VALID_SALE_SOURCE = """
        FROM settlement_lines l JOIN settlement_groups g ON g.id = l.settlementGroupId
        WHERE (:customerId IS NULL OR g.customerId = :customerId)
          AND g.committedAtEpochMillis >= :startInclusive AND g.committedAtEpochMillis < :endExclusive
          AND NOT EXISTS (SELECT 1 FROM audit_events a WHERE a.action = 'CORRECTION'
              AND a.outcome = 'COMMITTED' AND a.correctionOfId = g.id)
          AND NOT EXISTS (SELECT 1 FROM card_movements s JOIN card_movements r ON r.reversesMovementId = s.id
              WHERE s.operationId = g.operationId AND s.kind = 'SETTLEMENT_SALE')
          AND NOT EXISTS (SELECT 1 FROM financial_entries f JOIN financial_entries r ON r.reversesEntryId = f.id
              WHERE f.settlementGroupId = g.id AND f.kind = 'SETTLEMENT_RECEIVABLE')
"""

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
    """ + VALID_SALE_SOURCE + """
          AND (:respectReset = 0 OR NOT EXISTS (
              SELECT 1 FROM audit_events a WHERE a.id = 'sales-summary-baseline:v1:' || g.id
                AND a.action = 'SALES_SUMMARY_BASELINE' AND a.outcome = 'COMMITTED'))
    """)
    fun observeTotals(customerId: String?, startInclusive: Long, endExclusive: Long, respectReset: Boolean): Flow<SalesSummaryTotals>

    /**
     * All report dimensions are aggregated in one SQLite snapshot. Distinct group IDs
     * count a multi-package accounting operation only once in its committed month.
     * Asia/Aden has a constant +03:00 offset for all supported nonnegative epoch timestamps.
     */
    @Query("""
        WITH valid AS (
            SELECT g.id AS groupId, g.customerId AS customerId, l.packageId AS packageId,
                COALESCE(strftime('%Y-%m', g.committedAtEpochMillis / 1000, 'unixepoch', '+3 hours'), '') AS monthKey,
                l.soldQuantity AS sold, l.amountDueMinor AS amount
    """ + VALID_SALE_SOURCE + """
        ), balances AS (
            SELECT customerId, packageId,
                SUM(CASE effect WHEN 'INCREASE' THEN quantity WHEN 'DECREASE' THEN -quantity ELSE 0 END) AS balance
            FROM card_movements WHERE (:customerId IS NULL OR customerId = :customerId)
            GROUP BY customerId, packageId
        )
        SELECT 'MONTH' AS category, monthKey AS stableId, monthKey AS label, '' AS detail,
            COALESCE(SUM(sold), 0) AS quantity, COALESCE(SUM(amount), 0) AS accountedMinor,
            COUNT(DISTINCT groupId) AS operations, 0 AS colorArgb
        FROM valid GROUP BY monthKey
        UNION ALL
        SELECT 'CUSTOMER', c.id, c.name, c.location,
            COALESCE(SUM(v.sold), 0), COALESCE(SUM(v.amount), 0), COUNT(DISTINCT v.groupId), 0
        FROM customers c LEFT JOIN valid v ON v.customerId = c.id
        WHERE (:customerId IS NULL OR c.id = :customerId)
        GROUP BY c.id, c.name, c.location
        UNION ALL
        SELECT 'PACKAGE', p.id, p.name, '',
            COALESCE(SUM(v.sold), 0), COALESCE(SUM(v.amount), 0), COUNT(DISTINCT v.groupId), p.colorArgb
        FROM packages p LEFT JOIN valid v ON v.packageId = p.id
        WHERE p.createdAtEpochMillis < :endExclusive OR v.packageId IS NOT NULL
        GROUP BY p.id, p.name, p.colorArgb
        UNION ALL
        SELECT 'STOCK', c.id || ':' || p.id, c.name || ' — ' || c.location, p.name,
            COALESCE(b.balance, 0), 0, 0, p.colorArgb
        FROM balances b JOIN customers c ON c.id = b.customerId JOIN packages p ON p.id = b.packageId
        WHERE b.balance <> 0
    """)
    fun observeReportRows(customerId: String?, startInclusive: Long, endExclusive: Long): Flow<List<SalesReportRow>>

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
