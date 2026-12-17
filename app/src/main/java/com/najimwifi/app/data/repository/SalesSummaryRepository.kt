package com.najimwifi.app.data.repository

import androidx.room.withTransaction
import com.najimwifi.app.data.local.NajimDatabase
import com.najimwifi.app.domain.model.SalesDateRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

class SalesSummaryRepository(private val db: NajimDatabase) {
    fun observeCustomers() = db.customerDao().observeAll().distinctUntilChanged().flowOn(Dispatchers.IO)
    fun observeTotals(customerId: String?, range: SalesDateRange, respectReset: Boolean = true) =
        db.salesSummaryDao().observeTotals(customerId, range.startInclusive, range.endExclusive, respectReset)
            .distinctUntilChanged().flowOn(Dispatchers.IO)

    suspend fun reset(customerId: String?, confirmed: Boolean) = db.withTransaction {
        require(confirmed)
        if (customerId != null) requireNotNull(db.customerDao().findById(customerId)) { "العميل غير موجود" }
        db.salesSummaryDao().markExistingGroups(customerId, System.currentTimeMillis())
    }
}
