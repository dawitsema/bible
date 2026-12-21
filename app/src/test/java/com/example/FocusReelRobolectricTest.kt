package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import com.example.data.bible.BibleVerse
import com.example.data.user.ReaderTheme
import com.example.ui.PassageChapterContent
import com.example.ui.screens.FocusBackgrounds
import com.example.ui.screens.FocusReelReader
import com.example.ui.theme.TikBibleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusReelRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleChapters(lang: String = "en"): List<PassageChapterContent> = listOf(
        PassageChapterContent(
            bookCode = "JHN",
            bookNameEn = "John",
            bookNameAm = "የዮሐንስ ወንጌል",
            chapter = 1,
            translationUsed = if (lang == "am") "bolls_amh1954" else "web",
            translationLanguage = lang,
            isFallbackTranslation = false,
            verses = listOf(
                BibleVerse(1L, "JHN", 1, 1, "1", "In the beginning was the Word, and the Word was with God, and the Word was God.", null),
                BibleVerse(2L, "JHN", 1, 2, "2", "The same was in the beginning with God.", null),
                BibleVerse(3L, "JHN", 1, 3, "3", "All things were made through him. Without him, nothing was made that has been made.", null),
            ),
        )
    )

    @Test
    fun `focus reel displays one verse per page, auto-hides chrome, and unlocks final verse completion`() {
        var lastVisibleVerse = -1
        var reachedEnd = false
        var completedClicked = false
        var canCompleteState by mutableStateOf(false)
        var controlsVisible by mutableStateOf(true)

        composeRule.setContent {
            TikBibleTheme(darkTheme = false) {
                FocusReelReader(
                    chapters = sampleChapters("en"),
                    readerTheme = ReaderTheme.LIGHT,
                    fontSizeSp = 19f,
                    targetScrollVerse = null,
                    isGuidedTodayMode = true,
                    canCompleteToday = canCompleteState,
                    remainingSeconds = if (canCompleteState) 0 else 12,
                    controlsVisible = controlsVisible,
                    highlightMap = emptyMap(),
                    bookmarkSet = emptySet(),
                    favoriteSet = emptySet(),
                    onVerseVisible = { _, _, verse -> lastVisibleVerse = verse },
                    onUserScrollStart = { controlsVisible = false },
                    onReachedFinalVerse = { reachedEnd = true },
                    onToggleBookmark = { _, _ -> },
                    onDoubleTapFavorite = { _, _ -> },
                    onOpenVerseActions = { _, _ -> },
                    onCompleteToday = { completedClicked = true },
                )
            }
        }

        composeRule.waitForIdle()

        // Exact English chapter pill & scenic slide background image on page 0
        assertEquals(8, FocusBackgrounds.all.size)
        FocusBackgrounds.all.forEachIndexed { idx, bg -> assertNotNull("Missing imageResId at index $idx", bg.imageResId) }
        composeRule.onNodeWithTag("reel_bg_image_0", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("reel_chapter_pill_0", useUnmergedTree = true).assertTextContains("John 1:1", substring = true)
        composeRule.onNodeWithTag("reel_verse_text_0", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("reel_verse_text_2", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("reel_bookmark_button_0").assertIsDisplayed()
        assertEquals(1, lastVisibleVerse)

        // Swipe up twice like Reels/TikTok to reach verse 3 (final verse); scrolling hides floating buttons
        composeRule.onNodeWithTag("reader_reel_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reel_verse_text_1", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(2, lastVisibleVerse)

        composeRule.onNodeWithTag("reader_reel_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reel_verse_text_2", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(reachedEnd)

        // Even when floating chrome is hidden, final Done CTA remains accessible
        controlsVisible = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reel_bookmark_button_2").assertDoesNotExist()
        composeRule.onNodeWithTag("reel_done_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_done_button").assertIsNotEnabled()

        // Once timer finishes, Done button becomes enabled and triggers completion
        canCompleteState = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reel_done_button").assertIsEnabled()
        composeRule.onNodeWithTag("reel_done_button").performClick()
        assertTrue(completedClicked)
    }

    @Test
    fun `amharic translation uses exact amharic chapter name and double tap triggers heart favorite`() {
        var favoritedVerse = -1
        var openedActionVerse = -1
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            TikBibleTheme(darkTheme = false) {
                FocusReelReader(
                    chapters = sampleChapters("am"),
                    readerTheme = ReaderTheme.LIGHT,
                    fontSizeSp = 19f,
                    targetScrollVerse = null,
                    isGuidedTodayMode = false,
                    canCompleteToday = false,
                    remainingSeconds = 0,
                    controlsVisible = false,
                    highlightMap = emptyMap(),
                    bookmarkSet = emptySet(),
                    favoriteSet = emptySet(),
                    onVerseVisible = { _, _, _ -> },
                    onUserScrollStart = {},
                    onReachedFinalVerse = {},
                    onToggleBookmark = { _, _ -> },
                    onDoubleTapFavorite = { _, v -> favoritedVerse = v.verse },
                    onOpenVerseActions = { _, v -> openedActionVerse = v.verse },
                    onCompleteToday = {},
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("reel_chapter_pill_0", useUnmergedTree = true)
            .assertTextContains("የዮሐንስ ወንጌል 1:1", substring = true)

        // Single tap on verse card must NOT open verse actions
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        assertEquals(-1, openedActionVerse)

        // Double-tap in upper-right half must NOT count as like/favorite
        composeRule.onNodeWithTag("reel_page_0").performTouchInput {
            doubleClick(Offset(width * 0.78f, height * 0.22f))
        }
        composeRule.mainClock.advanceTimeBy(120L)
        assertEquals(-1, favoritedVerse)
        composeRule.onNodeWithTag("reel_heart_animation").assertDoesNotExist()

        // Double-tap directly over the verse card triggers favorite callback & animated heart
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performTouchInput {
            doubleClick()
        }
        composeRule.mainClock.advanceTimeBy(120L)
        assertEquals(1, favoritedVerse)
        composeRule.onNodeWithTag("reel_heart_animation").assertIsDisplayed()

        // Genuine long-press on verse card opens verse actions
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.mainClock.advanceTimeBy(120L)
        assertEquals(1, openedActionVerse)
    }

    @Test
    fun `short up and down swipes advance and return between verses effortlessly`() {
        var lastVisibleVerse = -1

        composeRule.setContent {
            TikBibleTheme(darkTheme = false) {
                FocusReelReader(
                    chapters = sampleChapters("en"),
                    readerTheme = ReaderTheme.LIGHT,
                    fontSizeSp = 19f,
                    targetScrollVerse = null,
                    isGuidedTodayMode = false,
                    canCompleteToday = false,
                    remainingSeconds = 0,
                    controlsVisible = false,
                    highlightMap = emptyMap(),
                    bookmarkSet = emptySet(),
                    favoriteSet = emptySet(),
                    onVerseVisible = { _, _, verse -> lastVisibleVerse = verse },
                    onUserScrollStart = {},
                    onReachedFinalVerse = {},
                    onToggleBookmark = { _, _ -> },
                    onDoubleTapFavorite = { _, _ -> },
                    onOpenVerseActions = { _, _ -> },
                    onCompleteToday = {},
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(1, lastVisibleVerse)

        // Short gentle upward drag (~16% of viewport height) advances to verse 2
        composeRule.onNodeWithTag("reader_reel_pager").performTouchInput {
            swipe(
                start = Offset(width * 0.5f, height * 0.58f),
                end = Offset(width * 0.5f, height * 0.42f),
                durationMillis = 250L,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reel_verse_text_1", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(2, lastVisibleVerse)

        // Short gentle downward drag (~16% of viewport height) returns to verse 1
        composeRule.onNodeWithTag("reader_reel_pager").performTouchInput {
            swipe(
                start = Offset(width * 0.5f, height * 0.42f),
                end = Offset(width * 0.5f, height * 0.58f),
                durationMillis = 250L,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reel_verse_text_0", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(1, lastVisibleVerse)
    }
}
