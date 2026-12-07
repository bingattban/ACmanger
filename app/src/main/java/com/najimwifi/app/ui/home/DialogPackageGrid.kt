package com.najimwifi.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Two equal-width package columns inside the delivery and settlement dialogs. */
@Composable
internal fun DialogPackageGrid(
    packages: List<HomePackageBalance>,
    displayValue: (HomePackageBalance) -> String,
    caption: String,
    isSelected: (HomePackageBalance) -> Boolean,
    enabled: Boolean,
    onSelect: (HomePackageBalance) -> Unit
) {
    val columns = 2
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tileWidth = (maxWidth - 10.dp) / columns
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            packages.chunked(columns).forEach { group ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    group.forEach { row ->
                        PackageBalanceCard(
                            packageName = row.pkg.name,
                            displayValue = displayValue(row),
                            colorArgb = row.pkg.colorArgb,
                            onClick = if (enabled) ({ onSelect(row) }) else null,
                            caption = caption,
                            selected = isSelected(row),
                            compact = true,
                            cardWidth = tileWidth,
                            cardHeight = 110.dp
                        )
                    }
                    repeat(columns - group.size) {
                        Spacer(Modifier.width(tileWidth))
                    }
                }
            }
        }
    }
}
