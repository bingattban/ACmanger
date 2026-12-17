package com.najimwifi.app.ui.management

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.najimwifi.app.domain.model.Package
import com.najimwifi.app.data.settings.sortPackages
import com.najimwifi.app.ui.settings.LocalPackageOrder
import com.najimwifi.app.ui.settings.LocalPackageCounts
import com.najimwifi.app.ui.home.PackageBalanceCard
import com.najimwifi.app.ui.theme.StitchEmptyState
import com.najimwifi.app.ui.theme.StitchPageHeader
import com.najimwifi.app.ui.theme.StitchTag
import com.najimwifi.app.ui.theme.formatGroupedNumber
import com.najimwifi.app.ui.theme.najimCardBorder
import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors
import java.util.Locale

@Composable
fun PackageListScreen(
    packages: List<Package>, busy: Boolean, onBack: () -> Unit, onAdd: () -> Unit,
    onEdit: (Package) -> Unit, onToggle: (Package) -> Unit, onRemove: (Package) -> Unit,
    modifier: Modifier = Modifier,
    allowAdd: Boolean = true
) {
    var search by remember { mutableStateOf("") }
    val query = search.trim().lowercase(Locale.ROOT)
    val order = LocalPackageOrder.current
    val counts = LocalPackageCounts.current
    val ordered = remember(packages, order, counts) {
        sortPackages(packages, order, counts) { it }
    }
    val visible = remember(ordered, query) {
        if (query.isEmpty()) ordered else ordered.filter {
            it.name.lowercase(Locale.ROOT).contains(query) ||
                it.nominalValueMinor.toString().contains(query)
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 20.dp)
    ) {
        item("header") { StitchPageHeader("الباقات", onBack = onBack) }
        item("controls") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StitchTag(
                    "${formatGroupedNumber(visible.size.toLong())} باقة",
                    color = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
                if (allowAdd) Button(
                    onClick = onAdd,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        "إضافة باقة",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        item("search") {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("ابحث باسم الفئة أو قيمتها") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (search.isNotEmpty()) IconButton(onClick = { search = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = softOutlinedTextFieldColors()
            )
        }
        if (visible.isEmpty()) {
            item("empty") {
                StitchEmptyState(
                    icon = Icons.Rounded.Inventory2,
                    title = if (query.isEmpty()) "لا توجد باقات" else "لا توجد نتائج مطابقة",
                    subtitle = if (query.isEmpty()) "لا توجد فئات لتعديلها؛ استخدم إضافة فئة من الرئيسية" else "جرب البحث بكلمات مختلفة",
                    actionLabel = if (allowAdd && query.isEmpty()) "إضافة باقة" else null,
                    onAction = if (allowAdd && query.isEmpty()) onAdd else null
                )
            }
        }
        items(visible, key = { it.id }) { pkg ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = najimCardBorder()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PackageBalanceCard(
                            pkg.name,
                            formatGroupedNumber(pkg.nominalValueMinor),
                            pkg.colorArgb,
                            caption = "قيمة الباقة"
                        )
                        if (!pkg.isActive) {
                            StitchTag(
                                "موقوف",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        } else {
                            StitchTag(
                                "نشط",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(onClick = { onEdit(pkg) }, enabled = !busy) {
                            Text(
                                "تعديل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = { onToggle(pkg) }, enabled = !busy) {
                            Text(
                                if (pkg.isActive) "إيقاف" else "تفعيل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = { onRemove(pkg) }, enabled = !busy) {
                            Text(
                                "حذف",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}