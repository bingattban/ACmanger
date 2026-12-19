package com.najimwifi.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.najimwifi.app.data.local.NajimDatabase
import com.najimwifi.app.data.local.entity.ColumnDefinitionEntity
import com.najimwifi.app.data.local.entity.CustomerEntity
import com.najimwifi.app.data.local.entity.OptionalColumnCellEntity
import com.najimwifi.app.data.local.entity.OptionalRowKind
import com.najimwifi.app.data.local.entity.PackageEntity
import com.najimwifi.app.data.repository.AccountingRepositoryImpl
import com.najimwifi.app.diagnostics.NajimDiagnostics
import com.najimwifi.app.domain.contract.CatalogRepository
import com.najimwifi.app.domain.contract.DeliveryRequest
import com.najimwifi.app.domain.contract.PostingReceipt
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.model.CardMovementKind
import com.najimwifi.app.domain.model.ColumnTarget
import com.najimwifi.app.domain.model.ColumnValueType
import com.najimwifi.app.domain.model.ConsignmentEffect
import com.najimwifi.app.domain.model.Customer
import com.najimwifi.app.domain.model.Package
import com.najimwifi.app.domain.model.SiteHistoryRow
import com.najimwifi.app.domain.model.SiteHistoryFilter
import com.najimwifi.app.domain.rules.CalculatedSettlement
import com.najimwifi.app.domain.service.SettlementService
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomePackageBalance(
    val pkg: Package,
    val quantity: Long
)

data class HomeCustomerRow(
    val customer: Customer,
    val cardCount: Long
)

data class HomeUiState(
    val packages: List<HomePackageBalance> = emptyList(),
    val customers: List<HomeCustomerRow> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null
)

data class CustomerDetailsUiState(
    val customer: Customer? = null,
    internal val ledgerSnapshotMinor: Long = 0L,
    val packages: List<HomePackageBalance> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null
)

data class PackageJournalRow(
    val rowId: String,
    val rowKind: OptionalRowKind,
    val committedAtEpochMillis: Long,
    val operationLabel: String,
    val customerName: String,
    val packageName: String,
    val nominalValueMinor: Long,
    val withCustomer: String,
    val remaining: String?,
    val details: String
)

data class PackageLedgerUiState(
    val customer: Customer? = null,
    val pkg: Package? = null,
    val quantity: Long = 0L,
    val rows: List<PackageJournalRow> = emptyList(),
    val columns: List<ColumnDefinitionEntity> = emptyList(),
    val cells: List<OptionalColumnCellEntity> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null
)

data class HomePostingState(
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

private data class JournalPresentation(
    val rows: List<PackageJournalRow>,
    val columns: List<ColumnDefinitionEntity>,
    val cells: List<OptionalColumnCellEntity>
)

/**
 * Reactive data presentation and transaction coordination.
 *
 * Card quantities are read from card movements.
 * Historical ledger figures are consulted only to maintain compatibility
 * with stored settlement records; they are not a customer-facing debt.
 * All posting and settlement arithmetic is delegated
 * to SettlementService and AccountingRepositoryImpl.
 */
class HomeViewModel(
    private val database: NajimDatabase,
    private val catalog: CatalogRepository,
    private val settlementService: SettlementService =
        SettlementService(
            AccountingRepositoryImpl(database)
        )
) : ViewModel() {

    private val mutablePostingState =
        MutableStateFlow(HomePostingState())

    val postingState: StateFlow<HomePostingState> =
        mutablePostingState

    // Keep the single Home observer active for short visits to settings/details.
    // A 5-second timeout re-subscribed to three Room queries on ordinary returns.
    // The scope still ends with the Home ViewModel; no global observer is retained.
    private val homeObserverStopTimeoutMs = 60_000L
    private var homeObserverStarts = 0

    private val customerDetailsCache =
        ConcurrentHashMap<String, StateFlow<CustomerDetailsUiState>>()

    private val packageLedgerCache =
        ConcurrentHashMap<String, StateFlow<PackageLedgerUiState>>()

    private fun checkedBalance(value: Long): Long {
        require(value >= 0L) {
            "تم العثور على رصيد سالب؛ يلزم مراجعة السجل"
        }
        return value
    }

    private fun CustomerEntity.toDomain() = Customer(
        id = id,
        name = name,
        location = location,
        phone = phone,
        isActive = isActive,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis
    )

    private fun PackageEntity.toDomain() = Package(
        id = id,
        name = name,
        nominalValueMinor = nominalValueMinor,
        generalSettlementPriceMinor =
            generalSettlementPriceMinor,
        colorArgb = colorArgb,
        isActive = isActive,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis
    )

    /** A single Room observer avoids rescanning all historical movements twice.
     *  Every total is still computed from the immutable movement ledger.
     */
    val state: StateFlow<HomeUiState> = combine(
        catalog.observePackages(),
        catalog.observeCustomers(),
        database.cardMovementDao().observeCustomerPackageOverview().distinctUntilChanged()
    ) { packages, customers, movements ->
        val totals = aggregateHomeBalances(movements)
        HomeUiState(
            packages = packages.map { pkg ->
                HomePackageBalance(pkg, checkedBalance(totals.byPackage[pkg.id] ?: 0L))
            },
            // Prepare stable list order off the UI thread (flowOn(Default)).
            // Search then performs a linear filter without sorting on every keystroke.
            customers = customers.map { customer ->
                HomeCustomerRow(customer, checkedBalance(totals.byCustomer[customer.id] ?: 0L))
            }.sortedWith(
                compareBy<HomeCustomerRow> { !it.customer.isActive }
                    .thenBy { it.customer.name }
                    .thenBy { it.customer.id }
            ),
            loading = false
        )
    }.flowOn(Dispatchers.Default).catch { error ->
        emit(
            HomeUiState(
                loading = false,
                error = error.message ?: "تعذر قراءة بيانات الرئيسية"
            )
        )
    }.onStart {
        homeObserverStarts++
        NajimDiagnostics.homeObserverStarted(homeObserverStarts)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(homeObserverStopTimeoutMs),
        HomeUiState()
    )

    suspend fun removeSiteHistory(customerId: String, request: com.najimwifi.app.domain.model.SiteHistoryRemoval): Int =
        com.najimwifi.app.data.repository.SiteHistoryRepository(database).remove(customerId, request)

    fun observeSiteHistory(customerId: String, archived: Boolean = false, filter: SiteHistoryFilter = SiteHistoryFilter()): kotlinx.coroutines.flow.Flow<List<SiteHistoryRow>> {
        require(customerId.isNotBlank())
        return database.cardMovementDao().observeSiteHistory(customerId, archived,
            filter.range.startInclusive, filter.range.endExclusive, filter.operation.name, filter.packageId).distinctUntilChanged()
    }

    fun observeCustomerDetails(
        customerId: String
    ): StateFlow<CustomerDetailsUiState> {
        require(customerId.isNotBlank())

        return customerDetailsCache.getOrPut(customerId) {
            val packageBalances = combine(
                catalog.observePackages(),
                database.cardMovementDao().observeCustomerPackageTotals(customerId)
            ) { packages, totals ->
                val quantities = totals.associate { it.packageId to checkedBalance(it.quantity) }
                packages.map { pkg -> HomePackageBalance(pkg, quantities[pkg.id] ?: 0L) }
            }

            val currentHomeState = state.value
            val cachedCustomer = currentHomeState.customers.firstOrNull { it.customer.id == customerId }?.customer
            val initialState = if (cachedCustomer != null) {
                CustomerDetailsUiState(
                    customer = cachedCustomer,
                    packages = currentHomeState.packages.map { it.copy(quantity = 0L) },
                    loading = true
                )
            } else {
                CustomerDetailsUiState()
            }

            combine(
                database.customerDao()
                    .observeById(customerId),
                database.financialDao()
                    .observeDebt(customerId),
                packageBalances
            ) { customer, ledgerSnapshot, packages ->
                CustomerDetailsUiState(
                    customer = customer?.toDomain(),
                    ledgerSnapshotMinor = checkedBalance(ledgerSnapshot),
                    packages = packages,
                    loading = false
                )
            }.flowOn(Dispatchers.Default).catch { error ->
                emit(
                    CustomerDetailsUiState(
                        loading = false,
                        error = error.message
                            ?: "تعذر تحميل بيانات العميل"
                    )
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000L),
                initialState
            )
        }
    }

    fun observePackageLedger(
        customerId: String,
        packageId: String
    ): StateFlow<PackageLedgerUiState> {
        require(
            customerId.isNotBlank() &&
                packageId.isNotBlank()
        )

        val cacheKey = "$customerId:$packageId"
        return packageLedgerCache.getOrPut(cacheKey) {
            val journal = combine(
                database.cardMovementDao().observeJournal(
                    customerId,
                    packageId
                ),
                database.settlementDao()
                    .observeCustomerSettlements(customerId),
                database.settlementDao()
                    .observeLinesForCustomerPackage(
                        customerId,
                        packageId
                    ),
                database.columnDefinitionDao()
                    .observeColumns(
                        ColumnTarget.PACKAGE_JOURNAL
                    ),
                database.columnDefinitionDao()
                    .observePackageJournalCells(
                        customerId,
                        packageId
                    )
            ) { movements, groups, lines, columns, cells ->

                val groupTimes = groups.associate {
                    it.id to it.committedAtEpochMillis
                }

                val movementRows = movements
                    .filter {
                        it.kind !=
                            CardMovementKind.SETTLEMENT_SALE && it.kind != CardMovementKind.MANUAL_ADJUSTMENT
                    }
                    .map { movement ->

                        val sign = when (movement.effect) {
                            ConsignmentEffect.INCREASE -> "+"
                            ConsignmentEffect.DECREASE -> "-"
                        }

                        val operation = when (movement.kind) {
                            CardMovementKind.DELIVERY ->
                                "تسليم"

                            CardMovementKind.UNSOLD_RETURN ->
                                "إرجاع غير مباع"

                            CardMovementKind.CORRECTION ->
                                "تصحيح"

                            CardMovementKind.MANUAL_ADJUSTMENT -> "تعديل داخلي"
                            CardMovementKind.SETTLEMENT_SALE ->
                                "محاسبة"
                        }

                        PackageJournalRow(
                            rowId = movement.id,
                            rowKind =
                                OptionalRowKind.CARD_MOVEMENT,
                            committedAtEpochMillis =
                                movement.committedAtEpochMillis,
                            operationLabel = operation,
                            customerName =
                                movement.customerSnapshot.name,
                            packageName =
                                movement.packageSnapshot.name,
                            nominalValueMinor =
                                movement.packageSnapshot
                                    .nominalValueMinor,
                            withCustomer =
                                "$sign${movement.quantity}",
                            remaining = null,
                            details =
                                movement.referenceNumber +
                                    (
                                        movement.correctionReason
                                            ?.let { " • $it" }
                                            ?: ""
                                    )
                        )
                    }

                val settlementRows = lines.mapNotNull { line ->
                    val at = groupTimes[line.settlementGroupId]
                        ?: return@mapNotNull null

                    PackageJournalRow(
                        rowId = line.id,
                        rowKind =
                            OptionalRowKind.SETTLEMENT_LINE,
                        committedAtEpochMillis = at,
                        operationLabel = "محاسبة",
                        customerName =
                            line.customerSnapshot.name,
                        packageName =
                            line.packageSnapshot.name,
                        nominalValueMinor =
                            line.packageSnapshot.nominalValueMinor,
                        withCustomer = line.stockBefore.toString(),
                        remaining = line.stockRemaining.toString(),
                        details =
                            "مباع: ${line.soldQuantity}" +
                                " • مستحق: ${line.amountDueMinor}"
                    )
                }

                JournalPresentation(
                    rows = (movementRows + settlementRows)
                        .sortedWith(
                            compareByDescending<PackageJournalRow> {
                                it.committedAtEpochMillis
                            }.thenByDescending {
                                it.rowId
                            }
                        ),
                    columns = columns,
                    cells = cells
                )
            }

            combine(
                database.customerDao()
                    .observeById(customerId),
                database.packageDao()
                    .observeById(packageId),
                database.cardMovementDao()
                    .observeBalance(
                        customerId,
                        packageId
                    ),
                journal
            ) { customer, pkg, balance, presentation ->
                PackageLedgerUiState(
                    customer = customer?.toDomain(),
                    pkg = pkg?.toDomain(),
                    quantity = checkedBalance(balance),
                    rows = presentation.rows,
                    columns = presentation.columns,
                    cells = presentation.cells,
                    loading = false
                )
            }.flowOn(Dispatchers.Default).catch { error ->
                emit(
                    PackageLedgerUiState(
                        loading = false,
                        error = error.message
                            ?: "تعذر قراءة سجل الباقة"
                    )
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000L),
                PackageLedgerUiState()
            )
        }
    }

    suspend fun saveJournalCell(
        customerId: String,
        packageId: String,
        row: PackageJournalRow,
        columnId: String,
        enteredValue: String
    ) {
        require(
            customerId.isNotBlank() &&
                packageId.isNotBlank()
        )

        database.withTransaction {
            val dao = database.columnDefinitionDao()

            val column = requireNotNull(
                dao.findColumn(columnId)
            ) {
                "العمود غير موجود"
            }

            require(
                column.target ==
                    ColumnTarget.PACKAGE_JOURNAL &&
                    column.requiredKey == null &&
                    column.isActive
            ) {
                "لا يمكن تعديل هذا العمود"
            }

            val validRow = when (row.rowKind) {
                OptionalRowKind.CARD_MOVEMENT -> {
                    val movement = database.cardMovementDao()
                        .findById(row.rowId)

                    movement?.customerId == customerId &&
                        movement.packageId == packageId
                }

                OptionalRowKind.SETTLEMENT_LINE ->
                    database.settlementDao()
                        .findLineForCustomerPackage(
                            row.rowId,
                            customerId,
                            packageId
                        ) != null

                else -> false
            }

            require(validRow) {
                "السجل غير موجود أو لا يخص هذه الباقة"
            }

            val cleaned = enteredValue.trim()

            if (cleaned.isEmpty()) {
                dao.removeCell(
                    columnId,
                    row.rowKind.name,
                    row.rowId
                )
                return@withTransaction
            }

            val cell = when (column.valueType) {
                ColumnValueType.TEXT -> {
                    require(cleaned.length <= 500) {
                        "الحد الأقصى للنص 500 حرف"
                    }

                    OptionalColumnCellEntity(
                        columnId = column.id,
                        rowKind = row.rowKind,
                        rowId = row.rowId,
                        valueType = ColumnValueType.TEXT,
                        textValue = cleaned
                    )
                }

                ColumnValueType.WHOLE_NUMBER -> {
                    val number = cleaned.toLongOrNull()
                        ?: throw IllegalArgumentException(
                            "أدخل عددًا صحيحًا ضمن النطاق المسموح"
                        )

                    OptionalColumnCellEntity(
                        columnId = column.id,
                        rowKind = row.rowKind,
                        rowId = row.rowId,
                        valueType =
                            ColumnValueType.WHOLE_NUMBER,
                        numberValue = number
                    )
                }

                ColumnValueType.MONEY_MINOR ->
                    throw IllegalArgumentException(
                        "لا يمكن تحرير قيم مالية اختيارية"
                    )
            }

            dao.saveCell(cell)
        }
    }

    fun previewSettlement(
        request: SettlementRequest
    ): CalculatedSettlement =
        settlementService.preview(request)

    fun clearPostingMessage() {
        if (!mutablePostingState.value.busy) {
            mutablePostingState.value = HomePostingState()
        }
    }

    /**
     * A single active posting request is permitted from
     * this ViewModel at a time.
     *
     * The operationId is created by each dialog and kept
     * stable during a retry of that confirmed request.
     */
    private fun post(
        operation: suspend () -> PostingReceipt,
        onSuccess: () -> Unit,
        successMessage: String = "تمت العملية بنجاح"
    ) {
        if (mutablePostingState.value.busy) return

        mutablePostingState.value = HomePostingState(
            busy = true
        )

        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                mutablePostingState.value = HomePostingState()
                throw cancelled
            } catch (error: Exception) {
                mutablePostingState.value = HomePostingState(
                    busy = false,
                    error = error.message
                        ?: "تعذر حفظ العملية؛ لم يتم التأكيد"
                )
                return@launch
            }

            mutablePostingState.value = HomePostingState(
                busy = false,
                message = successMessage
            )

            onSuccess()
        }
    }

    fun confirmManualBalance(request: com.najimwifi.app.domain.model.ManualBalanceRequest, onSuccess: () -> Unit) {
        post(operation = { com.najimwifi.app.data.repository.ManualBalanceRepository(database).adjust(request) }, onSuccess = onSuccess,
            successMessage = if (request.increase > 0) "تمت زيادة عدد الكروت بنجاح" else "تم إنقاص عدد الكروت بنجاح")
    }

    fun confirmDelivery(
        request: DeliveryRequest,
        onSuccess: () -> Unit
    ) {
        post(
            operation = {
                settlementService.confirmDelivery(request)
            },
            onSuccess = onSuccess
        )
    }

    fun confirmSettlement(
        request: SettlementRequest,
        onSuccess: () -> Unit
    ) {
        post(
            operation = {
                settlementService.confirmSettlement(request)
            },
            onSuccess = onSuccess
        )
    }
}