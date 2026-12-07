package com.najimwifi.app.ui.management

import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors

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
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.najimwifi.app.domain.model.Customer
import com.najimwifi.app.ui.theme.CustomerAvatar
import com.najimwifi.app.ui.theme.StitchEmptyState
import com.najimwifi.app.ui.theme.StitchPageHeader
import com.najimwifi.app.ui.theme.StitchTag
import java.util.Locale

@Composable
fun CustomerListScreen(
    customers: List<Customer>, busy: Boolean, onBack: () -> Unit, onAdd: () -> Unit,
    onEdit: (Customer) -> Unit, onToggle: (Customer) -> Unit, onRemove: (Customer) -> Unit,
    modifier: Modifier = Modifier,
    allowAdd: Boolean = true
) {
    var search by remember { mutableStateOf("") }
    val query = search.trim().lowercase(Locale.ROOT)
    val ordered = remember(customers) {
        customers.sortedWith(compareBy<Customer> { !it.isActive }.thenBy { it.name })
    }
    val visible = remember(ordered, query) {
        if (query.isEmpty()) ordered else ordered.filter {
            it.name.lowercase(Locale.ROOT).contains(query) ||
                it.location.lowercase(Locale.ROOT).contains(query)
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 16.dp)
    ) {
        item("header") { StitchPageHeader("العملاء", onBack = onBack) }
        item("controls") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StitchTag(
                    "${visible.size} عميل",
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
                        "إضافة عميل",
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
                placeholder = { Text("ابحث بالاسم أو الموقع") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.padding(end = 8.dp)) },
                shape = RoundedCornerShape(12.dp),
                colors = softOutlinedTextFieldColors()
            )
        }
        if (visible.isEmpty()) {
            item("empty") {
                StitchEmptyState(
                    icon = Icons.Rounded.PersonOff,
                    title = if (query.isEmpty()) "لا يوجد عملاء" else "لا توجد نتائج مطابقة",
                    subtitle = if (query.isEmpty()) "لا يوجد عملاء لتعديلهم؛ استخدم إضافة عميل من الرئيسية" else "جرب البحث بكلمات مختلفة",
                    actionLabel = if (allowAdd && query.isEmpty()) "إضافة عميل" else null,
                    onAction = if (allowAdd && query.isEmpty()) onAdd else null
                )
            }
        }
        items(visible, key = { it.id }) { customer ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomerAvatar(customer.name)
                        Text(
                            customer.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!customer.isActive) {
                            StitchTag(
                                "موقوف",
                                color = MaterialTheme.colorScheme.error,
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        }
                    }
                    Text(
                        "الموقع: ${customer.location}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(onClick = { onEdit(customer) }, enabled = !busy) {
                            Text(
                                "تعديل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = { onToggle(customer) }, enabled = !busy) {
                            Text(
                                if (customer.isActive) "إيقاف" else "تفعيل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = { onRemove(customer) }, enabled = !busy) {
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