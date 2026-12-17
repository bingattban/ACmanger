package com.najimwifi.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.AppSafeContent
import com.najimwifi.app.data.settings.AppearanceMode
import com.najimwifi.app.ui.home.PackageBalanceCard
import com.najimwifi.app.ui.home.AdaptivePackageGrid
import com.najimwifi.app.ui.home.HistoryCounters
import com.najimwifi.app.domain.model.SiteHistoryTotals
import com.najimwifi.app.ui.settings.PackageOrderingSection
import com.najimwifi.app.data.settings.PackageOrder
import com.najimwifi.app.data.settings.PackageSortKey
import com.najimwifi.app.data.settings.SettingsStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import com.najimwifi.app.ui.theme.NajimWifiTheme
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualUiAcceptanceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun packageCardsKeepDimensionsRtlOrderAndSelectionAcrossModes() {
        val appearance = mutableStateOf(AppearanceMode.LIGHT)
        val selected = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme(appearance.value) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PackageBalanceCard(
                            packageName = "فئة 200",
                            displayValue = "1,250",
                            colorArgb = 0xFFEF5350.toInt(),
                            modifier = Modifier.testTag("visual-package-first"),
                            selected = selected.value,
                            onClick = { selected.value = !selected.value }
                        )
                        PackageBalanceCard(
                            packageName = "فئة 500",
                            displayValue = "80",
                            colorArgb = 0xFF29B6F6.toInt(),
                            modifier = Modifier.testTag("visual-package-second")
                        )
                    }
                }
            }
        }

        val first = compose.onNodeWithTag("visual-package-first")
        val second = compose.onNodeWithTag("visual-package-second")
        fun verifyLayout() {
            first.assertIsDisplayed().assertWidthIsEqualTo(90.dp).assertHeightIsEqualTo(115.dp)
            second.assertIsDisplayed().assertWidthIsEqualTo(90.dp).assertHeightIsEqualTo(115.dp)
            assertTrue(
                "First package must be to the right of the second in RTL",
                first.fetchSemanticsNode().boundsInRoot.left > second.fetchSemanticsNode().boundsInRoot.left
            )
            compose.onNodeWithText("1,250").assertIsDisplayed()
        }

        verifyLayout()
        first.performClick()
        compose.onNodeWithText("✓ محددة").assertIsDisplayed()

        compose.runOnIdle { appearance.value = AppearanceMode.DARK }
        verifyLayout()
        compose.onNodeWithText("✓ محددة").assertIsDisplayed()
        first.performClick()
        compose.onNodeWithText("✓ محددة").assertDoesNotExist()

        compose.runOnIdle { appearance.value = AppearanceMode.LIGHT }
        verifyLayout()
    }

    @Test fun appContentReservesChangingSystemInsetsInRtl() {
        val top = mutableStateOf(36.dp)
        val bottom = mutableStateOf(24.dp)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme(AppearanceMode.LIGHT) {
                    AppSafeContent(
                        modifier = Modifier.testTag("safe-root"),
                        insets = WindowInsets(left = 12.dp, top = top.value, right = 8.dp, bottom = bottom.value)
                    ) {
                        Box(Modifier.fillMaxSize().testTag("safe-content"))
                    }
                }
            }
        }

        fun verify(expectedTop: Int, expectedBottom: Int) {
            val root = compose.onNodeWithTag("safe-root").fetchSemanticsNode().boundsInRoot
            val content = compose.onNodeWithTag("safe-content").fetchSemanticsNode().boundsInRoot
            with(compose.density) {
                assertEquals(12.dp.roundToPx().toFloat(), content.left - root.left, 1f)
                assertEquals(8.dp.roundToPx().toFloat(), root.right - content.right, 1f)
                assertEquals(expectedTop.dp.roundToPx().toFloat(), content.top - root.top, 1f)
                assertEquals(expectedBottom.dp.roundToPx().toFloat(), root.bottom - content.bottom, 1f)
            }
        }

        verify(36, 24)
        compose.runOnIdle {
            top.value = 48.dp
            bottom.value = 96.dp
        }
        verify(48, 96)
        compose.runOnIdle {
            top.value = 0.dp
            bottom.value = 0.dp
        }
        verify(0, 0)
    }


    @Test fun packageGridReflowsAndCentersPartialRowsWithoutChangingTileSize() {
        val width = mutableStateOf(210.dp)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme(AppearanceMode.LIGHT) {
                    AdaptivePackageGrid(
                        packages = listOf(1, 2, 3),
                        modifier = Modifier.width(width.value).testTag("adaptive-grid")
                    ) { index ->
                        PackageBalanceCard(
                            packageName = "فئة $index",
                            displayValue = "10",
                            colorArgb = 0xFF29B6F6.toInt(),
                            modifier = Modifier.testTag("adaptive-tile-$index")
                        )
                    }
                }
            }
        }
        fun bounds(index: Int) = compose.onNodeWithTag("adaptive-tile-$index")
            .assertIsDisplayed().assertWidthIsEqualTo(90.dp).assertHeightIsEqualTo(115.dp)
            .fetchSemanticsNode().boundsInRoot

        val first = bounds(1)
        val second = bounds(2)
        val third = bounds(3)
        val grid = compose.onNodeWithTag("adaptive-grid").fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, second.top, 1f)
        assertTrue(first.left > second.left)
        assertTrue(third.top >= first.bottom)
        assertEquals((grid.left + grid.right) / 2f, (third.left + third.right) / 2f, 1f)
        assertTrue(second.left >= grid.left - 1f)
        assertTrue(first.right <= grid.right + 1f)

        compose.runOnIdle { width.value = 310.dp }
        val wideFirst = bounds(1)
        val wideSecond = bounds(2)
        val wideThird = bounds(3)
        val wideGrid = compose.onNodeWithTag("adaptive-grid").fetchSemanticsNode().boundsInRoot
        assertEquals(wideFirst.top, wideSecond.top, 1f)
        assertEquals(wideFirst.top, wideThird.top, 1f)
        assertTrue(wideFirst.left > wideSecond.left && wideSecond.left > wideThird.left)
        assertTrue(wideThird.left >= wideGrid.left - 1f)
        assertTrue(wideFirst.right <= wideGrid.right + 1f)
    }


    @Test fun historyCountersHaveEqualMeasuredWidthAndHeight() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme(AppearanceMode.LIGHT) {
                    Box(Modifier.width(300.dp)) {
                        HistoryCounters(SiteHistoryTotals(1000, 800, 123456789))
                    }
                }
            }
        }
        val bounds = (0..2).map {
            compose.onNodeWithTag("history-counter-$it").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        bounds.drop(1).forEach {
            assertEquals(bounds.first().width, it.width, 1f)
            assertEquals(bounds.first().height, it.height, 1f)
            assertEquals(bounds.first().top, it.top, 1f)
        }
        assertTrue(bounds[0].left > bounds[1].left && bounds[1].left > bounds[2].left)
    }

    @Test fun packageOrderDropdownsChangeCriterionAndDirection() {
        val selected = mutableStateOf(PackageOrder())
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme(AppearanceMode.LIGHT) {
                    PackageOrderingSection(selected.value) { selected.value = it }
                }
            }
        }
        compose.onNodeWithText("ترتيب الباقات حسب").assertIsDisplayed()
        compose.onNodeWithText("القيمة").performClick()
        compose.onNodeWithText("تاريخ الإضافة").performClick()
        compose.onNodeWithText("من الأقدم للأحدث").performClick()
        compose.onNodeWithText("من الأحدث للأقدم").performClick()
        compose.runOnIdle { assertEquals(PackageOrder(PackageSortKey.ADDED_DATE, false), selected.value) }
        compose.onNodeWithText("تاريخ الإضافة").performClick()
        compose.onNodeWithText("ترتيب أبجدي").performClick()
        compose.onNodeWithText("من ي~أ").assertIsDisplayed()
        compose.onNodeWithText("ترتيب أبجدي").performClick()
        compose.onNodeWithText("عدد الكروت").performClick()
        compose.onNodeWithText("من الأكبر للأصغر").assertIsDisplayed()
    }

    @Test fun packageOrderPersistsAcrossSettingsStoreInstances() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        val previous = store.settings.first().packageOrder
        val changed = PackageOrder(PackageSortKey.CARD_COUNT, false)
        try {
            store.setPackageOrder(changed)
            assertEquals(changed, SettingsStore(context).settings.first().packageOrder)
        } finally {
            store.setPackageOrder(previous)
        }
    }

}
