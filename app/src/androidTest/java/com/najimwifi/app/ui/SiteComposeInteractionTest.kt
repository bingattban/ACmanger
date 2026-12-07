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

    @Test fun siteActionsAndHistoryRemovalThroughRealCompose() {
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
        clickText(fixture.p200.name)
        await(hasText("حذف المحدد"))
        compose.onNodeWithText("حذف المحدد").assertIsNotEnabled()
        compose.onNode(isToggleable()).performClick()
        clickText("حذف المحدد")
        clickText("إلغاء")
        assertEquals(SiteHistoryTotals(16, 2, 900), totals())
        clickText("حذف المحدد")
        clickText("تأكيد")
        await(hasText("لا توجد عمليات لهذه الباقة"))
        assertEquals(SiteHistoryTotals(6, 2, 900), totals())
        clickText("رجوع")
        await(hasText("تصفية السجل") and hasClickAction())
        clickText("تصفية السجل")
        clickText("إلغاء")
        assertEquals(SiteHistoryTotals(6, 2, 900), totals())
        clickText("تصفية السجل")
        clickText("تأكيد")
        await(hasText("تم تحديث السجل بنجاح"))
        compose.waitUntil(timeoutMillis = 15_000) {
            totals() == SiteHistoryTotals()
        }
        assertEquals(15L, runBlocking { fixture.cards(fixture.p200) })
        assertEquals(4L, runBlocking { fixture.cards(fixture.p500) })
        assertEquals(900L, runBlocking { fixture.debt() })
    }
}
