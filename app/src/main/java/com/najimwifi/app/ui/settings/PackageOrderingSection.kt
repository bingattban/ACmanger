package com.najimwifi.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.najimwifi.app.data.settings.PackageOrder
import com.najimwifi.app.data.settings.PackageSortKey
import com.najimwifi.app.ui.theme.StitchPanel

internal val LocalPackageOrder = compositionLocalOf { PackageOrder() }
internal val LocalPackageCounts = compositionLocalOf<Map<String, Long>> { emptyMap() }

@Composable
internal fun PackageOrderingSection(order: PackageOrder, onChange: (PackageOrder) -> Unit) {
    StitchPanel {
        Text("ترتيب الباقات حسب", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        SortDropdown(order.key.label, PackageSortKey.entries.map { it.label }) { index ->
            onChange(order.copy(key = PackageSortKey.entries[index]))
        }
        val directions = listOf(order.key.directionLabel(true), order.key.directionLabel(false))
        SortDropdown(order.key.directionLabel(order.ascending), directions) { index ->
            onChange(order.copy(ascending = index == 0))
        }
    }
}

@Composable
private fun SortDropdown(selected: String, options: List<String>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(selected)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, label ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    expanded = false
                    onSelect(index)
                })
            }
        }
    }
}
