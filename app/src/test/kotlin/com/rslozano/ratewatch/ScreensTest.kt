package com.rslozano.ratewatch

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.rslozano.ratewatch.core.*
import com.rslozano.ratewatch.ui.parseNumber
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class ScreensTest {
    private val app get() = RuntimeEnvironment.getApplication() as RateWatchApp
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() { app.http = FakeRates(); app.checker.check() }
    }).around(compose)

    private fun shot(name: String) {
        settle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val dir = File(System.getProperty("screenshots")!!).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun settle() { compose.waitForIdle(); Thread.sleep(300); compose.waitForIdle() }
    private fun str(id: Int) = compose.activity.getString(id)
    private fun tab(id: Int) = compose.onNode(hasText(str(id)) and hasClickAction() and isSelectable()).performClick()

    private fun tour(prefix: String) {
        compose.waitUntil(5000) { app.store.read().history.isNotEmpty() }
        shot("$prefix-1-rates")
        compose.onNodeWithText("SAR/PHP").performClick()
        shot("$prefix-2-pair")
        compose.onNodeWithText(str(R.string.add_alert)).performClick()
        shot("$prefix-3-editor")
        compose.onNodeWithText(str(R.string.kind_down)).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("2")
        shot("$prefix-4-editor-percent")
        compose.onNodeWithText(str(R.string.save)).performScrollTo().performClick()
        compose.waitUntil(5000) { app.store.read().rules.isNotEmpty() }
        val rule = app.store.read().rules.single()
        assertEquals(CurrencyPair("SAR", "PHP"), rule.pair)
        assertEquals(AlertKind.DOWN_PERCENT, rule.kind)
        assertEquals(2.0, rule.value, 0.0)
        assertTrue(rule.repeat)
        settle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        tab(R.string.tab_strength); shot("$prefix-5-strength")
        tab(R.string.tab_alerts); shot("$prefix-6-alerts")
        tab(R.string.tab_settings); shot("$prefix-7-settings")
        compose.onNodeWithText(str(R.string.about_link)).performScrollTo().performClick()
        shot("$prefix-8-about")
        val cannot = compose.activity.resources.getStringArray(R.array.about_cannot)
        assertEquals(8, cannot.size)
        compose.onNodeWithText(cannot.last()).performScrollTo().assertIsDisplayed()
        shot("$prefix-9-about-end")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(str(R.string.about_link)).assertExists()
    }

    @Test fun `tour in english`() = tour("en")
    @Test @Config(qualifiers = "+night") fun `tour in dark`() = tour("dark")
    @Test @Config(qualifiers = "ar-rSA-ldrtl-w390dp-h844dp-xhdpi") fun `tour in arabic`() = tour("ar")

    private fun rateCards() = app.store.read().pairs.map { it.toString() }.sortedBy {
        compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top
    }

    @Test fun `holding and dragging a pair to the top puts it first and is remembered`() {
        compose.onNodeWithText("EUR/USD").performTouchInput { down(center); advanceEventTime(700) ; moveBy(androidx.compose.ui.geometry.Offset(0f, -60f)) }
        repeat(12) { compose.onRoot().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, -40f)) }; compose.waitForIdle() }
        shot("dragging")
        compose.onRoot().performTouchInput { up() }
        settle()
        assertEquals(listOf("EUR/USD", "USD/PHP", "SAR/PHP"), app.store.read().pairs.map { it.toString() })
        assertEquals(listOf("EUR/USD", "USD/PHP", "SAR/PHP"), rateCards())
        compose.onNodeWithContentDescription(str(R.string.back)).assertDoesNotExist() // still on the list, no pair was opened
        compose.onNodeWithText(str(R.string.drag_hint)).assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w390dp-h500dp-xhdpi") fun `dragging to the edge scrolls a long list`() {
        val many = listOf("USD", "EUR", "GBP", "JPY", "INR", "PKR", "BDT", "THB", "KWD", "AUD").map { CurrencyPair(it, "PHP") }
        app.store.update { it.copy(pairs = many) }
        settle()
        compose.onNodeWithText("USD/PHP").performTouchInput { down(center); advanceEventTime(700); moveBy(androidx.compose.ui.geometry.Offset(0f, 30f)) }
        repeat(20) { compose.onRoot().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 50f)) }; compose.waitForIdle() }
        compose.onRoot().performTouchInput { up() }
        settle()
        val order = app.store.read().pairs
        assertEquals(many.toSet(), order.toSet())
        assertTrue("$order", order.indexOf(many[0]) >= 7)
    }

    @Test fun `a pair can be turned round and put first from its own screen`() {
        compose.onNodeWithText("SAR/PHP").performClick(); settle()
        compose.onNodeWithText(compose.activity.getString(R.string.show_as, "PHP/SAR")).performScrollTo().performClick(); settle()
        compose.onNodeWithText(str(R.string.show_first)).performScrollTo().performClick(); settle()
        assertEquals(listOf("PHP/SAR", "USD/PHP", "EUR/USD"), app.store.read().pairs.map { it.toString() })
        compose.onNodeWithText(str(R.string.years_5)).performScrollTo().performClick()
        shot("pair-5-years")
    }

    @Test fun `strength covers five years, and says so when old rates cannot be loaded`() {
        tab(R.string.tab_strength)
        compose.onNodeWithText(str(R.string.days_365)).performClick(); settle()
        assertNotNull(app.store.read().past[365])
        (app.http as FakeRates).down = true
        compose.onNodeWithText(str(R.string.years_5)).performClick(); settle()
        compose.onNodeWithText(str(R.string.past_unavailable)).assertIsDisplayed()
        (app.http as FakeRates).down = false
        compose.onNodeWithText(str(R.string.days_365)).performClick(); settle()
        compose.onNodeWithText(str(R.string.years_5)).performClick(); settle()
        val past = app.store.read().past.getValue(1826)
        assertEquals(java.time.LocalDate.now().minusDays(1826).toEpochDay(), past.asOf / 86400)
        shot("strength-5-years")
    }

    @Test fun `contact developer opens the issues page`() {
        tab(R.string.tab_settings)
        compose.onNodeWithText(str(R.string.about_link)).performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.contact)).performScrollTo().performClick()
        val opened = org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity
        assertEquals("https://github.com/pbl-rslozano/RateWatch/issues", opened.dataString)
    }

    @Test fun `the launcher icon draws, in colour and as a one colour icon`() {
        val icon = compose.activity.getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        val sheet = Bitmap.createBitmap(1296, 432, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        icon.setBounds(0, 0, 432, 432); icon.draw(canvas)
        val mono = icon.monochrome!!
        mono.setBounds(432, 0, 864, 432); mono.setTint(android.graphics.Color.BLACK); mono.draw(canvas)
        val small = compose.activity.getDrawable(R.drawable.ic_notification)!!
        small.setBounds(864, 0, 1296, 432); small.setTint(android.graphics.Color.BLACK); small.draw(canvas)
        val dir = File(System.getProperty("screenshots")!!).apply { mkdirs() }
        File(dir, "icon.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertNotEquals(0, sheet.getPixel(216, 216))
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun `header on a small phone`() = shot("small-header")

    @Test fun `numbers are read the way people type them`() {
        assertEquals(15.72, parseNumber("15.72")!!, 0.0)
        assertEquals(15.72, parseNumber("١٥٫٧٢")!!, 0.0)
        assertEquals(0.5, parseNumber("0,5")!!, 0.0)
        for (bad in listOf("", "0", "-3", "1.2.3", "abc", ".")) assertNull(bad, parseNumber(bad))
    }
}
