package com.najimwifi.app.ui.home

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.najimwifi.app.domain.model.Customer
import com.najimwifi.app.domain.model.Package
import com.najimwifi.app.ui.management.CustomerEditorDialog
import com.najimwifi.app.ui.management.CustomerListScreen
import com.najimwifi.app.ui.management.ManagementViewModel
import com.najimwifi.app.ui.management.PackageEditorDialog
import com.najimwifi.app.ui.management.PackageListScreen
import com.najimwifi.app.ui.management.RemovalDialog
import com.najimwifi.app.ui.theme.najimCardBorder

enum class CatalogAction { ADD_CUSTOMER, EDIT_CUSTOMERS, ADD_PACKAGE, EDIT_PACKAGES }

/** Editing lists are edit-only; creation is available exclusively via home add icons. */
@Composable
fun HomeCatalogDialogs(
    viewModel: ManagementViewModel,
    action: CatalogAction?,
    onClose: () -> Unit
) {
    if (action == null) return
    // Subscribe to the extra Room queries only while an editor or list is visible.
    val state by viewModel.state.collectAsState()
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var editingPackage by remember { mutableStateOf<Package?>(null) }
    var customerEditorOpen by remember { mutableStateOf(false) }
    var packageEditorOpen by remember { mutableStateOf(false) }
    var customerToRemove by remember { mutableStateOf<Customer?>(null) }
    var packageToRemove by remember { mutableStateOf<Package?>(null) }

    if (action == CatalogAction.EDIT_CUSTOMERS || action == CatalogAction.EDIT_PACKAGES) {
        Dialog(
            onDismissRequest = { if (!state.busy) onClose() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.84f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.background,
                border = najimCardBorder()
            ) {
                when (action) {
                    CatalogAction.EDIT_CUSTOMERS -> CustomerListScreen(
                        customers = state.customers,
                        busy = state.busy,
                        onBack = onClose,
                        onAdd = {},
                        allowAdd = false,
                        onEdit = { editingCustomer = it; customerEditorOpen = true },
                        onToggle = viewModel::toggleCustomer,
                        onRemove = { customerToRemove = it }
                    )
                    CatalogAction.EDIT_PACKAGES -> PackageListScreen(
                        packages = state.packages,
                        busy = state.busy,
                        onBack = onClose,
                        onAdd = {},
                        allowAdd = false,
                        onEdit = { editingPackage = it; packageEditorOpen = true },
                        onToggle = viewModel::togglePackage,
                        onRemove = { packageToRemove = it }
                    )
                    else -> Unit
                }
            }
        }
    }

    if (action == CatalogAction.ADD_CUSTOMER || customerEditorOpen) {
        CustomerEditorDialog(
            original = editingCustomer,
            busy = state.busy,
            onDismiss = {
                if (action == CatalogAction.ADD_CUSTOMER) onClose()
                else customerEditorOpen = false
            },
            onSave = { draft ->
                viewModel.saveCustomer(draft, editingCustomer) {
                    if (action == CatalogAction.ADD_CUSTOMER) onClose()
                    else customerEditorOpen = false
                }
            }
        )
    }
    if (action == CatalogAction.ADD_PACKAGE || packageEditorOpen) {
        PackageEditorDialog(
            original = editingPackage,
            existingPackages = state.packages,
            busy = state.busy,
            onDismiss = {
                if (action == CatalogAction.ADD_PACKAGE) onClose()
                else packageEditorOpen = false
            },
            onSave = { draft ->
                viewModel.savePackage(draft, editingPackage) {
                    if (action == CatalogAction.ADD_PACKAGE) onClose()
                    else packageEditorOpen = false
                }
            }
        )
    }
    customerToRemove?.let { customer ->
        RemovalDialog(
            subject = customer.name,
            busy = state.busy,
            onDismiss = { customerToRemove = null },
            onConfirm = {
                customerToRemove = null
                viewModel.removeCustomer(customer)
            }
        )
    }
    packageToRemove?.let { pkg ->
        RemovalDialog(
            subject = pkg.name,
            busy = state.busy,
            onDismiss = { packageToRemove = null },
            onConfirm = {
                packageToRemove = null
                viewModel.removePackage(pkg)
            }
        )
    }
}
