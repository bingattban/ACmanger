package com.najimwifi.app.ui.home

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.najimwifi.app.ui.theme.StitchPageHeader
import com.najimwifi.app.ui.theme.StitchTag
import com.najimwifi.app.ui.theme.formatGroupedNumber
import com.najimwifi.app.ui.theme.najimCardBorder
import com.najimwifi.app.ui.theme.tabularNumbers

import kotlinx.coroutines.delay

private enum class SimpleAction { CHOOSE, ADD, SETTLE, EDIT }

@Composable
fun CustomerDetailsScreen(
    viewModel: HomeViewModel,
    customerId: String,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val detailsFlow = remember(viewModel, customerId) { viewModel.observeCustomerDetails(customerId) }
    val state by detailsFlow.collectAsState()
    val posting by viewModel.postingState.collectAsState()
    val action = remember(customerId) { mutableStateOf<SimpleAction?>(null) }
    val chosenPackageId = remember(customerId) { mutableStateOf<String?>(null) }
    val chosen = state.packages.firstOrNull { it.pkg.id == chosenPackageId.value }
    val customer = state.customer
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columns = if (screenWidthDp < 370) 2 else if (screenWidthDp >= 520) 4 else 3
    val packageGroups = remember(state.packages, columns) {
        state.packages.chunked(columns)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StitchPageHeader(customer?.name ?: "العميل", onBack = onBack, actions = {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, border = najimCardBorder()) {
                    IconButton(onClick = onOpenHistory, enabled = customer != null) {
                        Icon(Icons.Rounded.History, contentDescription = "سجل عمليات الموقع")
                    }
                }
            })
            if (state.loading) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            state.error?.let {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                ) {
                    Text(
                        it,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            if (customer != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StitchTag(
                        "الموقع: ${customer.location}",
                        modifier = Modifier.weight(1f, fill = false),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                    if (!customer.isActive) {
                        StitchTag(
                            "العميل موقوف",
                            color = MaterialTheme.colorScheme.error,
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = najimCardBorder()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("إجمالي الكروت", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(remember(state.packages) {
                                runCatching {
                                    formatGroupedNumber(state.packages.fold(0L) { total, row -> Math.addExact(total, row.quantity) })
                                }.getOrDefault("يتجاوز نطاق العرض")
                            },
                                style = MaterialTheme.typography.headlineSmall.tabularNumbers(),
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("الفئات ذات الرصيد", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${formatGroupedNumber(state.packages.count { it.quantity > 0L }.toLong())} / ${formatGroupedNumber(state.packages.size.toLong())}",
                                style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "فئات الكروت",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StitchTag(
                        "${formatGroupedNumber(state.packages.size.toLong())} فئات",
                        color = MaterialTheme.colorScheme.secondary,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                }
                if (state.packages.isEmpty()) {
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
                                group.forEach { row ->
                                    PackageBalanceCard(
                                        packageName = row.pkg.name,
                                        displayValue = formatGroupedNumber(row.quantity),
                                        colorArgb = row.pkg.colorArgb,
                                        onClick = {
                                            if (!posting.busy && !state.loading && state.error == null) {
                                                viewModel.clearPostingMessage()
                                                chosenPackageId.value = row.pkg.id
                                                action.value = SimpleAction.CHOOSE
                                            }
                                        }
                                    )
                                }
                                repeat(columns - group.size) { Spacer(Modifier.width(PACKAGE_CARD_WIDTH)) }
                            }
                        }
                    }
                }
                if (posting.busy) {
                    StitchTag(
                        "جارٍ حفظ العملية",
                        color = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                }
            } else if (!state.loading && state.error == null) {
                Text(
                    "العميل غير موجود",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    LaunchedEffect(posting.message, posting.error) {
        if (posting.message != null || posting.error != null) {
            delay(TRANSIENT_FEEDBACK_MILLIS)
            viewModel.clearPostingMessage()
        }
    }
    posting.message?.let {
        AlertDialog(
            onDismissRequest = viewModel::clearPostingMessage,
            title = {
                Text(
                    it,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearPostingMessage) {
                    Text(
                        "حسنًا",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
    if (customer != null && chosen != null) {
        if (action.value == SimpleAction.CHOOSE) {
            AlertDialog(
                onDismissRequest = { action.value = null },
                title = { Text(chosen.pkg.name, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الرصيد الحالي: ${formatGroupedNumber(chosen.quantity)} كرت",
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(modifier = Modifier.fillMaxWidth(), enabled = customer.isActive && chosen.pkg.isActive,
                            onClick = { action.value = SimpleAction.ADD }) { Text("الإضافة") }
                        FilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = chosen.quantity > 0L,
                            onClick = { action.value = SimpleAction.SETTLE }) { Text("المحاسبة") }
                        androidx.compose.material3.OutlinedButton(modifier = Modifier.fillMaxWidth(),
                            onClick = { action.value = SimpleAction.EDIT }) { Text("تعديل") }
                    }
                },
                confirmButton = { TextButton(onClick = { action.value = null }) { Text("إلغاء") } },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surface
            )
        }
        if (action.value == SimpleAction.EDIT) {
            ManualBalanceDialog(
                customerId = customer.id, row = chosen, allowIncrease = customer.isActive && chosen.pkg.isActive,
                busy = posting.busy, error = posting.error,
                onDismiss = { if (!posting.busy) action.value = null },
                onConfirm = { request -> viewModel.confirmManualBalance(request) { action.value = null } }
            )
        }
        if (action.value == SimpleAction.ADD) {
            DeliveryDialog(
                customerId = customer.id,
                customerName = customer.name,
                customerLocation = customer.location,
                packages = state.packages,
                initialPackageId = chosen.pkg.id,
                busy = posting.busy,
                error = posting.error,
                onDismiss = { if (!posting.busy) action.value = null },
                onConfirm = { request -> viewModel.confirmDelivery(request) { action.value = null } }
            )
        }
        if (action.value == SimpleAction.SETTLE) {
            SettlementDialog(
                customerId = customer.id,
                customerName = customer.name,
                customerLocation = customer.location,
                packages = state.packages,
                initialPackageId = chosen.pkg.id,
                ledgerSnapshotMinor = state.ledgerSnapshotMinor,
                busy = posting.busy,
                error = posting.error,
                previewSettlement = viewModel::previewSettlement,
                onDismiss = { if (!posting.busy) action.value = null },
                onConfirm = { request -> viewModel.confirmSettlement(request) { action.value = null } }
            )
        }
    }
}