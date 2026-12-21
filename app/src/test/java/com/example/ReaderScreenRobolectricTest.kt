package com.example

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.ai.StudyStreamEvent
import com.example.ai.VerseStudyContext
import com.example.ai.VerseStudyGateway
import com.example.ai.VerseStudyMessage
import com.example.data.bible.BibleVerse
import com.example.data.bible.TranslationInfo
import com.example.data.bible.remote.RemoteBibleCacheStore
import com.example.data.user.ReaderMode
import com.example.data.user.ReaderTheme
import com.example.data.user.UserPreferencesRepository
import com.example.ui.TikBibleViewModel
import com.example.ui.cloud.CloudSyncSnapshot
import com.example.ui.cloud.CloudUiState
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.TikBibleTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReaderScreenRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetPreferences() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cache = RemoteBibleCacheStore(app)
        runBlocking {
            UserPreferencesRepository(app).resetAllPreferences()
            seedSampleChapters(cache)
        }
    }

    private suspend fun seedSampleChapters(cache: RemoteBibleCacheStore) {
        val chapters = listOf(
            Triple("GEN", 1, 10),
            Triple("PSA", 27, 14),
            Triple("MAT", 1, 25),
            Triple("JHN", 1, 20),
            Triple("2JN", 1, 13),
            Triple("3JN", 1, 14),
        )
        listOf(TranslationInfo.ID_AMH_1954, TranslationInfo.ID_AMH_NASV).forEach { translationId ->
            val prefix = if (translationId == TranslationInfo.ID_AMH_1954) "1954" else "NASV"
            chapters.forEach { (book, chapter, verseCount) ->
                val verses = (1..verseCount).map { v ->
                    BibleVerse(
                        id = v.toLong(),
                        bookCode = book,
                        chapter = chapter,
                        verse = v,
                        verseLabel = v.toString(),
                        text = "$prefix $book $chapter:$v የእግዚአብሔር ቃል ለነፍስ ብርሃን ነው።",
                        heading = if (v == 1) "$book $chapter" else null,
                    )
                }
                cache.saveChapter(translationId, book, chapter, verses)
            }
        }
    }

    @Test
    fun `reader auto-hides toolbar, reveals on upper-right double-tap, and shows verse action sheet with other translations`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        var backClicked = false
        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                    onBack = { backClicked = true },
                )
            }
        }

        // Wait for bundled translations and initial chapter to finish loading in Reel mode
        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }

        // Toolbar + back button start visible, then auto-hide after ~3.2s idle delay
        composeRule.onNodeWithTag("reader_top_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_back_button").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(3600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_top_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_back_button").assertDoesNotExist()

        // Single tap in upper-right should NOT reveal toolbar
        composeRule.onNodeWithTag("reader_viewport").performTouchInput {
            click(Offset(width * 0.78f, height * 0.22f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_top_toolbar").assertDoesNotExist()

        // Double-tap in upper-right half reveals all hidden buttons without counting as a like
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.onNodeWithTag("reader_viewport").performTouchInput {
            repeat(2) {
                click(Offset(width * 0.78f, height * 0.22f))
                advanceEventTime(120L)
            }
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_top_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_favorite_button_0").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_bookmark_button_0").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_highlight_button_0").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_heart_animation").assertDoesNotExist()
        assertEquals(0, vm.uiState.value.bookmarks.count { it.isFavorite })

        // Auto-hide again, then confirm double-tap in lower-left does NOT reveal toolbar
        composeRule.mainClock.advanceTimeBy(3600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_top_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_viewport").performTouchInput {
            repeat(2) {
                click(Offset(width * 0.25f, height * 0.75f))
                advanceEventTime(120L)
            }
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_top_toolbar").assertDoesNotExist()

        // Reveal controls again with upper-right double-tap before verse action sheet test
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.onNodeWithTag("reader_viewport").performTouchInput {
            repeat(2) {
                click(Offset(width * 0.78f, height * 0.22f))
                advanceEventTime(120L)
            }
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_top_toolbar").assertIsDisplayed()

        // Single tap on verse text must NOT open Save verse / Copy / Other translation sheet
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_save_button").assertDoesNotExist()
        composeRule.onNodeWithTag("verse_action_copy_button").assertDoesNotExist()

        // Genuine hold / long press on verse text opens Save verse / Copy / Other translation sheet
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("verse_action_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("verse_action_copy_button").assertIsDisplayed()
        composeRule.onNodeWithTag("verse_action_other_translations_button").assertIsDisplayed()

        // Open Other translations comparison and verify NASV card appears alongside 1954
        composeRule.onNodeWithTag("verse_action_other_translations_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("cross_translation_card_apibible_nasv").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("cross_translation_card_apibible_nasv").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cross_translation_card_amh_1954").assertDoesNotExist()

        // Dismiss sheet via Copy and verify visible toolbar back button invokes onBack
        composeRule.onNodeWithTag("verse_action_copy_button").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_back_button").assertIsDisplayed().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun `main shell hides bottom navigation bar while reading and restores it on back`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                TikBibleMainShell(
                    viewModel = vm,
                    openTodayRequested = false,
                    onConsumedOpenToday = {},
                )
            }
        }

        // Wait for Home and bottom bar to render
        composeRule.waitUntil(timeoutMillis = 6000) {
            runCatching {
                composeRule.onNodeWithTag("nav_reader").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_reader").assertIsDisplayed()

        // Enter Reader via bottom tab
        composeRule.onNodeWithTag("nav_reader").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("reader_viewport").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }

        // Bottom navigation bar must be completely absent on the Reader screen
        composeRule.onNodeWithTag("nav_home").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_reader").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_progress").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_settings").assertDoesNotExist()

        // Navigate back via toolbar back button and confirm bottom navigation bar returns
        composeRule.onNodeWithTag("reader_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("nav_home").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
    }

    @Test
    fun `reel continues seamlessly across chapters without prev-next buttons while chunked list shows prev-next`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        // Wait until initial bundled Bible load completes, then open 2 John 1 (13 verses) in Reel mode
        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.isReady
            }.getOrDefault(false)
        }
        vm.openChapter("2JN", 1, null)
        composeRule.waitUntil(timeoutMillis = 6000) {
            runCatching {
                composeRule.onNodeWithTag("reel_chapter_pill_0", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.reader.currentBookCode == "2JN" &&
                    !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // No Previous/Next chapter buttons in single-verse Reel mode
        composeRule.onNodeWithTag("list_prev_chapter_button").assertDoesNotExist()
        composeRule.onNodeWithTag("list_next_chapter_button").assertDoesNotExist()

        // Swipe up through 2 John (13 verses) into 3 John 1 seamlessly without any distraction
        repeat(13) {
            composeRule.onNodeWithTag("reader_reel_pager").performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        composeRule.waitUntil(timeoutMillis = 6000) {
            runCatching {
                composeRule.onNodeWithTag("reel_chapter_pill_13", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.reader.currentBookCode == "3JN"
            }.getOrDefault(false)
        }
        assertEquals("3JN", vm.uiState.value.reader.currentBookCode)
        composeRule.onNodeWithTag("list_next_chapter_button").assertDoesNotExist()

        // Switch to Chunked List reading on 2 John 1 and verify <- Previous / Next -> at chapter end
        vm.setReaderMode(ReaderMode.LIST)
        vm.openChapter("2JN", 1, null)
        composeRule.waitUntil(timeoutMillis = 6000) {
            runCatching {
                composeRule.onNodeWithTag("list_chapter_header_2JN_1", useUnmergedTree = true).fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("reader_verse_list")
            .performScrollToNode(hasTestTag("list_next_chapter_button"))
        composeRule.onNodeWithTag("list_prev_chapter_button").assertIsDisplayed()
        composeRule.onNodeWithTag("list_next_chapter_button").assertIsDisplayed().performClick()

        composeRule.waitUntil(timeoutMillis = 6000) {
            runCatching {
                composeRule.onNodeWithTag("list_chapter_header_3JN_1", useUnmergedTree = true).fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        assertEquals("3JN", vm.uiState.value.reader.currentBookCode)
        assertEquals(1, vm.uiState.value.reader.currentChapter)
        vm.setReaderMode(ReaderMode.REEL)
    }

    @Test
    fun `settings screen does not show data and backup section`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                SettingsScreen(
                    state = state,
                    viewModel = vm,
                    onOpenPermissions = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("settings_list").fetchSemanticsNode()
                vm.uiState.value.isReady
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_manage_apps_button"))
        composeRule.onNodeWithTag("settings_manage_apps_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_export_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_reset_button").assertDoesNotExist()
    }

    @Test
    fun `list mode ignores single tap on verse and opens action sheet only on long press`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reader_viewport").fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }
        vm.setReaderMode(ReaderMode.LIST)
        vm.openChapter("2JN", 1, null)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("list_verse_item_2JN_1_1", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.reader.currentBookCode == "2JN" &&
                    !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // Single tap on a List-mode verse does NOT open verse actions
        composeRule.onNodeWithTag("list_verse_item_2JN_1_1", useUnmergedTree = true).performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_save_button").assertDoesNotExist()

        // Genuine hold / long press opens verse actions
        composeRule.onNodeWithTag("list_verse_item_2JN_1_1", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("verse_action_copy_button").assertIsDisplayed()
        composeRule.onNodeWithTag("verse_action_other_translations_button").assertIsDisplayed()
        vm.setReaderMode(ReaderMode.REEL)
    }

    @Test
    fun `book picker always lists old and new testament books even when new testament is selected`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reader_viewport").fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // Choose 1954 Amharic 66-book translation + NT reading plan
        vm.setTranslation(TranslationInfo.ID_AMH_1954)
        vm.setActivePlan("new_testament")
        composeRule.waitUntil(timeoutMillis = 6000) {
            runCatching {
                composeRule.onNodeWithTag("reader_viewport").fetchSemanticsNode()
                vm.uiState.value.settings.selectedTranslationId == TranslationInfo.ID_AMH_1954 &&
                    vm.uiState.value.settings.activePlanId == "new_testament" &&
                    vm.uiState.value.currentBooks.size == 66
            }.getOrDefault(false)
        }
        // Reading plan still directs to New Testament (Matthew 1)
        assertEquals("MAT", vm.uiState.value.todaysPassageRefs.first().bookCode)

        // Ensure toolbar is visible and open Book Picker ("choose where to study")
        if (runCatching { composeRule.onNodeWithTag("reader_book_picker_button").fetchSemanticsNode() }.isFailure) {
            composeRule.onNodeWithTag("reader_viewport").performTouchInput {
                repeat(2) {
                    click(Offset(width * 0.78f, height * 0.22f))
                    advanceEventTime(120L)
                }
            }
            composeRule.mainClock.advanceTimeBy(400L)
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("reader_book_picker_button").performClick()
        composeRule.waitForIdle()

        // Verify Old Testament (Genesis) and New Testament (Matthew) are both listed
        composeRule.onNodeWithTag("book_picker_list")
            .performScrollToNode(hasTestTag("book_picker_item_GEN"))
        composeRule.onNodeWithTag("book_picker_item_GEN").assertIsDisplayed()
        composeRule.onNodeWithTag("book_picker_list")
            .performScrollToNode(hasTestTag("book_picker_item_MAT"))
        composeRule.onNodeWithTag("book_picker_item_MAT").assertIsDisplayed()

        // Filter to Old Testament and confirm Genesis is selectable
        composeRule.onNodeWithTag("book_filter_ot").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("book_picker_item_GEN").assertIsDisplayed()
    }

    @Test
    fun `holding a verse opens study with gemini sheet with multi-turn follow-up and error retry`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        val recordedCalls = mutableListOf<Pair<Int, String>>()
        var failNextFollowUp = true

        vm.setVerseStudyGatewayForTesting(
            object : VerseStudyGateway {
                override fun streamReply(
                    studyContext: VerseStudyContext,
                    history: List<VerseStudyMessage>,
                    userPrompt: String,
                ): Flow<StudyStreamEvent> = flow {
                    recordedCalls += history.size to userPrompt
                    if (history.isNotEmpty() && failNextFollowUp) {
                        failNextFollowUp = false
                        throw IllegalStateException("Temporary Gemini service interruption")
                    }
                    val reply = if (history.isEmpty()) {
                        "Historical context for ${studyContext.exactReference}, chapter ${studyContext.chapter} meaning, and practical understanding."
                    } else {
                        "Chapter ${studyContext.chapter} develops this truth across the surrounding verses."
                    }
                    emit(StudyStreamEvent.Chunk(reply.take(24)))
                    emit(StudyStreamEvent.Complete(reply))
                }
            },
        )
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // Long-press verse card and choose Study verse with Gemini
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_study_gemini_button").assertIsDisplayed().performClick()

        // Verify Gemini study sheet opens and streams the initial contextual overview
        composeRule.waitUntil(timeoutMillis = 8_000) {
            runCatching {
                composeRule.onNodeWithTag("gemini_study_sheet").fetchSemanticsNode()
                vm.uiState.value.verseStudy.messages.size >= 2 &&
                    !vm.uiState.value.verseStudy.isLoading
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("gemini_study_chip_historical").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_study_chip_chapter").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_study_chip_understand").assertIsDisplayed()
        composeRule.onNodeWithText("Historical context for", substring = true).assertIsDisplayed()

        // Ask a follow-up question that first hits a transient failure and shows retry
        composeRule.onNodeWithTag("gemini_study_input").performTextInput("How does this fit the chapter flow?")
        composeRule.onNodeWithTag("gemini_study_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("gemini_study_error").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("gemini_study_retry_button").performScrollTo().assertIsDisplayed().performClick()

        // Retried turn receives the existing 2-message history and appends the follow-up reply
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("gemini_study_message_list").fetchSemanticsNode()
                vm.uiState.value.verseStudy.messages.size == 4 &&
                    vm.uiState.value.verseStudy.errorMessage == null
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("gemini_study_message_list")
            .performScrollToNode(hasText("How does this fit the chapter flow?", substring = true))
        composeRule.onNodeWithText("How does this fit the chapter flow?", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_study_message_list")
            .performScrollToNode(hasText("develops this truth across the surrounding verses", substring = true))
        composeRule.onNodeWithText("develops this truth across the surrounding verses", substring = true).assertIsDisplayed()
        assertEquals(0, recordedCalls.first().first)
        assertEquals(2, recordedCalls.last().first)

        // Close study sheet cleanly
        composeRule.onNodeWithTag("gemini_study_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gemini_study_sheet").assertDoesNotExist()
    }

    @Test
    fun `settings screen shows signed-in google account, sync status, and sign out controls`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        var syncedClicked = false
        var signOutClicked = false
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                SettingsScreen(
                    state = state,
                    viewModel = vm,
                    onOpenPermissions = {},
                    accountDisplayName = "Dawit",
                    accountEmail = "dawit@example.com",
                    cloudSyncState = CloudUiState.Success(
                        CloudSyncSnapshot(aiMessagesUsedToday = 3, aiDailyLimit = 15)
                    ),
                    onSyncNow = { syncedClicked = true },
                    onSignOut = { signOutClicked = true },
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("settings_sync_status_text").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithText("Dawit • dawit@example.com", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("3/15", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("settings_sync_now_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_sign_out_button").assertIsDisplayed().performClick()
        assertTrue(syncedClicked)
        assertTrue(signOutClicked)
    }

    @Test
    fun `verse study enforces 15 messages per day without charging failed requests`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = UserPreferencesRepository(app)
        val vm = TikBibleViewModel(app)
        var gatewayCalls = 0
        var shouldFail = false

        vm.setVerseStudyGatewayForTesting(
            object : VerseStudyGateway {
                override fun streamReply(
                    studyContext: VerseStudyContext,
                    history: List<VerseStudyMessage>,
                    userPrompt: String,
                ): Flow<StudyStreamEvent> = flow {
                    gatewayCalls++
                    if (shouldFail) {
                        throw IllegalStateException("Network unavailable")
                    }
                    val reply = "Focused answer #$gatewayCalls for ${studyContext.exactReference}."
                    emit(StudyStreamEvent.Chunk(reply))
                    emit(StudyStreamEvent.Complete(reply))
                }
            },
        )
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // Pre-fill 13 messages used today so 2 remaining messages are left before the 15/day cap
        val todayIso = vm.uiState.value.logicalToday.toIsoString()
        val written = runBlocking {
            prefs.reconcileAiUsageFromCloud(todayIso, 13)
            prefs.getSettingsOnce()
        }
        check(written.aiUsageDate == todayIso && written.aiUsageCount == 13) {
            "DataStore failed to persist 13: written=$written, todayIso=$todayIso"
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            vm.uiState.value.verseStudy.dailyUsedCount == 13 &&
                vm.uiState.value.verseStudy.remainingMessages == 2
        }

        // Opening verse study consumes message #14 -> 1 / 15 left today
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_study_gemini_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            vm.uiState.value.verseStudy.isOpen &&
                vm.uiState.value.verseStudy.messages.size == 2 &&
                vm.uiState.value.verseStudy.remainingMessages == 1
        }
        composeRule.onNodeWithTag("gemini_study_quota_badge").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 15 left today").assertIsDisplayed()

        // Failed request must NOT consume the remaining 1 message
        shouldFail = true
        composeRule.onNodeWithTag("gemini_study_chip_historical").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("gemini_study_error").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        assertEquals(1, vm.uiState.value.verseStudy.remainingMessages)

        // Retry succeeds -> consumes message #15 -> 0 / 15 left today, limit banner shown & inputs disabled
        shouldFail = false
        composeRule.onNodeWithTag("gemini_study_retry_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            vm.uiState.value.verseStudy.remainingMessages == 0 &&
                vm.uiState.value.verseStudy.isDailyLimitReached &&
                vm.uiState.value.verseStudy.errorMessage == null
        }

        composeRule.onNodeWithText("0 / 15 left today").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_study_limit_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_study_chip_historical").assertIsNotEnabled()
        composeRule.onNodeWithTag("gemini_study_chip_chapter").assertIsNotEnabled()
        composeRule.onNodeWithTag("gemini_study_chip_understand").assertIsNotEnabled()
        composeRule.onNodeWithTag("gemini_study_send_button").assertIsNotEnabled()

        // Direct ViewModel send must also be blocked with zero additional Gemini calls
        val callsAtCap = gatewayCalls
        vm.sendVerseStudyMessage("Should be blocked at 15/15")
        composeRule.waitForIdle()
        assertEquals(callsAtCap, gatewayCalls)
    }

    @Test
    fun `switching between 1954 Amharic and NASV stays on Psalms 27 and excludes removed Bibles`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.waitForIdle()
            vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
        }

        vm.openChapter("PSA", 27, null)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.waitForIdle()
            val reader = vm.uiState.value.reader
            reader.currentBookCode == "PSA" &&
                reader.currentChapter == 27 &&
                !reader.isLoading &&
                reader.chapters.firstOrNull()?.translationUsed == TranslationInfo.ID_AMH_1954
        }

        // Ensure toolbar is visible and open Translation Picker
        if (runCatching { composeRule.onNodeWithTag("reader_translation_button").fetchSemanticsNode() }.isFailure) {
            composeRule.onNodeWithTag("reader_viewport").performTouchInput {
                repeat(2) {
                    click(Offset(width * 0.78f, height * 0.22f))
                    advanceEventTime(120L)
                }
            }
            composeRule.mainClock.advanceTimeBy(400L)
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("reader_translation_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("translation_picker_sheet").assertIsDisplayed()

        // Verify all removed Bibles are absent, and switch from 1954 to NASV directly
        composeRule.onNodeWithTag("translation_option_amh1962_nt").assertDoesNotExist()
        composeRule.onNodeWithTag("translation_option_bsb").assertDoesNotExist()
        composeRule.onNodeWithTag("translation_option_kjv").assertDoesNotExist()
        composeRule.onNodeWithTag("translation_option_web").assertDoesNotExist()
        composeRule.onNodeWithTag("translation_option_apibible_nasv").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.waitForIdle()
            val ui = vm.uiState.value
            ui.settings.selectedTranslationId == TranslationInfo.ID_AMH_NASV &&
                ui.reader.currentBookCode == "PSA" &&
                ui.reader.currentChapter == 27 &&
                !ui.reader.isLoading &&
                !ui.reader.isUsingFallback &&
                ui.reader.chapters.firstOrNull()?.translationUsed == TranslationInfo.ID_AMH_NASV
        }
        composeRule.onNodeWithTag("nt_only_dialog_title").assertDoesNotExist()

        // Switch back from NASV to 1954 smoothly
        if (runCatching { composeRule.onNodeWithTag("reader_translation_button").fetchSemanticsNode() }.isFailure) {
            composeRule.onNodeWithTag("reader_viewport").performTouchInput {
                repeat(2) {
                    click(Offset(width * 0.78f, height * 0.22f))
                    advanceEventTime(120L)
                }
            }
            composeRule.mainClock.advanceTimeBy(400L)
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("reader_translation_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("translation_option_amh_1954").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.waitForIdle()
            val reader = vm.uiState.value.reader
            reader.currentBookCode == "PSA" &&
                reader.currentChapter == 27 &&
                !reader.isLoading &&
                reader.chapters.firstOrNull()?.translationUsed == TranslationInfo.ID_AMH_1954
        }
        composeRule.onNodeWithTag("nt_only_dialog_title").assertDoesNotExist()
        runBlocking { UserPreferencesRepository(app).resetAllPreferences() }
    }

    @Test
    fun `comparison card converts translation on the same verse and book picker search filters 66 books`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // Open Matthew 1:5 in 1954 Amharic, long-press, open Other translations, and tap Switch to NASV
        vm.openChapter("MAT", 1, 5)
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.waitForIdle()
            val reader = vm.uiState.value.reader
            reader.currentBookCode == "MAT" &&
                reader.currentChapter == 1 &&
                reader.currentVerse == 5 &&
                !reader.isLoading
        }
        val activePage = vm.uiState.value.reader.currentVerse - 1
        composeRule.onNodeWithTag("reel_verse_card_$activePage", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_other_translations_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000) {
            runCatching {
                composeRule.onNodeWithTag("switch_to_translation_apibible_nasv").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("switch_to_translation_apibible_nasv").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.waitForIdle()
            val ui = vm.uiState.value
            ui.settings.selectedTranslationId == TranslationInfo.ID_AMH_NASV &&
                ui.reader.currentBookCode == "MAT" &&
                ui.reader.currentChapter == 1 &&
                ui.reader.currentVerse == 5 &&
                ui.reader.chapters.firstOrNull()?.translationUsed == TranslationInfo.ID_AMH_NASV
        }

        // Ensure toolbar is visible, open Book Picker, and search for Psalms across all 66 books
        if (runCatching { composeRule.onNodeWithTag("reader_book_picker_button").fetchSemanticsNode() }.isFailure) {
            composeRule.onNodeWithTag("reader_viewport").performTouchInput {
                repeat(2) {
                    click(Offset(width * 0.78f, height * 0.22f))
                    advanceEventTime(120L)
                }
            }
            composeRule.mainClock.advanceTimeBy(400L)
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("reader_book_picker_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("book_picker_search").performTextInput("Psalm")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("book_picker_item_PSA").assertIsDisplayed()
        composeRule.onNodeWithTag("book_picker_item_GEN").assertDoesNotExist()
        runBlocking { UserPreferencesRepository(app).resetAllPreferences() }
    }

    @Test
    fun `first time onboarding shows 3-step reader tooltip guide and persists dismissal`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    onDoneBackHome = {},
                )
            }
        }

        vm.setReaderMode(ReaderMode.REEL)
        vm.completeOnboarding()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reader_tooltip_guide").assertIsDisplayed()
                composeRule.onNodeWithTag("reader_top_toolbar").assertIsDisplayed()
                composeRule.onNodeWithTag("tooltip_guide_step_badge").assertIsDisplayed()
                vm.uiState.value.settings.onboardingCompleted && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reader_top_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("tooltip_guide_step_badge").assertIsDisplayed()
        composeRule.onNodeWithText("1 of 3").assertIsDisplayed()

        // Step 1 -> Step 2
        composeRule.onNodeWithTag("tooltip_guide_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 of 3").assertIsDisplayed()

        // Step 2 -> Step 3
        composeRule.onNodeWithTag("tooltip_guide_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("3 of 3").assertIsDisplayed()

        // Finish guide -> dismissed & persisted
        composeRule.onNodeWithTag("tooltip_guide_next_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            vm.uiState.value.settings.readerGuideSeen
        }
        composeRule.onNodeWithTag("reader_tooltip_guide").assertDoesNotExist()
        runBlocking { UserPreferencesRepository(app).resetAllPreferences() }
    }

    @Test
    fun `unsigned user reads offline and is prompted to sign in only when tapping study verse with gemini`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        var signInPromptTarget: Pair<String, Int>? = null
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                ReaderScreen(
                    state = state,
                    viewModel = vm,
                    isSignedIn = false,
                    onRequireSignInForAi = { transId, verse ->
                        signInPromptTarget = transId to verse.verse
                    },
                    onDoneBackHome = {},
                )
            }
        }

        vm.setReaderMode(ReaderMode.REEL)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }

        // Long-press works offline: save verse offline without an account, then tap Gemini AI
        composeRule.onNodeWithTag("reel_verse_card_0", useUnmergedTree = true).performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verse_action_save_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            vm.uiState.value.bookmarks.isNotEmpty()
        }

        composeRule.onNodeWithTag("verse_action_study_gemini_button").performClick()
        composeRule.waitForIdle()

        assertEquals(TranslationInfo.ID_AMH_1954 to 1, signInPromptTarget)
        composeRule.onNodeWithTag("gemini_study_sheet").assertDoesNotExist()
        runBlocking { UserPreferencesRepository(app).resetAllPreferences() }
    }

    @Test
    fun `onboarded shell starts directly in reader at last read position and back returns to home`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking {
            val prefs = UserPreferencesRepository(app)
            prefs.setOnboardingCompleted(true)
            prefs.setReaderGuideSeen(true)
            prefs.setSelectedTranslation(TranslationInfo.ID_AMH_1954)
            prefs.setLastReadPosition(TranslationInfo.ID_AMH_1954, "PSA", 27, 1)
        }
        val vm = TikBibleViewModel(app)
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                TikBibleMainShell(
                    viewModel = vm,
                    openTodayRequested = false,
                    onConsumedOpenToday = {},
                    startDestination = Routes.READER,
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                composeRule.onNodeWithTag("reader_viewport").fetchSemanticsNode()
                vm.uiState.value.isReady && !vm.uiState.value.reader.isLoading
            }.getOrDefault(false)
        }
        assertEquals("PSA", vm.uiState.value.reader.currentBookCode)
        assertEquals(27, vm.uiState.value.reader.currentChapter)
        composeRule.onNodeWithTag("nav_home").assertDoesNotExist()

        if (runCatching { composeRule.onNodeWithTag("reader_back_button").fetchSemanticsNode() }.isFailure) {
            composeRule.onNodeWithTag("reader_viewport").performTouchInput {
                repeat(2) {
                    click(Offset(width * 0.78f, height * 0.22f))
                    advanceEventTime(120L)
                }
            }
            composeRule.mainClock.advanceTimeBy(400L)
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("reader_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000) {
            runCatching {
                composeRule.onNodeWithTag("nav_home").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        runBlocking { UserPreferencesRepository(app).resetAllPreferences() }
    }

    @Test
    fun `signed out settings screen shows offline notice and sign in button`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TikBibleViewModel(app)
        var signInClicked = false
        composeRule.mainClock.autoAdvance = true

        composeRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            TikBibleTheme(darkTheme = state.settings.readerTheme == ReaderTheme.DARK) {
                SettingsScreen(
                    state = state,
                    viewModel = vm,
                    onOpenPermissions = {},
                    onSignIn = { signInClicked = true },
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("settings_sign_in_button").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("settings_offline_account_text").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_sign_in_button").assertIsDisplayed().performClick()
        assertTrue(signInClicked)
    }
}


