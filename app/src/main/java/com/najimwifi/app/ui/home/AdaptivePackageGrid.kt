package com.najimwifi.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

private val PackageGridGap = 10.dp
private val WideGridThreshold = 488.dp

/** Keep at most three columns on phones and four on wider layouts.
 * Use actual measured pixels so rounding and system insets cannot cause overflow.
 */
internal fun packageGridColumns(availablePx: Int, tilePx: Int, gapPx: Int, wideThresholdPx: Int): Int {
    val limit = if (availablePx >= wideThresholdPx) 4 else 3
    return (limit downTo 1).firstOrNull { columns ->
        columns.toLong() * tilePx + (columns - 1L) * gapPx <= availablePx
    } ?: 1
}

/** Center each real row rather than reserving empty package slots. */
@Composable
internal fun <T> AdaptivePackageGrid(
    packages: List<T>,
    modifier: Modifier = Modifier,
    tile: @Composable (T) -> Unit
) {
    if (packages.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val columns = with(density) {
            packageGridColumns(
                constraints.maxWidth,
                PACKAGE_CARD_WIDTH.roundToPx(),
                PackageGridGap.roundToPx(),
                WideGridThreshold.roundToPx()
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PackageGridGap)
        ) {
            packages.chunked(columns).forEach { group ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PackageGridGap, Alignment.CenterHorizontally)
                ) {
                    group.forEach { tile(it) }
                }
            }
        }
    }
}
