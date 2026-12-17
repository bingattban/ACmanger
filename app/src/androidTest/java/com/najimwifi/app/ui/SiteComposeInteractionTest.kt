package com.najimwifi.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.najimwifi.app.data.AccountingTestFixture
import com.najimwifi.app.data.repository.CatalogRepositoryImpl
import com.najimwifi.app.data.repository.SalesSummaryRepository
import com.najimwifi.app.domain.model.SalesDateRange
import com.najimwifi.app.ui.home.HomeScreen
import com.najimwifi.app.ui.management.ManagementViewModel
import com.najimwifi.app.ui.sales.SalesSummaryRoute
import kotlinx.coroutines.flow.first
import com.najimwifi.app.domain.contract.SettlementCountInput
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.model.SettlementMode
import com.najimwifi.app.domain.model.SiteHistoryTotals
import com.najimwifi.app.domain.model.siteHistoryTotals
import com.najimwifi.app.ui.home.CustomerDetailsScreen
import com.najimwifi.app.ui.home.HomeViewModel
import com.najimwifi.app.ui.home.SiteHistoryScreen
import com.najimwifi.app.ui.theme.NajimWifiTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real Compose screens, real repositories, isolated in-memory Room; never owner data. */
@RunWith(AndroidJUnit4::class)
class SiteComposeInteractionTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var fixture: AccountingTestFixture
    private lateinit var vm: HomeViewModel
    private val mounted = mutableStateOf(true)
    private val history = mutableStateOf(false)

    @Before fun setup() {
        fixture = AccountingTestFixture()
        runBlocking {
            fixture.seed()
            fixture.deliver(fixture.p200, 10, "ui-a")
            fixture.deliver(fixture.p500, 6, "ui-b")
            fixture.repo.settle(SettlementRequest("ui-settle-b", fixture.customer.id,
                SettlementMode.ONE, fixture.p500.id,
                listOf(SettlementCountInput(fixture.p500.id, 6, 4, fixture.snapshot(fixture.p500))),
                0, 0, confirmed = true))
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync { vm = HomeViewModel(fixture.db, CatalogRepositoryImpl(fixture.db)) }
    }

    @After fun teardown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            mounted.value = false
            if (::vm.isInitialized) vm.viewModelScope.cancel()
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        if (::fixture.isInitialized) fixture.close()
    }

    private fun await(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickText(label: String) {
        val matcher = hasText(label) and hasClickAction()
        await(matcher)
        compose.onNode(matcher).performClick()
    }

    private fun totals() = runBlocking {
        siteHistoryTotals(fixture.db.cardMovementDao().readSiteHistory(fixture.customer.id))
    }

    private fun mountSite() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme {
                    if (mounted.value) {
                        if (history.value) {
                            SiteHistoryScreen(vm, fixture.customer.id, onBack = { history.value = false })
                        } else {
                            CustomerDetailsScreen(vm, fixture.customer.id, onBack = {},
                                onOpenHistory = { history.value = true })
                        }
                    }
                }
            }
        }
    }

    @Test fun salesSummaryEntryCustomerSelectionAndConfirmedReset() {
        val reporting = SalesSummaryRepository(fixture.db)
        val showing = mutableStateOf(false)
        lateinit var management: ManagementViewModel
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            management = ManagementViewModel(CatalogRepositoryImpl(fixture.db))
        }
        try {
            compose.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NajimWifiTheme {
                        if (mounted.value) {
                            if (showing.value) SalesSummaryRoute(reporting, onBack = { showing.value = false })
                            else HomeScreen(vm, management, onOpenSettings = {}, onOpenCustomer = {},
                                onOpenSales = { showing.value = true })
                        }
                    }
                }
            }
            await(hasContentDescription("ملخص المبيعات"))
            compose.onNodeWithContentDescription("ملخص المبيعات").performClick()
            await(hasText("جميع العملاء"))
            val summaryList = compose.onNodeWithTag("sales-summary-list")
            summaryList.performScrollToNode(hasText("عدد العملاء") and hasClickAction())
            clickText("عدد العملاء")
            clickText(fixture.customer.name)
            await(hasText("الكروت لدى العميل"))
            summaryList.performScrollToNode(hasText("تصفير عدادات المبيعات") and hasClickAction())
            clickText("تصفير عدادات المبيعات")
            await(hasText("يشمل التصفير جميع الفترات", substring = true))
            clickText("إلغاء")
            assertEquals(2L, runBlocking { reporting.observeTotals(fixture.customer.id, SalesDateRange.ALL).first().soldCards })
            clickText("تصفير عدادات المبيعات")
            clickText("تأكيد")
            compose.waitUntil(timeoutMillis = 15_000) {
                runBlocking { reporting.observeTotals(fixture.customer.id, SalesDateRange.ALL).first().soldCards == 0L }
            }
            assertEquals(14L, runBlocking { reporting.observeTotals(fixture.customer.id, SalesDateRange.ALL).first().currentCards })
            assertEquals(2L, runBlocking { reporting.observeTotals(null, SalesDateRange.ALL, respectReset = false).first().soldCards })
            summaryList.performScrollToNode(hasText("جميع الفترات") and hasClickAction())
            clickText("جميع الفترات")
            clickText("هذا الشهر")
            clickText("التقارير والإحصائيات")
            await(hasText("التقارير التاريخية لا تتأثر بتصفير عدادات الملخص"))
            await(hasText(fixture.customer.name + " — " + fixture.customer.location))
            await(hasText("هذا الشهر:", substring = true))
            val reportList = compose.onNodeWithTag("sales-reports-list")
            reportList.performScrollToNode(hasText("إجمالي المبيعات"))
            reportList.performScrollToNode(hasText("مبلغ المحاسبة: 900"))
            compose.onAllNodes(hasText("مبلغ المحاسبة: 900")).onFirst().assertExists()
            compose.onNodeWithContentDescription("رجوع").performClick()
            summaryList.performScrollToNode(hasText("هذا الشهر") and hasClickAction())
            compose.onNodeWithText("هذا الشهر").assertExists()
            compose.onNodeWithContentDescription("رجوع").performClick()
            await(hasText(fixture.customer.name))
            compose.onNodeWithContentDescription("رجوع").performClick()
            await(hasText("جميع العملاء"))
            compose.onNodeWithContentDescription("رجوع").performClick()
            await(hasContentDescription("الإعدادات"))
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { management.viewModelScope.cancel() }
        }
    }

    @Test fun siteActionsAndHistoryRemovalThroughRealCompose() {
        mountSite()
        val packageA = hasText(fixture.p200.name) and hasClickAction()
        await(packageA and hasText("10"))
        clickText(fixture.p200.name)
        compose.onNodeWithText("الإضافة").assertIsEnabled()
        compose.onNodeWithText("المحاسبة").assertIsEnabled()
        compose.onNodeWithText("تعديل").assertIsEnabled()
        clickText("الإضافة")
        await(hasText("إضافة كروت للعميل"))
        clickText("إلغاء")
        clickText(fixture.p200.name)
        clickText("المحاسبة")
        await(hasText("محاسبة العميل"))
        clickText("إلغاء")
        clickText(fixture.p200.name)
        clickText("تعديل")
        compose.onNodeWithText("تأكيد").assertIsNotEnabled()
        compose.onNodeWithTag("site-manual-decrease").performTextInput("11")
        compose.onNodeWithText("تأكيد").assertIsNotEnabled()
        clickText("إلغاء")
        assertEquals(10L, runBlocking { fixture.cards(fixture.p200) })
        clickText(fixture.p200.name)
        clickText("تعديل")
        compose.onNodeWithTag("site-manual-increase").performTextInput("5")
        compose.onNodeWithText("العدد بعد التعديل: 15").assertExists()
        clickText("تأكيد")
        await(packageA and hasText("15"))
        val feedback = hasText("تمت زيادة عدد الكروت بنجاح")
        if (compose.onAllNodes(feedback).fetchSemanticsNodes().isNotEmpty()) {
            clickText("حسنًا")
        }
        assertEquals(15L, runBlocking { fixture.cards(fixture.p200) })
        assertEquals(900L, runBlocking { fixture.debt() })
        assertEquals(SiteHistoryTotals(16, 2, 900), totals())

        compose.onNodeWithContentDescription("سجل عمليات الموقع").performClick()
        await(hasText("مجموع الكروت المعطاة"))
        val historyList = compose.onNodeWithTag("site-history-list")
        historyList.performScrollToNode(hasText(fixture.p200.name) and hasClickAction())
        clickText(fixture.p200.name)
        historyList.performScrollToNode(hasText("حذف المحدد") and hasClickAction())
        compose.onNodeWithText("حذف المحدد").assertIsNotEnabled()
        historyList.performScrollToNode(isToggleable())
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        historyList.performScrollToNode(hasText("حذف المحدد") and hasClickAction())
        clickText("حذف المحدد")
        clickText("إلغاء")
        assertEquals(SiteHistoryTotals(16, 2, 900), totals())
        clickText("حذف المحدد")
        clickText("تأكيد")
        historyList.performScrollToNode(hasText("لا توجد عمليات لهذه الباقة"))
        assertEquals(SiteHistoryTotals(6, 2, 900), totals())
        historyList.performScrollToNode(hasText("الأرشيف") and hasClickAction())
        clickText("الأرشيف")
        await(hasText("عرض فقط"))
        clickText("الفلاتر")
        clickText("جميع العمليات")
        clickText("تعديل الرصيد")
        clickText("تطبيق")
        historyList.performScrollToNode(hasText("تعديل الرصيد: زيادة"))
        compose.onNodeWithText("حذف المحدد").assertDoesNotExist()
        historyList.performScrollToNode(hasText("الفلاتر") and hasClickAction())
        clickText("الفلاتر")
        clickText("إزالة الفلاتر")
        clickText("تطبيق")
        historyList.performScrollToNode(hasText("السجل النشط") and hasClickAction())
        clickText("السجل النشط")
        historyList.performScrollToNode(hasText("تصفية السجل") and hasClickAction())
        clickText("تصفية السجل")
        clickText("إلغاء")
        assertEquals(SiteHistoryTotals(6, 2, 900), totals())
        clickText("تصفية السجل")
        clickText("تأكيد")
        historyList.performScrollToNode(hasText("تم تحديث السجل بنجاح"))
        compose.waitUntil(timeoutMillis = 15_000) {
            totals() == SiteHistoryTotals()
        }
        assertEquals(15L, runBlocking { fixture.cards(fixture.p200) })
        assertEquals(4L, runBlocking { fixture.cards(fixture.p500) })
        assertEquals(900L, runBlocking { fixture.debt() })
    }

    private fun awaitBalance(packageName: String, quantity: Long) {
        await(hasText(packageName) and hasClickAction() and hasText(quantity.toString()))
    }

    private fun dismissSuccess() {
        // The production success dialog can also dismiss itself after three seconds.
        if (compose.onAllNodes(hasText("حسنًا") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) {
            clickText("حسنًا")
        }
    }

    private fun assertLedger(a: Long, b: Long, debt: Long, expected: SiteHistoryTotals) {
        assertEquals(a, runBlocking { fixture.cards(fixture.p200) })
        assertEquals(b, runBlocking { fixture.cards(fixture.p500) })
        assertEquals(debt, runBlocking { fixture.debt() })
        assertEquals(expected, totals())
    }

    @Test fun deliverySingleAndAllSettlementThroughRealCompose() {
        mountSite()
        awaitBalance(fixture.p200.name, 10)
        awaitBalance(fixture.p500.name, 4)

        // Click the second package to prove preselection does not default to the first.
        clickText(fixture.p500.name)
        clickText("الإضافة")
        await(hasText("الرصيد الحالي للعميل: 4 كرت"))
        compose.onNodeWithText("تأكيد الإضافة").assertIsNotEnabled()
        val quantity = compose.onNodeWithTag("site-delivery-quantity")
        quantity.performScrollTo().performTextInput("٣")
        compose.onNodeWithText("الرصيد المتوقع بعد الإضافة: 7 كرت").assertExists()
        clickText("تأكيد الإضافة")
        awaitBalance(fixture.p500.name, 7)
        dismissSuccess()
        assertLedger(10, 7, 900, SiteHistoryTotals(19, 2, 900))

        clickText(fixture.p500.name)
        clickText("المحاسبة")
        await(hasText("محاسبة العميل"))
        compose.onNodeWithTag("site-settlement-remaining-${fixture.p200.id}").assertDoesNotExist()
        val remainingB = compose.onNodeWithTag("site-settlement-remaining-${fixture.p500.id}")
        remainingB.performScrollTo().performTextInput("8")
        compose.onNodeWithText("تأكيد المحاسبة").assertIsNotEnabled()
        remainingB.performTextReplacement("5")
        compose.onNodeWithText("إجمالي مبلغ المحاسبة: 900").assertExists()
        compose.onNodeWithText("الدين", substring = true).assertDoesNotExist()
        compose.onNodeWithText("سداد", substring = true).assertDoesNotExist()
        compose.onNodeWithText("تسديد", substring = true).assertDoesNotExist()
        clickText("تأكيد المحاسبة")
        awaitBalance(fixture.p500.name, 5)
        dismissSuccess()
        assertLedger(10, 5, 1800, SiteHistoryTotals(19, 4, 1800))

        clickText(fixture.p200.name)
        clickText("المحاسبة")
        compose.onNodeWithText("محاسبة جميع الفئات").performScrollTo().performClick()
        val allA = compose.onNodeWithTag("site-settlement-remaining-${fixture.p200.id}")
        val allB = compose.onNodeWithTag("site-settlement-remaining-${fixture.p500.id}")
        allA.performScrollTo().performTextInput("8")
        compose.onNodeWithText("تأكيد المحاسبة").assertIsNotEnabled()
        allB.performScrollTo().performTextInput("4")
        compose.onNodeWithText("إجمالي مبلغ المحاسبة: 810").assertExists()
        compose.onNodeWithText("الدين", substring = true).assertDoesNotExist()
        compose.onNodeWithText("سداد", substring = true).assertDoesNotExist()
        compose.onNodeWithText("تسديد", substring = true).assertDoesNotExist()
        clickText("تأكيد المحاسبة")
        awaitBalance(fixture.p200.name, 8)
        awaitBalance(fixture.p500.name, 4)
        dismissSuccess()
        assertLedger(8, 4, 2610, SiteHistoryTotals(19, 7, 2610))

        // Complete the other manual-adjustment direction through the real dialog.
        clickText(fixture.p200.name)
        clickText("تعديل")
        compose.onNodeWithTag("site-manual-decrease").performTextInput("1")
        compose.onNodeWithText("العدد بعد التعديل: 7").assertExists()
        clickText("تأكيد")
        awaitBalance(fixture.p200.name, 7)
        dismissSuccess()
        assertLedger(7, 4, 2610, SiteHistoryTotals(19, 7, 2610))
    }
}
