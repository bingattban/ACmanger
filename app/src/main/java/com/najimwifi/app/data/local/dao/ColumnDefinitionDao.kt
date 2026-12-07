package com.najimwifi.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverters
import com.najimwifi.app.data.local.entity.ColumnConverters
import com.najimwifi.app.data.local.entity.ColumnDefinitionEntity
import com.najimwifi.app.data.local.entity.OptionalColumnCellEntity
import com.najimwifi.app.domain.model.ColumnTarget
import kotlinx.coroutines.flow.Flow

@Dao
@TypeConverters(ColumnConverters::class)
interface ColumnDefinitionDao {

    @Query("""
        SELECT * FROM column_definitions
        WHERE target = :target
        ORDER BY displayOrder, id
    """)
    fun observeColumns(
        target: ColumnTarget
    ): Flow<List<ColumnDefinitionEntity>>

    @Query("""
        SELECT * FROM column_definitions
        WHERE id = :id LIMIT 1
    """)
    suspend fun findColumn(
        id: String
    ): ColumnDefinitionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCell(
        cell: OptionalColumnCellEntity
    )

    @Query("""
        DELETE FROM optional_column_cells
        WHERE columnId = :columnId
          AND rowKind = :kind
          AND rowId = :rowId
    """)
    suspend fun removeCell(
        columnId: String,
        kind: String,
        rowId: String
    ): Int

    @Query("""
        SELECT c.* FROM optional_column_cells AS c
        WHERE (
            c.rowKind = 'CARD_MOVEMENT'
            AND EXISTS (
                SELECT 1 FROM card_movements AS m
                WHERE m.id = c.rowId
                  AND m.customerId = :customerId
                  AND m.packageId = :packageId
            )
        ) OR (
            c.rowKind = 'SETTLEMENT_LINE'
            AND EXISTS (
                SELECT 1
                FROM settlement_lines AS l
                INNER JOIN settlement_groups AS g
                    ON g.id = l.settlementGroupId
                WHERE l.id = c.rowId
                  AND g.customerId = :customerId
                  AND l.packageId = :packageId
            )
        )
        ORDER BY c.rowKind, c.rowId, c.columnId
    """)
    fun observePackageJournalCells(
        customerId: String,
        packageId: String
    ): Flow<List<OptionalColumnCellEntity>>
}

data class PositiveConsignmentRow(
    val packageId: String,
    val onHand: Long
)

@Dao
interface ConsignmentSnapshotDao {

    @Query("""
        SELECT packageId,
            SUM(
                CASE
                    WHEN effect = 'INCREASE' THEN quantity
                    ELSE -quantity
                END
            ) AS onHand
        FROM card_movements
        WHERE customerId = :customerId
        GROUP BY packageId
        HAVING SUM(
            CASE
                WHEN effect = 'INCREASE' THEN quantity
                ELSE -quantity
            END
        ) > 0
        ORDER BY packageId
    """)
    suspend fun positiveBalances(
        customerId: String
    ): List<PositiveConsignmentRow>
}