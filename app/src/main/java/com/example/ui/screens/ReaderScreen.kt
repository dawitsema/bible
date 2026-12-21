package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import com.example.ui.theme.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.bible.BibleVerse
import com.example.data.bible.TranslationInfo
import com.example.data.user.ReaderMode
import com.example.data.user.ReaderTheme
import com.example.domain.CanonicalBibleCatalog
import com.example.ui.TikBibleUiState
import com.example.ui.TikBibleViewModel
import com.example.ui.theme.HighlightTintsDark
import com.example.ui.theme.HighlightTintsLight
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.NightBg
import com.example.ui.theme.NightInk
import com.example.ui.theme.NightInkSecondary
import com.example.ui.theme.OliveUnlocked
import com.example.ui.theme.ParchmentBg
import com.example.ui.theme.SepiaBg
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.SepiaInkMuted
import com.example.ui.theme.ReaderFontStyle
import com.example.ui.theme.TerracottaLocked
import com.example.ui.theme.scriptureFontFor
import com.example.ui.util.VerseImageExporter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    state: TikBibleUiState,
    viewModel: TikBibleViewModel,
    onDoneBackHome: () -> Unit,
    onBack: () -> Unit = onDoneBackHome,
    modifier: Modifier = Modifier,
    isSignedIn: Boolean = true,
    onRequireSignInForAi: (translationId: String, verse: BibleVerse) -> Unit = { transId, verse ->
        viewModel.openVerseStudy(transId, verse)
    },
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reader = state.reader
    val listState = rememberLazyListState()
    val isReelMode = state.settings.readerMode == ReaderMode.REEL
    val activeFontStyle = remember(state.settings.readerFontStyle) {
        ReaderFontStyle.fromKey(state.settings.readerFontStyle)
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var lastTapWasInUpperRight by remember { mutableStateOf(false) }
    var listHeartCounter by remember { mutableIntStateOf(0) }
    val listHeartScale = remember { Animatable(0f) }
    val listHeartAlpha = remember { Animatable(0f) }

    var showBookSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showTranslationSheet by remember { mutableStateOf(false) }
    var showOnlineBiblesSheet by remember { mutableStateOf(false) }
    var ntOnlySwitchPrompt by remember { mutableStateOf<TranslationInfo?>(null) }
    var selectedVerseForAction by remember { mutableStateOf<Pair<String, BibleVerse>?>(null) }
    var selectedVerseBgPalette by remember { mutableStateOf<FocusGradientPalette?>(null) }
    var isSavingVerseImage by remember { mutableStateOf(false) }
    var pendingGallerySave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val storagePermissionDeniedMsg = stringResource(R.string.reader_storage_permission_needed)
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingGallerySave
        pendingGallerySave = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.postStatusMessage(storagePermissionDeniedMsg)
        }
    }

    val hasActiveOverlay = showBookSheet || showSearchSheet || showAppearanceSheet ||
        showTranslationSheet || showOnlineBiblesSheet || ntOnlySwitchPrompt != null ||
        selectedVerseForAction != null || reader.showCelebration

    val showFirstTimeTooltip = state.settings.onboardingCompleted &&
        !state.settings.readerGuideSeen &&
        reader.chapters.isNotEmpty() &&
        !hasActiveOverlay &&
        !state.verseStudy.isOpen

    BackHandler(enabled = !hasActiveOverlay && !state.verseStudy.isOpen && !showFirstTimeTooltip) {
        onBack()
    }

    LaunchedEffect(controlsVisible, hasActiveOverlay, showFirstTimeTooltip) {
        if (showFirstTimeTooltip) {
            controlsVisible = true
        } else if (controlsVisible && !hasActiveOverlay) {
            delay(3200L)
            controlsVisible = false
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (!isReelMode && listState.isScrollInProgress) {
            controlsVisible = false
        }
    }

    LaunchedEffect(listHeartCounter) {
        if (listHeartCounter > 0) {
            listHeartScale.snapTo(0.25f)
            listHeartAlpha.snapTo(1f)
            launch {
                listHeartScale.animateTo(
                    targetValue = 1.15f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            delay(420L)
            listHeartAlpha.animateTo(0f, animationSpec = tween(durationMillis = 320))
        }
    }

    DisposableEffect(Unit) {
        viewModel.setReaderActiveVisibility(true)
        onDispose { viewModel.setReaderActiveVisibility(false) }
    }

    val themeColors = when (state.settings.readerTheme) {
        ReaderTheme.LIGHT -> Triple(ParchmentBg, InkPrimary, InkSecondary)
        ReaderTheme.SEPIA -> Triple(SepiaBg, SepiaInk, SepiaInkMuted)
        ReaderTheme.DARK -> Triple(NightBg, NightInk, NightInkSecondary)
    }
    val readerBg = themeColors.first
    val readerInk = themeColors.second
    val readerMuted = themeColors.third

    val highlightMap = remember(state.highlights) {
        state.highlights.associateBy { "${it.translationId}:${it.bookCode}:${it.chapter}:${it.verse}" }
    }
    val bookmarkSet = remember(state.bookmarks) {
        state.bookmarks.map { "${it.translationId}:${it.bookCode}:${it.chapter}:${it.verse}" }.toSet()
    }
    val favoriteSet = remember(state.bookmarks) {
        state.bookmarks
            .filter { it.isFavorite }
            .map { "${it.translationId}:${it.bookCode}:${it.chapter}:${it.verse}" }
            .toSet()
    }

    val activeChapterContent = reader.chapters.firstOrNull {
        it.bookCode == reader.currentBookCode && it.chapter == reader.currentChapter
    } ?: reader.chapters.firstOrNull()
    val activeTranslationIdUsed = activeChapterContent?.translationUsed
        ?: state.settings.selectedTranslationId
    val activeTranslationInfo = state.translations.firstOrNull { it.id == activeTranslationIdUsed }
    val activeTranslationLanguage = activeChapterContent?.translationLanguage
        ?: activeTranslationInfo?.language
        ?: state.settings.uiLanguage

    val isAtListEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.totalItemsCount <= 1) false
            else {
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= info.totalItemsCount - 1
            }
        }
    }

    LaunchedEffect(isAtListEnd, isReelMode, reader.currentBookCode, reader.currentChapter) {
        if (!isReelMode && isAtListEnd) {
            if (reader.isGuidedTodayMode) {
                viewModel.onReachedPassageEnd()
            } else {
                val activeCh = reader.chapters.firstOrNull {
                    it.bookCode == reader.currentBookCode && it.chapter == reader.currentChapter
                } ?: reader.chapters.firstOrNull()
                if (activeCh != null && activeCh.verses.isNotEmpty()) {
                    viewModel.recordFreeChapterCompleted(
                        translationId = activeCh.translationUsed,
                        bookCode = activeCh.bookCode,
                        chapter = activeCh.chapter,
                        lastVerse = activeCh.verses.last().verse,
                    )
                }
            }
        }
    }

    val listAnchorKey = reader.chapters.firstOrNull()?.let {
        "${it.translationUsed}:${it.bookCode}:${it.chapter}"
    }
    LaunchedEffect(listAnchorKey, reader.targetScrollVerse, isReelMode) {
        if (!isReelMode && reader.chapters.isNotEmpty()) {
            val target = reader.targetScrollVerse
            if (target != null) {
                val firstChapter = reader.chapters.first()
                val idx = findListVerseIndex(firstChapter.verses, target)
                if (idx > 0) {
                    listState.scrollToItem(idx + 1)
                }
            } else {
                listState.scrollToItem(0)
            }
        }
    }

    val remainingSeconds = (reader.requiredSeconds - reader.elapsedSeconds).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(readerBg),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { viewportSize = it }
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    var consecutiveUpperRightTaps = 0
                    var lastTapUpTimeMs = 0L

                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        val downPos = down.position
                        val downTime = down.uptimeMillis
                        var draggedTooFar = false

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val matching = event.changes.firstOrNull { it.id == down.id }
                            if (matching != null) {
                                if ((matching.position - downPos).getDistance() > touchSlop) {
                                    draggedTooFar = true
                                }
                                if (matching.changedToUpIgnoreConsumed()) {
                                    val now = matching.uptimeMillis
                                    val isTap = !draggedTooFar && (now - downTime) <= 450L
                                    if (isTap && viewportSize.width > 0 && viewportSize.height > 0) {
                                        val inUpperRight =
                                            matching.position.x >= viewportSize.width / 2f &&
                                                matching.position.y < viewportSize.height / 2f
                                        lastTapWasInUpperRight = inUpperRight
                                        if (inUpperRight) {
                                            consecutiveUpperRightTaps =
                                                if (lastTapUpTimeMs > 0L && now - lastTapUpTimeMs <= 650L) {
                                                    consecutiveUpperRightTaps + 1
                                                } else {
                                                    1
                                                }
                                            lastTapUpTimeMs = now
                                            if (consecutiveUpperRightTaps >= 2) {
                                                consecutiveUpperRightTaps = 0
                                                lastTapUpTimeMs = 0L
                                                controlsVisible = !controlsVisible
                                            }
                                        } else {
                                            consecutiveUpperRightTaps = 0
                                        }
                                    } else {
                                        consecutiveUpperRightTaps = 0
                                    }
                                    break
                                }
                            }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
                .testTag("reader_viewport"),
        ) {
            val selectedTranslationInfo = state.translations.firstOrNull {
                it.id == state.settings.selectedTranslationId
            }
            val fallbackTranslationId = activeChapterContent?.takeIf { it.isFallbackTranslation }?.translationUsed
                ?: reader.chapters.firstOrNull { it.isFallbackTranslation }?.translationUsed
            val fallbackTranslationInfo = state.translations.firstOrNull { it.id == fallbackTranslationId }
            val shortNamesById = remember(state.translations) {
                state.translations.associate { it.id to it.shortName }
            }

            if (reader.isLoading && reader.chapters.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (reader.chapters.all { it.verses.isEmpty() } && !reader.isLoading) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 420.dp)
                        .testTag("reader_empty_chapter_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = reader.chapterErrorMessage
                                ?: stringResource(
                                    R.string.online_bibles_chapter_offline_error,
                                    selectedTranslationInfo?.shortName ?: state.settings.selectedTranslationId,
                                ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (reader.isGuidedTodayMode) {
                                        viewModel.openTodaysPassage()
                                    } else {
                                        viewModel.openChapter(reader.currentBookCode, reader.currentChapter, reader.targetScrollVerse)
                                    }
                                },
                                modifier = Modifier.testTag("reader_retry_chapter_button"),
                            ) {
                                Text(stringResource(R.string.verse_study_retry))
                            }
                            OutlinedButton(
                                onClick = { showOnlineBiblesSheet = true },
                                modifier = Modifier.testTag("reader_switch_bible_empty_button"),
                            ) {
                                Text(stringResource(R.string.online_bibles_more_chip))
                            }
                        }
                    }
                }
            } else if (isReelMode) {
                FocusReelReader(
                    chapters = reader.chapters,
                    readerTheme = state.settings.readerTheme,
                    fontSizeSp = state.settings.readerFontSizeSp,
                    fontStyle = activeFontStyle,
                    targetScrollVerse = reader.targetScrollVerse,
                    isGuidedTodayMode = reader.isGuidedTodayMode,
                    canCompleteToday = reader.canCompleteToday,
                    remainingSeconds = remainingSeconds,
                    controlsVisible = controlsVisible,
                    highlightMap = highlightMap,
                    bookmarkSet = bookmarkSet,
                    favoriteSet = favoriteSet,
                    onVerseVisible = viewModel::saveScrollVerse,
                    onUserScrollStart = { controlsVisible = false },
                    onReachedFinalVerse = viewModel::onReachedPassageEnd,
                    onToggleBookmark = viewModel::toggleBookmark,
                    onDoubleTapFavorite = viewModel::markFavoriteVerse,
                    onOpenVerseActions = { transId, verse ->
                        selectedVerseBgPalette = FocusBackgrounds.forVerse(
                            verse.bookCode,
                            verse.chapter,
                            (verse.verse - 1).coerceAtLeast(0),
                        )
                        selectedVerseForAction = transId to verse
                    },
                    onOpenVerseActionsWithBg = { transId, verse, palette ->
                        selectedVerseBgPalette = palette
                        selectedVerseForAction = transId to verse
                    },
                    onNearEndOfLoadedChapters = viewModel::appendNextChapterInFreeReader,
                    onChapterEndReached = viewModel::recordFreeChapterCompleted,
                    onCompleteToday = viewModel::completeTodayReading,
                    selectedTranslationShortName = selectedTranslationInfo?.shortName ?: state.settings.selectedTranslationId,
                    fallbackTranslationShortName = fallbackTranslationInfo?.shortName ?: fallbackTranslationId.orEmpty(),
                    translationShortNamesById = shortNamesById,
                    onSwitchToNewTestament = viewModel::openNewTestamentInSelectedTranslation,
                    onOpenTranslationSheet = { showTranslationSheet = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("reader_verse_list"),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = statusBarTopPadding + if (controlsVisible) 66.dp else 20.dp,
                        bottom = navBarBottomPadding + 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (reader.isUsingFallback) {
                        item(key = "fallback_notice") {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reader_fallback_banner"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.reader_fallback_banner_format,
                                            fallbackTranslationInfo?.shortName ?: fallbackTranslationId.orEmpty(),
                                            selectedTranslationInfo?.shortName ?: state.settings.selectedTranslationId,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!reader.isGuidedTodayMode) {
                                        TextButton(
                                            onClick = viewModel::openNewTestamentInSelectedTranslation,
                                            modifier = Modifier.testTag("reader_fallback_open_nt_button"),
                                        ) {
                                            Text(stringResource(R.string.reader_switch_to_nt_chip))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    reader.chapters.forEach { chapterBlock ->
                        item(key = "hdr_${chapterBlock.bookCode}_${chapterBlock.chapter}") {
                            val title = if (chapterBlock.translationLanguage == "am") {
                                "${chapterBlock.bookNameAm} ${chapterBlock.chapter}"
                            } else {
                                "${chapterBlock.bookNameEn} ${chapterBlock.chapter}"
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = scriptureFontFor(title, activeFontStyle),
                                color = readerInk,
                                modifier = Modifier
                                    .padding(top = 12.dp, bottom = 4.dp)
                                    .testTag("list_chapter_header_${chapterBlock.bookCode}_${chapterBlock.chapter}"),
                            )
                        }

                        items(
                            items = chapterBlock.verses,
                            key = { "${chapterBlock.translationUsed}_${it.id}" },
                        ) { verse ->
                            val key = "${chapterBlock.translationUsed}:${verse.bookCode}:${verse.chapter}:${verse.verse}"
                            val highlight = highlightMap[key]
                            val isBookmarked = key in bookmarkSet
                            val isFavorited = key in favoriteSet
                            val hlPalette = if (state.settings.readerTheme == ReaderTheme.DARK) {
                                HighlightTintsDark
                            } else {
                                HighlightTintsLight
                            }
                            val bgTint = highlight?.let { hlPalette[it.colorIndex % hlPalette.size] }
                                ?: Color.Transparent

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bgTint)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.saveScrollVerse(verse.bookCode, verse.chapter, verse.verse)
                                            selectedVerseBgPalette = FocusBackgrounds.forVerse(
                                                verse.bookCode,
                                                verse.chapter,
                                                (verse.verse - 1).coerceAtLeast(0),
                                            )
                                            selectedVerseForAction = chapterBlock.translationUsed to verse
                                        },
                                        onDoubleClick = {
                                            if (!lastTapWasInUpperRight) {
                                                viewModel.markFavoriteVerse(chapterBlock.translationUsed, verse)
                                                listHeartCounter++
                                            }
                                        },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("list_verse_item_${chapterBlock.bookCode}_${chapterBlock.chapter}_${verse.verse}"),
                            ) {
                                if (!verse.heading.isNullOrBlank()) {
                                    Text(
                                        text = verse.heading,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = scriptureFontFor(verse.heading, activeFontStyle),
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                                    )
                                }
                                Row(verticalAlignment = Alignment.Top) {
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(
                                                SpanStyle(
                                                    fontSize = (state.settings.readerFontSizeSp * 0.68f).sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                ),
                                            ) {
                                                append("${verse.verseLabel} ")
                                            }
                                            append(verse.text)
                                        },
                                        fontSize = state.settings.readerFontSizeSp.sp,
                                        lineHeight = (state.settings.readerFontSizeSp * 1.5f).sp,
                                        fontFamily = scriptureFontFor(verse.text, activeFontStyle),
                                        color = readerInk,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isFavorited) {
                                        Icon(
                                            Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = TerracottaLocked,
                                            modifier = Modifier
                                                .padding(start = 6.dp, top = 4.dp)
                                                .size(16.dp),
                                        )
                                    } else if (isBookmarked) {
                                        Icon(
                                            AppIcons.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier
                                                .padding(start = 6.dp, top = 4.dp)
                                                .size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "reader_footer_end") {
                        if (!reader.isGuidedTodayMode) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp, bottom = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.openPreviousChapter() },
                                    enabled = reader.hasPreviousChapter,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("list_prev_chapter_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.reader_prev_chapter))
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.openNextChapter() },
                                    enabled = reader.hasNextChapter,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("list_next_chapter_button"),
                                ) {
                                    Text(stringResource(R.string.reader_next_chapter))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(28.dp))
                        }
                    }
                }

                if (listHeartCounter > 0 && listHeartAlpha.value > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("list_heart_animation"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = stringResource(R.string.reader_favorite_saved),
                            tint = TerracottaLocked,
                            modifier = Modifier
                                .size(96.dp)
                                .scale(listHeartScale.value)
                                .alpha(listHeartAlpha.value),
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showFirstTimeTooltip,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.matchParentSize(),
            ) {
                ReaderTooltipGuideOverlay(
                    onComplete = { viewModel.markReaderGuideSeen() },
                )
            }

            // Auto-hiding Floating Top Toolbar (revealed via double-tap on upper-right half)
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible || showFirstTimeTooltip,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Surface(
                    color = readerBg.copy(alpha = if (isReelMode) 0.78f else 0.96f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_top_toolbar"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("reader_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.onb_back),
                                tint = readerInk,
                            )
                        }
                        val headerTitle = if (reader.isGuidedTodayMode) {
                            state.todaysPassageSummary
                        } else {
                            val bookName = CanonicalBibleCatalog.localizedBookName(
                                reader.currentBookCode,
                                activeTranslationLanguage,
                            )
                            "$bookName ${reader.currentChapter}"
                        }
                        TextButton(
                            onClick = { showBookSheet = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reader_book_picker_button"),
                        ) {
                            Icon(AppIcons.MenuBook, contentDescription = null, tint = readerInk)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = headerTitle,
                                color = readerInk,
                                fontFamily = scriptureFontFor(headerTitle),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    viewModel.setReaderMode(
                                        if (isReelMode) ReaderMode.LIST else ReaderMode.REEL
                                    )
                                },
                                modifier = Modifier.testTag("reader_mode_toggle_button"),
                            ) {
                                Icon(
                                    imageVector = if (isReelMode) AppIcons.ViewAgenda else AppIcons.ViewCarousel,
                                    contentDescription = stringResource(
                                        if (isReelMode) R.string.reader_mode_list else R.string.reader_mode_reel
                                    ),
                                    tint = readerInk,
                                )
                            }
                            TextButton(
                                onClick = { showTranslationSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("reader_translation_button"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Translate,
                                    contentDescription = stringResource(R.string.reader_translation_label),
                                    tint = readerInk,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = activeTranslationInfo?.shortName ?: activeTranslationIdUsed.uppercase(),
                                    color = readerInk,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = { showSearchSheet = true },
                                modifier = Modifier.testTag("reader_search_button"),
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "Search", tint = readerInk)
                            }
                            IconButton(
                                onClick = { showAppearanceSheet = true },
                                modifier = Modifier.testTag("reader_appearance_button"),
                            ) {
                                Icon(AppIcons.FormatSize, contentDescription = "Font & Theme", tint = readerInk)
                            }
                        }
                    }
                }
            }

            if (reader.isLoading && reader.chapters.isNotEmpty()) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
            }
        }

        // In List mode, keep Guided Completion Bar visible when at passage end or when controls are revealed
        if (reader.isGuidedTodayMode && !isReelMode && (controlsVisible || reader.reachedEnd)) {
            val statusText = when {
                reader.canCompleteToday -> stringResource(R.string.reader_ready_hint)
                !reader.reachedEnd -> stringResource(R.string.reader_scroll_hint, remainingSeconds)
                else -> stringResource(R.string.reader_timer_hint, remainingSeconds)
            }

            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (reader.canCompleteToday) OliveUnlocked else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = { viewModel.completeTodayReading() },
                        enabled = reader.canCompleteToday,
                        modifier = Modifier.testTag("reader_done_button"),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.reader_done))
                    }
                }
            }
        }
    }

    // Verse Press Action Sheet: Save verse, Copy, Save image to gallery, Study with Gemini, Highlight
    selectedVerseForAction?.let { (transId, verse) ->
        val verseKey = "$transId:${verse.bookCode}:${verse.chapter}:${verse.verse}"
        val isBookmarked = verseKey in bookmarkSet
        val verseTransInfo = state.translations.firstOrNull { it.id == transId }
        val verseLang = verseTransInfo?.language ?: if (transId.startsWith("amh")) "am" else "en"
        val exactRef = "${CanonicalBibleCatalog.localizedBookName(verse.bookCode, verseLang)} ${verse.chapter}:${verse.verseLabel}"
        val copiedMsg = stringResource(R.string.reader_copied)
        val imageSavedMsg = stringResource(R.string.reader_image_saved)
        val imageSaveFailedMsg = stringResource(R.string.reader_image_save_failed)
        val verseBgPalette = selectedVerseBgPalette ?: FocusBackgrounds.forVerse(
            verse.bookCode,
            verse.chapter,
            (verse.verse - 1).coerceAtLeast(0),
        )
        val dismissVerseSheet: () -> Unit = {
            selectedVerseForAction = null
            selectedVerseBgPalette = null
        }
        val runSaveVerseImage: () -> Unit = {
            if (!isSavingVerseImage) {
                isSavingVerseImage = true
                scope.launch {
                    val result = VerseImageExporter.saveVerseToGallery(
                        context = context,
                        referenceText = exactRef,
                        verseNumber = verse.verseLabel,
                        verseText = verse.text,
                        palette = verseBgPalette,
                        readerTheme = state.settings.readerTheme,
                        fontStyle = activeFontStyle,
                        translationLabel = verseTransInfo?.shortName ?: "1954",
                    )
                    isSavingVerseImage = false
                    if (result.isSuccess) {
                        viewModel.postStatusMessage(imageSavedMsg)
                        dismissVerseSheet()
                    } else {
                        viewModel.postStatusMessage(imageSaveFailedMsg)
                    }
                }
            }
        }

        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = dismissVerseSheet,
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = exactRef,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = scriptureFontFor(exactRef, activeFontStyle),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = verse.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = scriptureFontFor(verse.text, activeFontStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            viewModel.toggleBookmark(transId, verse)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("verse_action_save_button"),
                    ) {
                        Icon(
                            if (isBookmarked) AppIcons.Bookmark else AppIcons.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isBookmarked) R.string.reader_unsave_verse else R.string.reader_save_verse
                            ),
                            maxLines = 1,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString("$exactRef — ${verse.text}"))
                            viewModel.postStatusMessage(copiedMsg)
                            dismissVerseSheet()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("verse_action_copy_button"),
                    ) {
                        Icon(
                            AppIcons.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.reader_copy_verse))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = {
                        val needsLegacyPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsLegacyPermission) {
                            pendingGallerySave = runSaveVerseImage
                            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            runSaveVerseImage()
                        }
                    },
                    enabled = !isSavingVerseImage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verse_action_save_image_button"),
                ) {
                    if (isSavingVerseImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.reader_saving_image))
                    } else {
                        Icon(
                            AppIcons.SaveImage,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.reader_save_image))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                FilledTonalButton(
                    onClick = {
                        dismissVerseSheet()
                        if (isSignedIn) {
                            viewModel.openVerseStudy(transId, verse)
                        } else {
                            onRequireSignInForAi(transId, verse)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verse_action_study_gemini_button"),
                ) {
                    Icon(
                        AppIcons.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.reader_study_with_gemini))
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.reader_highlight_title), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HighlightTintsLight.forEachIndexed { idx, color ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    viewModel.setHighlight(transId, verse, idx)
                                    dismissVerseSheet()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                        }
                    }
                    TextButton(onClick = {
                        viewModel.setHighlight(transId, verse, null)
                        dismissVerseSheet()
                    }) {
                        Text(stringResource(R.string.reader_clear_highlight))
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (state.verseStudy.isOpen) {
        VerseStudySheet(
            studyState = state.verseStudy,
            onSendMessage = viewModel::sendVerseStudyMessage,
            onRetry = viewModel::retryLastVerseStudyMessage,
            onDismiss = viewModel::closeVerseStudy,
        )
    }

    // Book & Chapter Picker Sheet (always lists all 66 books including Old & New Testaments)
    if (showBookSheet) {
        ModalBottomSheet(onDismissRequest = { showBookSheet = false }) {
            var pickedBookCode by remember { mutableStateOf<String?>(null) }
            var selectedTestamentFilter by remember { mutableStateOf("ALL") }
            var bookSearchQuery by remember { mutableStateOf("") }
            val bookListState = rememberLazyListState()
            val allBooks = state.currentBooks.ifEmpty { CanonicalBibleCatalog.books }
            val selectedTrans = state.translations.firstOrNull { it.id == state.settings.selectedTranslationId }
            val pickerLang = selectedTrans?.language ?: state.settings.uiLanguage
            val fallbackShort = state.translations
                .firstOrNull { it.testamentCoverage == "OT_NT" }
                ?.shortName
                ?: "WEB"
            val isNtOnlySelected = selectedTrans?.testamentCoverage == "NT"
            val visibleBooks = remember(allBooks, selectedTestamentFilter, bookSearchQuery) {
                val testamentFiltered = when (selectedTestamentFilter) {
                    "OT" -> allBooks.filter { it.testament == "OT" }
                    "NT" -> allBooks.filter { it.testament == "NT" }
                    else -> allBooks
                }
                val q = bookSearchQuery.trim()
                if (q.isEmpty()) {
                    testamentFiltered
                } else {
                    testamentFiltered.filter { b ->
                        b.nameEn.contains(q, ignoreCase = true) ||
                            b.nameAm.contains(q) ||
                            b.usfmCode.contains(q, ignoreCase = true)
                    }
                }
            }
            LaunchedEffect(showBookSheet) {
                val idx = allBooks.indexOfFirst { it.usfmCode == reader.currentBookCode }
                if (idx > 0) {
                    bookListState.scrollToItem(idx)
                }
            }
            LaunchedEffect(selectedTestamentFilter, bookSearchQuery) {
                if (selectedTestamentFilter != "ALL" || bookSearchQuery.isNotBlank()) {
                    bookListState.scrollToItem(0)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
                    .padding(horizontal = 20.dp),
            ) {
                if (pickedBookCode == null) {
                    OutlinedTextField(
                        value = bookSearchQuery,
                        onValueChange = { bookSearchQuery = it },
                        placeholder = { Text(stringResource(R.string.reader_search_books_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("book_picker_search"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedTestamentFilter == "ALL",
                            onClick = { selectedTestamentFilter = "ALL" },
                            label = { Text(stringResource(R.string.reader_books_all)) },
                            modifier = Modifier.testTag("book_filter_all"),
                        )
                        FilterChip(
                            selected = selectedTestamentFilter == "OT",
                            onClick = { selectedTestamentFilter = "OT" },
                            label = { Text(stringResource(R.string.reader_books_ot)) },
                            modifier = Modifier.testTag("book_filter_ot"),
                        )
                        FilterChip(
                            selected = selectedTestamentFilter == "NT",
                            onClick = { selectedTestamentFilter = "NT" },
                            label = { Text(stringResource(R.string.reader_books_nt)) },
                            modifier = Modifier.testTag("book_filter_nt"),
                        )
                    }
                    LazyColumn(
                        state = bookListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("book_picker_list"),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(visibleBooks, key = { it.usfmCode }) { book ->
                            val isCurrent = book.usfmCode == reader.currentBookCode
                            val isOtFallbackBook = isNtOnlySelected && book.testament == "OT"
                            val bookDisplayLang = if (isOtFallbackBook) "en" else pickerLang
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isCurrent) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .clickable { pickedBookCode = book.usfmCode }
                                    .padding(12.dp)
                                    .testTag("book_picker_item_${book.usfmCode}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val title = book.localizedName(bookDisplayLang)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        fontFamily = scriptureFontFor(title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isOtFallbackBook) {
                                        Text(
                                            text = fallbackShort,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                    Text("${book.chapterCount} ch", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                } else {
                    val book = allBooks.firstOrNull { it.usfmCode == pickedBookCode }
                    if (book != null) {
                        val bookLang = if (isNtOnlySelected && book.testament == "OT") "en" else pickerLang
                        TextButton(onClick = { pickedBookCode = null }) {
                            Text("← ${book.localizedName(bookLang)}")
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val chunks = (1..book.chapterCount).chunked(5)
                            items(chunks) { rowCh ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowCh.forEach { ch ->
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.openChapter(book.usfmCode, ch, null)
                                                showBookSheet = false
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .testTag("chapter_picker_item_$ch"),
                                        ) {
                                            Text(
                                                text = "$ch",
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Clip,
                                            )
                                        }
                                    }
                                    repeat(5 - rowCh.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Offline Search Sheet
    if (showSearchSheet) {
        val searchLang = state.translations.firstOrNull { it.id == state.settings.selectedTranslationId }?.language
            ?: state.settings.uiLanguage
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .padding(horizontal = 20.dp),
            ) {
                OutlinedTextField(
                    value = reader.searchQuery,
                    onValueChange = viewModel::searchScripture,
                    placeholder = { Text(stringResource(R.string.reader_search_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(reader.searchResults) { res ->
                        val resTrans = state.translations.firstOrNull { it.id == res.translationId }
                        val resLang = resTrans?.language ?: searchLang
                        val resShort = resTrans?.shortName ?: res.translationId.uppercase()
                        Card(
                            onClick = {
                                viewModel.openSearchResult(res)
                                showSearchSheet = false
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                val bookLabel = if (resLang == "am") res.bookNameAm else res.bookNameEn
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "$bookLabel ${res.chapter}:${res.verseLabel}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = scriptureFontFor(bookLabel),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = resShort,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = res.text,
                                    fontFamily = scriptureFontFor(res.text),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Appearance Sheet (Reel/List Mode + Light / Sepia / Dark + Font Size + Font Style)
    if (showAppearanceSheet) {
        val appearanceSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAppearanceSheet = false },
            sheetState = appearanceSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = state.settings.readerMode == ReaderMode.REEL,
                        onClick = { viewModel.setReaderMode(ReaderMode.REEL) },
                        label = { Text(stringResource(R.string.reader_mode_reel)) },
                    )
                    FilterChip(
                        selected = state.settings.readerMode == ReaderMode.LIST,
                        onClick = { viewModel.setReaderMode(ReaderMode.LIST) },
                        label = { Text(stringResource(R.string.reader_mode_list)) },
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.reader_font_size), style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = state.settings.readerFontSizeSp,
                    onValueChange = viewModel::setReaderFontSize,
                    valueRange = 14f..28f,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.reader_font_style), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(ReaderFontStyle.entries, key = { it.key }) { style ->
                        val isSelected = activeFontStyle == style
                        val labelText = style.localizedLabel(state.settings.uiLanguage)
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.setReaderFontStyle(style.key) },
                            modifier = Modifier.testTag("font_style_chip_${style.key}"),
                            label = {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                fontFamily = scriptureFontFor(style.sampleText, style),
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        ) {
                                            append(style.sampleText)
                                        }
                                        append("  ")
                                        withStyle(
                                            SpanStyle(
                                                fontFamily = scriptureFontFor(labelText, style),
                                            ),
                                        ) {
                                            append(labelText)
                                        }
                                    },
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = state.settings.readerTheme == ReaderTheme.LIGHT,
                        onClick = { viewModel.setReaderTheme(ReaderTheme.LIGHT) },
                        label = { Text(stringResource(R.string.reader_theme_light)) },
                    )
                    FilterChip(
                        selected = state.settings.readerTheme == ReaderTheme.SEPIA,
                        onClick = { viewModel.setReaderTheme(ReaderTheme.SEPIA) },
                        label = { Text(stringResource(R.string.reader_theme_sepia)) },
                    )
                    FilterChip(
                        selected = state.settings.readerTheme == ReaderTheme.DARK,
                        onClick = { viewModel.setReaderTheme(ReaderTheme.DARK) },
                        label = { Text(stringResource(R.string.reader_theme_dark)) },
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Translation Sheet
    if (showTranslationSheet) {
        val currentBookTestament = CanonicalBibleCatalog.byCode[reader.currentBookCode]?.testament
        val fallbackOtShort = state.translations
            .firstOrNull { it.testamentCoverage == "OT_NT" }
            ?.shortName
            ?: "WEB"
        ModalBottomSheet(onDismissRequest = { showTranslationSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("translation_picker_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.onb_step_translation),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(
                        onClick = {
                            showTranslationSheet = false
                            showOnlineBiblesSheet = true
                        },
                        modifier = Modifier.testTag("reader_more_bibles_button"),
                    ) {
                        Text(stringResource(R.string.online_bibles_more_chip))
                    }
                }
                state.translations.forEach { t ->
                    val currentBookInTargetLang = CanonicalBibleCatalog.localizedBookName(
                        reader.currentBookCode,
                        t.language,
                    )
                    val availabilityLabel = if (t.testamentCoverage == "NT" && currentBookTestament == "OT") {
                        stringResource(R.string.reader_nt_fallback_hint, fallbackOtShort)
                    } else if (t.testamentCoverage == "NT") {
                        "${stringResource(R.string.reader_includes_book, currentBookInTargetLang)} • ${stringResource(R.string.reader_coverage_nt_only)}"
                    } else {
                        "${stringResource(R.string.reader_includes_book, currentBookInTargetLang)} • ${stringResource(R.string.reader_coverage_ot_nt)}"
                    }
                    val sourceTag = when (t.source) {
                        TranslationInfo.SOURCE_OPEN_BIBLE -> " • ${stringResource(R.string.online_bibles_source_open)}"
                        TranslationInfo.SOURCE_GET_BIBLE -> " • ${stringResource(R.string.online_bibles_source_getbible)}"
                        TranslationInfo.SOURCE_BOLLS_LIFE -> " • ${stringResource(R.string.online_bibles_source_bolls)}"
                        else -> ""
                    }
                    SelectableOptionCard(
                        title = "${t.name} (${t.shortName})",
                        subtitle = "$availabilityLabel$sourceTag • ${t.copyright}",
                        selected = state.settings.selectedTranslationId == t.id,
                        badgeText = if (t.isPinnedPriority) stringResource(R.string.online_bibles_pinned_badge) else null,
                        onClick = {
                            viewModel.setTranslation(t.id)
                            showTranslationSheet = false
                            if (!reader.isGuidedTodayMode &&
                                t.testamentCoverage == "NT" &&
                                currentBookTestament == "OT"
                            ) {
                                ntOnlySwitchPrompt = t
                            }
                        },
                        modifier = Modifier.testTag("translation_option_${t.id}"),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showOnlineBiblesSheet) {
        OnlineBiblesSheet(
            catalog = state.remoteCatalog,
            uiLanguage = state.settings.uiLanguage,
            onRefresh = viewModel::refreshOnlineBibleCatalog,
            onAddTranslation = viewModel::enableRemoteTranslation,
            onRemoveTranslation = viewModel::removeRemoteTranslation,
            onDownloadTranslation = viewModel::startOfflineBibleDownload,
            onCancelDownload = viewModel::cancelOfflineBibleDownload,
            onDismiss = { showOnlineBiblesSheet = false },
        )
    }

    ntOnlySwitchPrompt?.let { pickedTranslation ->
        val bookName = CanonicalBibleCatalog.localizedBookName(reader.currentBookCode, activeTranslationLanguage)
        AlertDialog(
            onDismissRequest = { ntOnlySwitchPrompt = null },
            title = {
                Text(
                    text = stringResource(R.string.reader_nt_only_title, pickedTranslation.shortName),
                    modifier = Modifier.testTag("nt_only_dialog_title"),
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.reader_nt_only_body,
                        bookName,
                        reader.currentChapter,
                        pickedTranslation.shortName,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        ntOnlySwitchPrompt = null
                        viewModel.openNewTestamentInSelectedTranslation()
                    },
                    modifier = Modifier.testTag("nt_only_open_nt_button"),
                ) {
                    Text(stringResource(R.string.reader_open_nt_in_translation, pickedTranslation.shortName))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { ntOnlySwitchPrompt = null },
                    modifier = Modifier.testTag("nt_only_stay_button"),
                ) {
                    Text(stringResource(R.string.reader_stay_english_ot, bookName, reader.currentChapter))
                }
            },
        )
    }

    // Celebration Modal on Completion
    if (reader.showCelebration) {
        val resetFmt = String.format(
            Locale.US,
            "%02d:%02d",
            state.settings.resetHour,
            state.settings.resetMinute,
        )
        AlertDialog(
            onDismissRequest = {
                viewModel.dismissCelebration()
                onDoneBackHome()
            },
            icon = {
                Icon(
                    AppIcons.Celebration,
                    contentDescription = null,
                    tint = OliveUnlocked,
                    modifier = Modifier.size(36.dp),
                )
            },
            title = { Text(stringResource(R.string.celebration_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.celebration_subtitle, resetFmt))
                    Text(
                        text = stringResource(R.string.celebration_streak, state.streak.currentStreak),
                        fontWeight = FontWeight.Bold,
                        color = OliveUnlocked,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissCelebration()
                        onDoneBackHome()
                    },
                    modifier = Modifier.testTag("celebration_home_button"),
                ) {
                    Text(stringResource(R.string.celebration_done))
                }
            },
        )
    }
}

private fun findListVerseIndex(verses: List<BibleVerse>, targetVerse: Int): Int {
    val exactOrRange = verses.indexOfFirst { v ->
        if (v.verse == targetVerse) return@indexOfFirst true
        val parts = v.verseLabel.split("-")
        if (parts.size == 2) {
            val start = parts[0].filter { it.isDigit() }.toIntOrNull()
            val end = parts[1].filter { it.isDigit() }.toIntOrNull()
            start != null && end != null && targetVerse in start..end
        } else {
            false
        }
    }
    if (exactOrRange >= 0) return exactOrRange
    return verses.indexOfFirst { it.verse >= targetVerse }.coerceAtLeast(0)
}

@Composable
private fun ReaderTooltipGuideOverlay(
    onComplete: () -> Unit,
) {
    var guideStep by remember { mutableIntStateOf(0) }
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val (titleRes, bodyRes, icon) = when (guideStep) {
        0 -> Triple(
            R.string.tooltip_guide_1_title,
            R.string.tooltip_guide_1_body,
            AppIcons.Translate,
        )
        1 -> Triple(
            R.string.tooltip_guide_2_title,
            R.string.tooltip_guide_2_body,
            AppIcons.ViewCarousel,
        )
        else -> Triple(
            R.string.tooltip_guide_3_title,
            R.string.tooltip_guide_3_body,
            AppIcons.AutoAwesome,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
            .testTag("reader_tooltip_guide"),
    ) {
        val cardAlignment = if (guideStep == 0) Alignment.TopCenter else Alignment.Center
        val cardTopPadding = if (guideStep == 0) statusBarTopPadding + 68.dp else 0.dp

        Column(
            modifier = Modifier
                .align(cardAlignment)
                .padding(
                    top = cardTopPadding,
                    start = 20.dp,
                    end = 20.dp,
                )
                .widthIn(max = 400.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (guideStep == 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    tonalElevation = 4.dp,
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.tooltip_guide_step_badge, guideStep + 1, 3),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag("tooltip_guide_step_badge"),
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(3) { dotIndex ->
                                Box(
                                    modifier = Modifier
                                        .size(width = if (dotIndex == guideStep) 18.dp else 8.dp, height = 8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (dotIndex == guideStep) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                        ),
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("tooltip_guide_title"),
                    )

                    Text(
                        text = stringResource(bodyRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onComplete,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("tooltip_guide_skip_button"),
                        ) {
                            Text(stringResource(R.string.tooltip_guide_skip))
                        }
                        Button(
                            onClick = {
                                if (guideStep < 2) {
                                    guideStep++
                                } else {
                                    onComplete()
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("tooltip_guide_next_button"),
                        ) {
                            Text(
                                stringResource(
                                    if (guideStep < 2) R.string.tooltip_guide_next else R.string.tooltip_guide_finish,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

