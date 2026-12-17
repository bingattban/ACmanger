package com.najimwifi.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.najimwifi.app.data.settings.sortPackages
import com.najimwifi.app.ui.settings.LocalPackageOrder

@Composable
internal fun rememberOrderedBalances(
    packages: List<HomePackageBalance>,
    counts: Map<String, Long>
): List<HomePackageBalance> {
    val order = LocalPackageOrder.current
    return remember(packages, order, counts) {
        sortPackages(packages, order, counts) { it.pkg }
    }
}
