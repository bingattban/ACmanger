package com.najimwifi.app.ui.home

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.ButtonDefaults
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

import kotlinx.coroutines.delay

private enum class SimpleAction { ADD, SETTLE }

@Composable
fun CustomerDetailsScreen(
    viewModel: HomeViewModel,
    customerId: String,
    onBack: () -> Unit,
    onOpenPackage: (String) -> Unit,
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val detailsFlow = remember(viewModel, customerId) { viewModel.observeCustomerDetails(customerId) }
    val state by detailsFlow.collectAsState()
    val posting by viewModel.postingState.collectAsState()
    val action = remember(customerId) { mutableStateOf<SimpleAction?>(null) }
    val customer = state.customer
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columns = if (screenWidthDp < 370) 2 else if (screenWidthDp >= 520) 4 else 3
    val packageGroups = remember(state.packages, columns) {
        state.packages.chunked(columns)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StitchPageHeader(customer?.name ?: "العميل", onBack = onBack, actions = {
                IconButton(onClick = onOpenHistory, enabled = customer != null) {
                    Icon(Icons.Rounded.History, contentDescription = "سجل عمليات الموقع")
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
                    color = MaterialTheme.colorScheme.errorContainer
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
                        color = MaterialTheme.colorScheme.tertiary,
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
                Spacer(Modifier.height(8.dp))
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
                        "${state.packages.size} فئات",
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
                                        displayValue = row.quantity.toString(),
                                        colorArgb = row.pkg.colorArgb,
                                        onClick = { onOpenPackage(row.pkg.id) }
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
        if (customer != null) {
            // Always on screen, outside vertical scroll as requested by the owner.
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { viewModel.clearPostingMessage(); action.value = SimpleAction.ADD },
                        enabled = !posting.busy && customer.isActive && state.packages.any { it.pkg.isActive },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            "إضافة",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FilledTonalButton(
                        onClick = { viewModel.clearPostingMessage(); action.value = SimpleAction.SETTLE },
                        enabled = !posting.busy && state.packages.any { it.quantity > 0L },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "محاسبة",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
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
                    "تمت العملية بنجاح",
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
            shape = RoundedCornerShape(24.dp)
        )
    }
    if (customer != null) {
        if (action.value == SimpleAction.ADD) {
            DeliveryDialog(
                customerId = customer.id,
                customerName = customer.name,
                customerLocation = customer.location,
                packages = state.packages,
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
                previousDebtMinor = state.debtMinor,
                busy = posting.busy,
                error = posting.error,
                previewSettlement = viewModel::previewSettlement,
                onDismiss = { if (!posting.busy) action.value = null },
                onConfirm = { request -> viewModel.confirmSettlement(request) { action.value = null } }
            )
        }
    }
}