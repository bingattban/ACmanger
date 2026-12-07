package com.najimwifi.app.ui.home

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.najimwifi.app.data.local.entity.ColumnDefinitionEntity
import com.najimwifi.app.data.local.entity.OptionalColumnCellEntity
import com.najimwifi.app.domain.model.ColumnValueType
import com.najimwifi.app.domain.model.RequiredColumnKey
import com.najimwifi.app.ui.theme.StitchEmptyState
import com.najimwifi.app.ui.theme.StitchPageHeader
import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

private val ledgerDateFormatter = DateTimeFormatter.ofPattern("EEEE yyyy/MM/dd HH:mm", Locale.forLanguageTag("ar"))

private data class EditingJournalCell(
    val row: PackageJournalRow,
    val column: ColumnDefinitionEntity
)

@Composable
fun PackageLedgerScreen(
    viewModel: HomeViewModel,
    customerId: String,
    packageId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerFlow = remember(viewModel, customerId, packageId) {
        viewModel.observePackageLedger(customerId, packageId)
    }

    val state by ledgerFlow.collectAsState()
    val scope = rememberCoroutineScope()
    val horizontalScroll = rememberScrollState()

    var editing by remember { mutableStateOf<EditingJournalCell?>(null) }
    var enteredValue by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(saveError) {
        if (saveError != null) {
            delay(TRANSIENT_FEEDBACK_MILLIS)
            saveError = null
        }
    }

    val labels = remember(state.columns) {
        state.columns.mapNotNull { column -> column.requiredKey?.let { it to column.title } }.toMap()
    }

    val optionalColumns = remember(state.columns) { state.columns.filter { it.requiredKey == null && it.isActive } }

    val cellValues = remember(state.cells) { state.cells.associateBy { Triple(it.rowKind, it.rowId, it.columnId) } }

    fun displayTitle(key: RequiredColumnKey, fallback: String): String = labels[key] ?: fallback

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
    ) {
        item(key = "header", contentType = "header") {
            StitchPageHeader(title = "سجل حركات الباقة", onBack = onBack)
        }

        if (state.loading) {
            item(key = "loading", contentType = "status") {
                Row(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        state.error?.let { errorMsg ->
            item(key = "error", contentType = "status") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                    Text(errorMsg, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (!state.loading && state.error == null) {
            item(key = "summary", contentType = "summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("العميل: ${state.customer?.name ?: "غير معروف"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            PackageBalanceCard(
                                packageName = state.pkg?.name ?: "غير معروفة",
                                displayValue = state.quantity.toString(),
                                colorArgb = state.pkg?.colorArgb ?: 0xFF6750A4.toInt()
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }

            if (state.rows.isEmpty()) {
                item(key = "empty", contentType = "status") {
                    StitchEmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "لا توجد عمليات",
                        subtitle = "لم يتم تسجيل أي حركات لهذه الباقة بعد."
                    )
                }
            } else {
                item(key = "table_header", contentType = "table_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Card(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(horizontalScroll),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row {
                                LedgerTableCell(displayTitle(RequiredColumnKey.DATE, "التاريخ"), 175.dp, true)
                                LedgerTableCell(displayTitle(RequiredColumnKey.PACKAGE_NAME, "الباقة"), 185.dp, true)
                                LedgerTableCell(displayTitle(RequiredColumnKey.WITH_CUSTOMER, "معه"), 145.dp, true)
                                LedgerTableCell(displayTitle(RequiredColumnKey.REMAINING, "المتبقي"), 115.dp, true)
                                optionalColumns.forEach { column ->
                                    LedgerTableCell(column.title, 160.dp, true)
                                }
                            }
                        }
                    }
                }

                items(items = state.rows, key = { "${it.rowKind.name}:${it.rowId}" }, contentType = { "ledger_row" }) { row ->
                    val formattedDate = remember(row.committedAtEpochMillis) {
                        Instant.ofEpochMilli(row.committedAtEpochMillis).atZone(ZoneId.systemDefault()).format(ledgerDateFormatter)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Card(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(horizontalScroll),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row {
                                LedgerTableCell(formattedDate, 175.dp)
                                LedgerTableCell("${row.packageName}\nالقيمة: ${row.nominalValueMinor}\n${row.operationLabel}", 185.dp)
                                LedgerTableCell(row.withCustomer, 145.dp)
                                LedgerTableCell(row.remaining.orEmpty(), 115.dp)

                                optionalColumns.forEach { column ->
                                    val cell = cellValues[Triple(row.rowKind, row.rowId, column.id)]
                                    Column(modifier = Modifier.width(160.dp).padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(cell?.displayValue() ?: "—", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        TextButton(
                                            onClick = {
                                                editing = EditingJournalCell(row, column)
                                                enteredValue = cell?.displayValue().orEmpty()
                                                saveError = null
                                            }
                                        ) {
                                            Text("تحرير", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        Text(row.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }

            item(key = "footer_note", contentType = "footer") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        "القيم التاريخية محفوظة كما سُجلت. تغيير أسماء الأعمدة لا يغيّر بيانات المبيعات المحفوظة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    editing?.let { selected ->
        AlertDialog(
            onDismissRequest = { if (!saving) editing = null },
            title = { Text(selected.column.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("قيمة اختيارية لهذا السجل فقط. ترك الحقل فارغًا يمسح القيمة الاختيارية.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    OutlinedTextField(
                        value = enteredValue,
                        onValueChange = { enteredValue = it },
                        singleLine = selected.column.valueType != ColumnValueType.TEXT,
                        keyboardOptions = KeyboardOptions(keyboardType = if (selected.column.valueType == ColumnValueType.WHOLE_NUMBER) KeyboardType.Number else KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = softOutlinedTextFieldColors()
                    )

                    saveError?.let {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(it, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        if (!saving) {
                            saving = true
                            saveError = null
                            scope.launch {
                                try {
                                    viewModel.saveJournalCell(customerId, packageId, selected.row, selected.column.id, enteredValue)
                                    editing = null
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    saveError = error.message ?: "تعذر حفظ القيمة"
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    }
                ) { Text("حفظ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { editing = null }) {
                    Text("إلغاء", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
}

private fun OptionalColumnCellEntity.displayValue(): String = when (valueType) {
    ColumnValueType.TEXT -> textValue.orEmpty()
    ColumnValueType.WHOLE_NUMBER, ColumnValueType.MONEY_MINOR -> numberValue?.toString().orEmpty()
}

@Composable
private fun LedgerTableCell(value: String, width: Dp, header: Boolean = false) {
    Text(
        text = value,
        modifier = Modifier.width(width).padding(12.dp),
        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
        style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
        color = if (header) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    )
}