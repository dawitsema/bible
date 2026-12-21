package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowUp
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.bible.BibleVerse
import com.example.data.user.HighlightEntity
import com.example.data.user.ReaderTheme
import com.example.ui.PassageChapterContent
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusReelReader(
    chapters: List<PassageChapterContent>,
    readerTheme: ReaderTheme,
    fontSizeSp: Float,
    targetScrollVerse: Int?,
    isGuidedTodayMode: Boolean,
    canCompleteToday: Boolean,
    remainingSeconds: Int,
    controlsVisible: Boolean,
    highlightMap: Map<String, HighlightEntity>,
    bookmarkSet: Set<String>,
    favoriteSet: Set<String>,
    onVerseVisible: (bookCode: String, chapter: Int, verse: Int) -> Unit,
    onUserScrollStart: () -> Unit,
    onReachedFinalVerse: () -> Unit,
    onToggleBookmark: (translationId: String, verse: BibleVerse) -> Unit,
    onDoubleTapFavorite: (translationId: String, verse: BibleVerse) -> Unit,
    onOpenVerseActions: (translationId: String, verse: BibleVerse) -> Unit,
    onNearEndOfLoadedChapters: () -> Unit = {},
    onChapterEndReached: (translationId: String, bookCode: String, chapter: Int, lastVerse: Int) -> Unit = { _, _, _, _ -> },
    onCompleteToday: () -> Unit,
    selectedTranslationShortName: String = "",
    fallbackTranslationShortName: String = "",
    translationShortNamesById: Map<String, String> = emptyMap(),
    onSwitchToNewTestament: () -> Unit = {},
    onOpenTranslationSheet: () -> Unit = {},
    fontStyle: ReaderFontStyle = ReaderFontStyle.NOTO_SANS,
    onOpenVerseActionsWithBg: ((translationId: String, verse: BibleVerse, palette: FocusGradientPalette) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val reelItems = remember(chapters) {
        val raw = mutableListOf<ReelVerseItem>()
        chapters.forEach { ch ->
            ch.verses.forEach { v ->
                val gIdx = raw.size
                raw.add(
                    ReelVerseItem(
                        translationId = ch.translationUsed,
                        translationLanguage = ch.translationLanguage,
                        bookCode = ch.bookCode,
                        bookNameEn = ch.bookNameEn,
                        bookNameAm = ch.bookNameAm,
                        chapter = ch.chapter,
                        isFallbackTranslation = ch.isFallbackTranslation,
                        verse = v,
                        globalIndex = gIdx,
                        totalCount = 0,
                        backgroundPalette = FocusBackgrounds.forVerse(ch.bookCode, ch.chapter, gIdx),
                    )
                )
            }
        }
        val total = raw.size
        raw.map { it.copy(totalCount = total) }
    }

    if (reelItems.isEmpty()) return

    val initialPage = remember(reelItems, targetScrollVerse) {
        if (targetScrollVerse != null) {
            findReelVersePageIndex(reelItems, targetScrollVerse)
        } else {
            0
        }
    }

    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { reelItems.size },
    )

    val anchorChapterKey = chapters.firstOrNull()?.let {
        "${it.translationUsed}:${it.bookCode}:${it.chapter}"
    }
    LaunchedEffect(anchorChapterKey, targetScrollVerse) {
        if (targetScrollVerse != null) {
            val idx = findReelVersePageIndex(reelItems, targetScrollVerse)
            if (idx != pagerState.currentPage) {
                pagerState.scrollToPage(idx)
            }
        } else if (pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            onUserScrollStart()
        }
    }

    LaunchedEffect(pagerState, reelItems, isGuidedTodayMode) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                val item = reelItems.getOrNull(page) ?: return@collect
                onVerseVisible(item.bookCode, item.chapter, item.verse.verse)
                val nextItem = reelItems.getOrNull(page + 1)
                val isLastVerseOfChapter = nextItem == null ||
                    nextItem.bookCode != item.bookCode ||
                    nextItem.chapter != item.chapter
                if (!isGuidedTodayMode && isLastVerseOfChapter && item.totalCount > 0) {
                    onChapterEndReached(item.translationId, item.bookCode, item.chapter, item.verse.verse)
                }
                if (isGuidedTodayMode && page >= reelItems.lastIndex) {
                    onReachedFinalVerse()
                } else if (!isGuidedTodayMode && page >= (reelItems.lastIndex - 2).coerceAtLeast(0)) {
                    onNearEndOfLoadedChapters()
                }
            }
    }

    var heartBurstCounter by remember { mutableIntStateOf(0) }
    val heartScale = remember { Animatable(0f) }
    val heartAlpha = remember { Animatable(0f) }

    LaunchedEffect(heartBurstCounter) {
        if (heartBurstCounter > 0) {
            heartScale.snapTo(0.25f)
            heartAlpha.snapTo(1f)
            launch {
                heartScale.animateTo(
                    targetValue = 1.15f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            delay(420L)
            heartAlpha.animateTo(0f, animationSpec = tween(durationMillis = 320))
        }
    }

    val scrimSpec = when (readerTheme) {
        ReaderTheme.LIGHT -> Triple(ParchmentBg, InkPrimary, InkSecondary)
        ReaderTheme.SEPIA -> Triple(SepiaBg, SepiaInk, SepiaInkMuted)
        ReaderTheme.DARK -> Triple(NightBg, NightInk, NightInkSecondary)
    }
    val veilColor = scrimSpec.first
    val inkColor = scrimSpec.second
    val mutedColor = scrimSpec.third
    val isDark = readerTheme == ReaderTheme.DARK

    val reelFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapPositionalThreshold = 0.08f,
        snapAnimationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
    )

    Box(modifier = modifier.fillMaxSize()) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior = reelFlingBehavior,
            modifier = Modifier
                .fillMaxSize()
                .testTag("reader_reel_pager"),
        ) { page ->
            val item = reelItems[page]
            val verseKey = "${item.translationId}:${item.bookCode}:${item.chapter}:${item.verse.verse}"
            val isBookmarked = verseKey in bookmarkSet
            val isFavorited = verseKey in favoriteSet
            val highlight = highlightMap[verseKey]
            val hlPalette = if (isDark) HighlightTintsDark else HighlightTintsLight
            val highlightWash = highlight?.let { hlPalette[it.colorIndex % hlPalette.size].copy(alpha = 0.55f) }

            val bookTitle = if (item.translationLanguage == "am") {
                item.bookNameAm
            } else {
                item.bookNameEn
            }

            val haptics = LocalHapticFeedback.current
            var pageSize by remember { mutableStateOf(IntSize.Zero) }
            var lastPageTapInUpperRight by remember { mutableStateOf(false) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { pageSize = it }
                    .pointerInput(item.translationId, item.verse.id) {
                        val touchSlop = viewConfiguration.touchSlop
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
                                        val isTap = !draggedTooFar && (matching.uptimeMillis - downTime) <= 450L
                                        if (isTap && pageSize.width > 0 && pageSize.height > 0) {
                                            lastPageTapInUpperRight =
                                                matching.position.x >= pageSize.width / 2f &&
                                                    matching.position.y < pageSize.height / 2f
                                        }
                                        break
                                    }
                                }
                                if (event.changes.none { it.pressed }) break
                            }
                        }
                    }
                    .pointerInput(item.translationId, item.verse.id) {
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                val inUpperRight =
                                    offset.x >= size.width / 2f && offset.y < size.height / 2f
                                if (!inUpperRight) {
                                    onDoubleTapFavorite(item.translationId, item.verse)
                                    heartBurstCounter++
                                }
                            },
                        )
                    }
                    .testTag("reel_page_${item.globalIndex}"),
            ) {
                val palette = item.backgroundPalette
                val topTint = if (isDark) palette.topDark else palette.topLight
                val bottomTint = if (isDark) palette.bottomDark else palette.bottomLight
                val bgRes = palette.imageResId

                if (bgRes != null) {
                    Image(
                        painter = painterResource(id = bgRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reel_bg_image_${item.globalIndex}"),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to if (bgRes != null) topTint.copy(alpha = if (isDark) 0.56f else 0.34f) else topTint,
                                0.34f to if (bgRes != null) veilColor.copy(alpha = if (isDark) 0.70f else 0.72f) else veilColor,
                                0.68f to if (bgRes != null) veilColor.copy(alpha = if (isDark) 0.70f else 0.72f) else veilColor,
                                1.0f to if (bgRes != null) bottomTint.copy(alpha = if (isDark) 0.68f else 0.42f) else bottomTint,
                            )
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 64.dp, bottom = 24.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Exact language chapter & verse position pill (always clear, distraction-free)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val activeBadgeLabel = translationShortNamesById[item.translationId]
                            ?: if (item.isFallbackTranslation) {
                                fallbackTranslationShortName.ifBlank { item.translationId.uppercase() }
                            } else {
                                selectedTranslationShortName.ifBlank { item.translationId.uppercase() }
                            }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                color = veilColor.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "$bookTitle ${item.chapter}:${item.verse.verseLabel}  ·  ${item.globalIndex + 1} / ${item.totalCount}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = scriptureFontFor(bookTitle, fontStyle),
                                        color = inkColor,
                                        modifier = Modifier.testTag("reel_chapter_pill_${item.globalIndex}"),
                                    )
                                    if (isFavorited) {
                                        Icon(
                                            imageVector = Icons.Default.Favorite,
                                            contentDescription = stringResource(R.string.progress_favorite_badge),
                                            tint = TerracottaLocked,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                            if (activeBadgeLabel.isNotBlank()) {
                                Surface(
                                    color = veilColor.copy(alpha = 0.82f),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable(onClick = onOpenTranslationSheet)
                                        .testTag("reel_translation_badge_${item.globalIndex}"),
                                ) {
                                    Text(
                                        text = activeBadgeLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = scriptureFontFor(activeBadgeLabel, fontStyle),
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        if (item.isFallbackTranslation && selectedTranslationShortName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.testTag("reel_fallback_banner_${item.globalIndex}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.reader_fallback_banner_format,
                                            fallbackTranslationShortName.ifBlank { item.translationId.uppercase() },
                                            selectedTranslationShortName,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (!isGuidedTodayMode) {
                                        TextButton(
                                            onClick = onSwitchToNewTestament,
                                            modifier = Modifier.testTag("reel_fallback_open_nt_button_${item.globalIndex}"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.reader_switch_to_nt_chip),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!item.verse.heading.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = item.verse.heading,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = scriptureFontFor(item.verse.heading, fontStyle),
                                color = MaterialTheme.colorScheme.secondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    // Single centered verse card (hold / long-press opens Save, Copy, Other Translation, Highlight)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(20.dp))
                                .background(highlightWash ?: Color.Transparent)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (onOpenVerseActionsWithBg != null) {
                                            onOpenVerseActionsWithBg(item.translationId, item.verse, item.backgroundPalette)
                                        } else {
                                            onOpenVerseActions(item.translationId, item.verse)
                                        }
                                    },
                                    onDoubleClick = {
                                        if (!lastPageTapInUpperRight) {
                                            onDoubleTapFavorite(item.translationId, item.verse)
                                            heartBurstCounter++
                                        }
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 18.dp)
                                .testTag("reel_verse_card_${item.globalIndex}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = item.verse.verseLabel,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                fontFamily = fontStyle.latinFamily,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val reelTextSize = (fontSizeSp + 3f).coerceIn(19f, 32f)
                            Text(
                                text = item.verse.text,
                                fontSize = reelTextSize.sp,
                                lineHeight = (reelTextSize * 1.52f).sp,
                                fontFamily = scriptureFontFor(item.verse.text, fontStyle),
                                color = inkColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("reel_verse_text_${item.globalIndex}"),
                            )
                        }
                    }

                    // Bottom row: Done CTA stays visible on final verse; floating buttons auto-hide with controlsVisible
                    val showFinalDone = isGuidedTodayMode && item.globalIndex == item.totalCount - 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (showFinalDone) {
                                Button(
                                    onClick = onCompleteToday,
                                    enabled = canCompleteToday,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = OliveUnlocked,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("reel_done_button"),
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (canCompleteToday) {
                                            stringResource(R.string.reader_done_unlock)
                                        } else {
                                            stringResource(R.string.reader_timer_hint, remainingSeconds)
                                        },
                                    )
                                }
                            } else if (item.globalIndex < item.totalCount - 1) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = controlsVisible,
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.KeyboardArrowUp,
                                            contentDescription = null,
                                            tint = mutedColor,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.reader_swipe_up_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = mutedColor,
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = controlsVisible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 12.dp),
                            ) {
                                IconButton(
                                    onClick = { onDoubleTapFavorite(item.translationId, item.verse) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(veilColor.copy(alpha = 0.72f))
                                        .testTag("reel_favorite_button_${item.globalIndex}"),
                                ) {
                                    Icon(
                                        imageVector = if (isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = stringResource(R.string.progress_favorite_badge),
                                        tint = if (isFavorited) TerracottaLocked else inkColor,
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleBookmark(item.translationId, item.verse) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(veilColor.copy(alpha = 0.72f))
                                        .testTag("reel_bookmark_button_${item.globalIndex}"),
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) AppIcons.Bookmark else AppIcons.BookmarkBorder,
                                        contentDescription = stringResource(R.string.reader_bookmark_added),
                                        tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else inkColor,
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenVerseActions(item.translationId, item.verse) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(veilColor.copy(alpha = 0.72f))
                                        .testTag("reel_highlight_button_${item.globalIndex}"),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Palette,
                                        contentDescription = stringResource(R.string.reader_highlight_title),
                                        tint = inkColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Instagram-style double-tap heart burst overlay
        if (heartBurstCounter > 0 && heartAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reel_heart_animation"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .size(116.dp)
                        .scale(heartScale.value * 1.06f)
                        .alpha(heartAlpha.value * 0.65f),
                )
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = stringResource(R.string.reader_favorite_saved),
                    tint = TerracottaLocked,
                    modifier = Modifier
                        .size(104.dp)
                        .scale(heartScale.value)
                        .alpha(heartAlpha.value),
                )
            }
        }
    }
}

private fun findReelVersePageIndex(items: List<ReelVerseItem>, targetVerse: Int): Int {
    val exactOrRange = items.indexOfFirst { item ->
        val v = item.verse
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
    return items.indexOfFirst { it.verse.verse >= targetVerse }.coerceAtLeast(0)
}
