package com.najimwifi.app.ui.home

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.najimwifi.app.ui.theme.CustomerAvatar
import com.najimwifi.app.ui.management.ManagementViewModel
import com.najimwifi.app.ui.theme.StitchEmptyState
import com.najimwifi.app.ui.theme.StitchTag
import com.najimwifi.app.ui.theme.westernDigits
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val homeMonthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("ar"))

/** Stitch light/dark home. Counts reflect real shop balances, never invented sales. */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    managementViewModel: ManagementViewModel,
    onOpenSettings: () -> Unit,
    onOpenCustomer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsState()
    val search = rememberSaveable { mutableStateOf("") }
    var catalogAction by remember { mutableStateOf<CatalogAction?>(null) }
    val notice by managementViewModel.notices.collectAsState()
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(TRANSIENT_FEEDBACK_MILLIS)
            managementViewModel.dismissMessage()
        }
    }
    val today by produceState(LocalDate.now()) {
        while (true) { value = LocalDate.now(); delay(60_000L) }
    }
    val month = remember(today) {
        westernDigits(today.format(homeMonthFormatter))
    }
    val customers = remember(state.customers, search.value) {
        val query = search.value.trim()
        if (query.isEmpty()) state.customers else state.customers.filter { row ->
            row.customer.name.contains(query, ignoreCase = true) ||
                row.customer.location.contains(query, ignoreCase = true)
        }
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columns = if (screenWidthDp < 370) 2 else if (screenWidthDp >= 520) 4 else 3
    val packageGroups = remember(state.packages, columns) {
        state.packages.chunked(columns)
    }

    Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 16.dp)
    ) {
        item(key = "month", contentType = "header") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = "الإعدادات")
                        }
                    }
                    StitchTag(
                        "إدارة المبيعات",
                        color = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                    StitchTag(
                        month,
                        color = MaterialTheme.colorScheme.tertiary,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "مبيعات شهر $month",
                    style = MaterialTheme.typography.headlineLarge, // Tajawal Bold
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        item(key = "counters", contentType = "packages") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "فئات الكروت",
                        style = MaterialTheme.typography.titleLarge, // Tajawal Bold
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { catalogAction = CatalogAction.ADD_PACKAGE }) {
                            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "إضافة فئة")
                        }
                        IconButton(onClick = { catalogAction = CatalogAction.EDIT_PACKAGES }) {
                            Icon(Icons.Rounded.EditNote, contentDescription = "تعديل الفئات")
                        }
                    }
                }
                if (state.packages.isEmpty() && !state.loading) {
                    Text(
                        "لا توجد فئات",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        packageGroups.forEach { group ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                            ) {
                                group.forEach { item ->
                                    PackageBalanceCard(
                                        packageName = item.pkg.name,
                                        displayValue = item.quantity.toString(),
                                        colorArgb = item.pkg.colorArgb,
                                        compact = true
                                    )
                                }
                                repeat(columns - group.size) { Spacer(Modifier.width(PACKAGE_CARD_WIDTH)) }
                            }
                        }
                    }
                }
            }
        }
        item(key = "search", contentType = "search") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "العملاء",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { catalogAction = CatalogAction.ADD_CUSTOMER }) {
                            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "إضافة عميل")
                        }
                        IconButton(onClick = { catalogAction = CatalogAction.EDIT_CUSTOMERS }) {
                            Icon(Icons.Rounded.EditNote, contentDescription = "تعديل العملاء")
                        }
                    }
                }
                OutlinedTextField(
                    value = search.value,
                    onValueChange = { search.value = it },
                    placeholder = { Text("ابحث عن عميل أو موقع") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.padding(end = 8.dp)) },
                    trailingIcon = {
                        if (search.value.isNotEmpty()) IconButton(onClick = { search.value = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
        if (state.loading) {
            item(key = "loading", contentType = "status") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
        state.error?.let { issue ->
            item(key = "error", contentType = "status") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        issue,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        if (customers.isEmpty() && !state.loading && state.error == null) {
            item(key = "empty", contentType = "status") {
                StitchEmptyState(
                    icon = Icons.Rounded.PersonOff,
                    title = "لا يوجد عملاء",
                    subtitle = "لم يتم العثور على عملاء مطابقين لبحثك.",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        items(customers, key = { it.customer.id }, contentType = { "customer_row" }) { row ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCustomer(row.customer.id) },
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp), // Soft shadow
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface) // Pure white
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CustomerAvatar(row.customer.name)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            row.customer.name,
                            style = MaterialTheme.typography.titleMedium, // Tajawal Bold
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "الموقع: ${row.customer.location}",
                            style = MaterialTheme.typography.bodySmall, // Cairo Regular
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            "${row.cardCount} كرت",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = "فتح تفاصيل العميل",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        item(key = "bottom", contentType = "spacer") { Spacer(Modifier.padding(bottom = 8.dp)) }
    }
    HomeCatalogDialogs(
        viewModel = managementViewModel,
        action = catalogAction,
        onClose = { catalogAction = null }
    )
    notice?.let { message ->
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            shadowElevation = 6.dp
        ) {
            Text(
                message,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
    }
}
