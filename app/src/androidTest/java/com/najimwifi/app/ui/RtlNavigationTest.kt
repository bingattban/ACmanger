package com.najimwifi.app.ui

import android.content.Context
import android.content.res.Configuration
import android.view.View
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.ui.home.PACKAGE_CARD_HEIGHT
import com.najimwifi.app.ui.home.PACKAGE_CARD_WIDTH
import com.najimwifi.app.ui.navigation.RootDestination
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The bottom navigation is removed; only the home and top-icon settings routes remain. */
@RunWith(AndroidJUnit4::class)
class RtlNavigationTest {
    @Test fun onlyHomeAndSettingsRemainAccessibleAsRootRoutes() {
        assertEquals(listOf("home", "settings"), RootDestination.entries.map { it.route })
    }

    @Test fun packageCardsFollowApprovedDimensions() {
        assertEquals(90.dp, PACKAGE_CARD_WIDTH)
        assertEquals(115.dp, PACKAGE_CARD_HEIGHT)
    }

    @Test fun arabicLocaleResolvesRtl() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar-YE"))
            setLayoutDirection(Locale.forLanguageTag("ar-YE"))
        }
        assertEquals(View.LAYOUT_DIRECTION_RTL, configuration.layoutDirection)
    }
}
