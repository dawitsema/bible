package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.user.ReaderTheme
import com.example.domain.CanonicalBibleCatalog
import com.example.domain.LogicalDate
import com.example.ui.TikBibleUiState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.StreakPalette
import com.example.ui.theme.TerracottaLocked
import com.example.ui.theme.scriptureFontFor
import java.util.Locale

@Composable
fun ProgressScreen(
    state: TikBibleUiState,
    onOpenBookmark: (translationId: String, bookCode: String, chapter: Int, verse: Int) -> Unit,
    onDeleteBookmark: (translationId: String, bookCode: String, chapter: Int, verse: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var displayYear by remember(state.logicalToday) { mutableIntStateOf(state.logicalToday.year) }
    var displayMonth by remember(state.logicalToday) { mutableIntStateOf(state.logicalToday.month) }

    val completedDatesSet = remember(state.completions) {
        state.completions.mapNotNull { LogicalDate.parse(it.logicalDate) }.toSet()
    }
    val isAppDark = isSystemInDarkTheme() || state.settings.readerTheme == ReaderTheme.DARK
    val streakTarget = StreakPalette.styleFor(state.streak.currentStreak, isAppDark)
    val colorAnim = tween<Color>(durationMillis = 850, easing = FastOutSlowInEasing)
    val streakBg by animateColorAsState(targetValue = streakTarget.container, animationSpec = colorAnim, label = "progressStreakBg")
    val streakAccent by animateColorAsState(targetValue = streakTarget.accent, animationSpec = colorAnim, label = "progressStreakAccent")
    val streakInk by animateColorAsState(targetValue = streakTarget.onContainer, animationSpec = colorAnim, label = "progressStreakInk")
    val streakProgress by animateFloatAsState(
        targetValue = streakTarget.progressFraction,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "progressStreakBar",
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_progress),
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CurrentStreakStatCard(
                    label = stringResource(R.string.progress_current_streak),
                    streakDays = state.streak.currentStreak,
                    containerColor = streakBg,
                    accentColor = streakAccent,
                    textColor = streakInk,
                    progressFraction = streakProgress,
                    isDark = isAppDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("progress_streak_card"),
                )
                StatCard(
                    label = stringResource(R.string.progress_longest_streak),
                    value = "${state.streak.longestStreak}",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = stringResource(R.string.progress_total_chapters),
                    value = "${state.streak.totalChaptersRead}",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("progress_chapters_card"),
                )
            }
        }

        // Local Consistency Tracking Card (7-day & 30-day)
        item {
            val pct7Anim by animateFloatAsState(
                targetValue = state.streak.consistency7DayPct / 100f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                label = "consistency7Bar",
            )
            val pct30Anim by animateFloatAsState(
                targetValue = state.streak.consistency30DayPct / 100f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                label = "consistency30Bar",
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("progress_consistency_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.progress_consistency_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ConsistencyMeterRow(
                        label = stringResource(R.string.progress_consistency_7d),
                        pct = state.streak.consistency7DayPct,
                        detail = stringResource(R.string.progress_days_of_total, state.streak.daysReadLast7, 7),
                        progress = pct7Anim,
                        accentColor = streakAccent,
                        isDark = isAppDark,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ConsistencyMeterRow(
                        label = stringResource(R.string.progress_consistency_30d),
                        pct = state.streak.consistency30DayPct,
                        detail = stringResource(R.string.progress_days_of_total, state.streak.daysReadLast30, 30),
                        progress = pct30Anim,
                        accentColor = streakAccent,
                        isDark = isAppDark,
                    )
                    if (state.streak.last30Days.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val gradientStops = StreakPalette.accentColors(isAppDark)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            state.streak.last30Days.forEachIndexed { idx, day ->
                                val tileColor = if (day.completed) {
                                    val t = idx / 29f
                                    val scaled = t * gradientStops.lastIndex
                                    val lo = scaled.toInt().coerceIn(0, gradientStops.lastIndex)
                                    val hi = (lo + 1).coerceIn(0, gradientStops.lastIndex)
                                    androidx.compose.ui.graphics.lerp(
                                        gradientStops[lo],
                                        gradientStops[hi],
                                        (scaled - lo).coerceIn(0f, 1f),
                                    )
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(tileColor),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.progress_local_only_summary,
                            state.streak.uniqueChaptersRead,
                            state.streak.chaptersThisWeek,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Recent Readings Section (Saved Locally for All Users)
        if (state.recentChapters.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.progress_recent_readings),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            items(
                items = state.recentChapters.take(5),
                key = { "recent_${it.bookCode}_${it.chapter}" },
            ) { recent ->
                val trans = state.translations.firstOrNull { it.id == recent.translationId }
                val lang = trans?.language
                    ?: if (recent.translationId.startsWith("amh")) "am" else state.settings.uiLanguage
                val bookName = CanonicalBibleCatalog.localizedBookName(recent.bookCode, lang)
                val shortName = trans?.shortName ?: recent.translationId.uppercase()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenBookmark(recent.translationId, recent.bookCode, recent.chapter, recent.lastReadVerse)
                        }
                        .testTag("recent_chapter_card_${recent.bookCode}_${recent.chapter}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$bookName ${recent.chapter}:${recent.lastReadVerse}",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = scriptureFontFor(bookName),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.progress_recent_meta, shortName, recent.readCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = AppIcons.MenuBook,
                            contentDescription = stringResource(R.string.home_resume_reading),
                            tint = streakAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            if (displayMonth == 1) {
                                displayMonth = 12
                                displayYear--
                            } else {
                                displayMonth--
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = String.format(Locale.US, "%04d-%02d", displayYear, displayMonth),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        IconButton(onClick = {
                            if (displayMonth == 12) {
                                displayMonth = 1
                                displayYear++
                            } else {
                                displayMonth++
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val firstDay = LogicalDate(displayYear, displayMonth, 1)
                    val offset = (firstDay.dayOfWeekIso() - 1) // 0=Mon..6=Sun
                    val daysInMonth = firstDay.lengthOfMonth()
                    val cells = List(offset) { null } + (1..daysInMonth).map {
                        LogicalDate(displayYear, displayMonth, it)
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { wd ->
                            Text(
                                text = wd,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    cells.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (i in 0 until 7) {
                                val cellDate = week.getOrNull(i)
                                if (cellDate == null) {
                                    Spacer(modifier = Modifier.weight(1f))
                                } else {
                                    val done = cellDate in completedDatesSet
                                    val isToday = cellDate == state.logicalToday
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    done -> streakAccent
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${cellDate.day}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (done) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.progress_bookmarks),
                style = MaterialTheme.typography.titleLarge,
            )
        }

        if (state.bookmarks.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.progress_no_bookmarks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = state.bookmarks,
                key = { "${it.translationId}_${it.bookCode}_${it.chapter}_${it.verse}" },
            ) { bm ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenBookmark(bm.translationId, bm.bookCode, bm.chapter, bm.verse) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val bmTrans = state.translations.firstOrNull { it.id == bm.translationId }
                            val bmLang = bmTrans?.language
                                ?: if (bm.translationId.startsWith("amh")) "am" else state.settings.uiLanguage
                            val bmShort = bmTrans?.shortName ?: bm.translationId.uppercase()
                            val bookName = CanonicalBibleCatalog.localizedBookName(bm.bookCode, bmLang)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "$bookName ${bm.chapter}:${bm.verseLabel}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = scriptureFontFor(bookName),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = bmShort,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontFamily = scriptureFontFor(bmShort),
                                )
                                if (bm.isFavorite) {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = stringResource(R.string.progress_favorite_badge),
                                        tint = TerracottaLocked,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bm.snippet,
                                fontFamily = scriptureFontFor(bm.snippet),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        IconButton(onClick = {
                            onDeleteBookmark(bm.translationId, bm.bookCode, bm.chapter, bm.verse)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove bookmark")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencyMeterRow(
    label: String,
    pct: Int,
    detail: String,
    progress: Float,
    accentColor: Color,
    isDark: Boolean,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$pct% • $detail",
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(StreakPalette.accentColors(isDark))),
            )
        }
    }
}

@Composable
private fun CurrentStreakStatCard(
    label: String,
    streakDays: Int,
    containerColor: Color,
    accentColor: Color,
    textColor: Color,
    progressFraction: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = AppIcons.LocalFireDepartment,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "$streakDays",
                    style = MaterialTheme.typography.headlineSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Smooth continuous gradient progress bar across the full 0..30+ day spectrum
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.2f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0.06f, 1f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(StreakPalette.accentColors(isDark))),
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
