package com.najimwifi.app.data.repository

import androidx.room.withTransaction
import com.najimwifi.app.data.local.NajimDatabase
import com.najimwifi.app.data.local.entity.ArchiveBatchEntity
import com.najimwifi.app.data.local.entity.ArchiveMembershipEntity
import com.najimwifi.app.domain.model.ArchivedRecordType
import com.najimwifi.app.domain.model.SiteHistoryRemoval
import com.najimwifi.app.domain.model.SiteHistoryFilter
import com.najimwifi.app.domain.model.historyKey
import java.util.UUID

/** Archive display entries only. Ledger, stock and debt are never rewritten. */
class SiteHistoryRepository(private val db: NajimDatabase) {
    suspend fun remove(customerId: String, request: SiteHistoryRemoval): Int = db.withTransaction {
        require(customerId.isNotBlank())
        requireNotNull(db.customerDao().findById(customerId)) { "الموقع غير موجود" }
        val dao = db.cardMovementDao()
        val filter = request.filter ?: SiteHistoryFilter(packageId = request.packageId)
        val selected = request.matching(dao.readSiteHistory(customerId,
            startAt = filter.range.startInclusive, endAt = filter.range.endExclusive,
            operation = filter.operation.name, packageId = filter.packageId))
        require(selected.map { it.historyKey() }.toSet() == request.expectedKeys) {
            "تغير السجل منذ التأكيد؛ راجع العمليات وحددها مجددًا"
        }
        require(selected.size == request.expectedKeys.size)
        val id = UUID.randomUUID().toString()
        dao.insertHistoryArchive(ArchiveBatchEntity(id, id, System.currentTimeMillis(), "LOCAL_USER", selected.size))
        dao.insertHistoryMemberships(selected.map { row ->
            ArchiveMembershipEntity(
                when (row.operation) {
                    "DELIVERY" -> ArchivedRecordType.SITE_HISTORY_DELIVERY
                    "SETTLEMENT" -> ArchivedRecordType.SITE_HISTORY_SETTLEMENT
                    "MANUAL_INCREASE", "MANUAL_DECREASE" -> ArchivedRecordType.SITE_HISTORY_MANUAL
                    else -> error("Unsupported history operation")
                },
                row.rowId, id
            )
        })
        selected.size
    }
}
