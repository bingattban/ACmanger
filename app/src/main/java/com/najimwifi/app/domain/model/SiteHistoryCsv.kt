package com.najimwifi.app.domain.model

import java.io.Writer
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Only the selected history rows are exported. No database or unrelated customer data. */
object SiteHistoryCsv {
    private val date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT).withZone(reportingZone)

    // Neutralize formula-like text even after leading whitespace; numeric columns are typed values.
    private fun text(value: String): String {
        val first = value.trimStart().firstOrNull()
        val safe = if (first in listOf('=', '+', '-', '@', '\uFF1D', '\uFF0B', '\uFF0D', '\uFF20') ||
            value.startsWith('\t') || value.startsWith('\r') || value.startsWith('\n')) "'$value" else value
        return "\""+safe.replace("\"", "\"\"")+"\""
    }

    fun write(output: Writer, rows: List<SiteHistoryRow>, customerFallback: String = "") {
        output.write("\uFEFF")
        output.write(listOf("العميل", "الباقة", "نوع العملية", "التاريخ والوقت", "عدد الكروت", "الكروت المتبقية", "المبلغ المستحق").joinToString(",") { text(it) })
        output.write("\r\n")
        for (row in rows) {
            output.write(listOf(
                text(row.customerName.ifBlank { customerFallback }), text(row.packageName.ifBlank { row.packageId }),
                text(row.operationLabel()), text(date.format(Instant.ofEpochMilli(row.occurredAt))),
                row.quantity.toString(), row.remaining?.toString().orEmpty(), row.amountDueMinor?.toString().orEmpty()
            ).joinToString(","))
            output.write("\r\n")
        }
        output.flush()
    }
}
