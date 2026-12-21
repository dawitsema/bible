package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.bible.BibleDatabaseManager
import com.example.data.bible.TranslationInfo
import com.example.data.bible.remote.TwoBibleCatalog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name is Tik-Bible and only two pinned Amharic Bibles remain`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Tik-Bible", appName)

        val bibleDb = BibleDatabaseManager(context)
        val bundled = bibleDb.getTranslations()
        assertTrue(bundled.isEmpty())

        val curated = TwoBibleCatalog.ALL_ITEMS
        assertEquals(
            listOf(TranslationInfo.ID_AMH_1954, TranslationInfo.ID_AMH_NASV),
            curated.map { it.id },
        )
        assertTrue(curated.all { it.languageCode == "amh" && it.bookCount == 66 })
    }

    @Test
    fun `main activity launches offline without sign-in gate and opens bible with tooltip guide on skip`() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("onb_skip_to_reader_button").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("welcome_bible_logo").assertIsDisplayed()
        composeRule.onNodeWithText("Scripture first. Noise second.").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_google_sign_in_button").assertDoesNotExist()
        composeRule.onNodeWithTag("onb_skip_to_reader_button").assertIsDisplayed().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("reader_tooltip_guide").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("reader_tooltip_guide").assertIsDisplayed()
        composeRule.onNodeWithTag("tooltip_guide_skip_button").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("reader_tooltip_guide").fetchSemanticsNode()
                false
            }.getOrDefault(true)
        }
        composeRule.onNodeWithTag("reader_viewport").assertIsDisplayed()
    }
}
