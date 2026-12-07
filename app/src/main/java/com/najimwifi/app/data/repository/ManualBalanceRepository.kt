package com.najimwifi.app.data.repository

import androidx.room.withTransaction
import com.najimwifi.app.data.local.NajimDatabase
import com.najimwifi.app.data.local.entity.CardMovementEntity
import com.najimwifi.app.domain.contract.PostingReceipt
import com.najimwifi.app.domain.model.*
import java.util.UUID

/** Persist an internal quantity delta, never a delivery, settlement, or audit entry. */
class ManualBalanceRepository(private val db: NajimDatabase) {
    suspend fun adjust(request: ManualBalanceRequest): PostingReceipt = db.withTransaction {
        require(request.confirmed && request.operationId.isNotBlank())
        require(request.customerId.isNotBlank() && request.packageId.isNotBlank())
        val after = request.after
        val dao = db.cardMovementDao()
        val effect = if (request.increase > 0) ConsignmentEffect.INCREASE else ConsignmentEffect.DECREASE
        val quantity = maxOf(request.increase, request.decrease)
        require(db.auditDao().findByOperation(request.operationId).isEmpty() &&
            db.settlementDao().findGroupByOperation(request.operationId) == null &&
            db.financialDao().findByOperation(request.operationId).isEmpty() &&
            db.centralStockDao().findByOperation(request.operationId).isEmpty()) {
            "معرف العملية مستخدم"
        }
        val previous = dao.findByOperation(request.operationId)
        if (previous.isNotEmpty()) {
            require(previous.size == 1 && previous.single().let {
                it.kind == CardMovementKind.MANUAL_ADJUSTMENT &&
                    it.customerId == request.customerId && it.packageId == request.packageId &&
                    it.effect == effect && it.quantity == quantity && it.packageSnapshot == request.expectedPackage
            }) { "معرف العملية مستخدم لبيانات مختلفة" }
            return@withTransaction PostingReceipt(
                request.operationId, previous.single().referenceNumber, request.customerId,
                db.financialDao().currentDebt(request.customerId),
                mapOf(request.packageId to dao.currentBalance(request.customerId, request.packageId))
            )
        }
        val customer = requireNotNull(db.customerDao().findById(request.customerId)) { "الموقع غير موجود" }
        val pkg = requireNotNull(db.packageDao().findById(request.packageId)) { "الباقة غير موجودة" }
        if (request.increase > 0) require(customer.isActive && pkg.isActive) { "لا يمكن زيادة رصيد موقع أو باقة موقوفة" }
        val snapshot = PackageSnapshot(pkg.name, pkg.nominalValueMinor, pkg.generalSettlementPriceMinor, pkg.colorArgb)
        require(snapshot == request.expectedPackage) { "تغيرت الباقة؛ أعد فتح نافذة التعديل" }
        require(dao.currentBalance(customer.id, pkg.id) == request.expectedBalance) { "تغير الرصيد؛ أعد فتح نافذة التعديل" }
        val id = UUID.randomUUID().toString()
        val debt = db.financialDao().currentDebt(customer.id)
        dao.insert(CardMovementEntity(
            id, request.operationId, "ADJ-$id", customer.id, pkg.id,
            CardMovementKind.MANUAL_ADJUSTMENT, effect, quantity, System.currentTimeMillis(),
            CustomerSnapshot(customer.name, customer.location), snapshot
        ))
        require(dao.currentBalance(customer.id, pkg.id) == after)
        require(db.financialDao().currentDebt(customer.id) == debt)
        PostingReceipt(request.operationId, "ADJ-$id", customer.id, debt, mapOf(pkg.id to after))
    }
}
