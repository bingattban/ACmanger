package com.najimwifi.app.data.settings

import com.najimwifi.app.domain.model.Package
import java.text.Collator
import java.util.Locale

enum class PackageSortKey(val label: String) {
    VALUE("القيمة"),
    ADDED_DATE("تاريخ الإضافة"),
    NAME("ترتيب أبجدي"),
    CARD_COUNT("عدد الكروت");

    fun directionLabel(ascending: Boolean): String = when (this) {
        VALUE, CARD_COUNT -> if (ascending) "من الأصغر للأكبر" else "من الأكبر للأصغر"
        ADDED_DATE -> if (ascending) "من الأقدم للأحدث" else "من الأحدث للأقدم"
        NAME -> if (ascending) "من أ~ي" else "من ي~أ"
    }
}

data class PackageOrder(
    val key: PackageSortKey = PackageSortKey.VALUE,
    val ascending: Boolean = true
)

/** Display-only ordering. Counts are the current aggregate stock across all sites. */
fun <T> sortPackages(
    items: List<T>,
    order: PackageOrder,
    counts: Map<String, Long>,
    packageOf: (T) -> Package
): List<T> {
    val arabic = Collator.getInstance(Locale.forLanguageTag("ar"))
    return items.sortedWith { left, right ->
        val a = packageOf(left)
        val b = packageOf(right)
        // Swap operands for descending order rather than negating a comparator result.
        val first = if (order.ascending) a else b
        val second = if (order.ascending) b else a
        val comparison = when (order.key) {
            PackageSortKey.VALUE -> first.nominalValueMinor.compareTo(second.nominalValueMinor)
            PackageSortKey.ADDED_DATE -> first.createdAtEpochMillis.compareTo(second.createdAtEpochMillis)
            PackageSortKey.NAME -> arabic.compare(first.name, second.name)
            PackageSortKey.CARD_COUNT -> (counts[first.id] ?: 0L).compareTo(counts[second.id] ?: 0L)
        }
        if (comparison != 0) comparison else a.id.compareTo(b.id)
    }
}
