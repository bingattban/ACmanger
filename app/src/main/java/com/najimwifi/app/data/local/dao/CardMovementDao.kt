package com.najimwifi.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.najimwifi.app.data.local.entity.CardMovementEntity
import kotlinx.coroutines.flow.Flow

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