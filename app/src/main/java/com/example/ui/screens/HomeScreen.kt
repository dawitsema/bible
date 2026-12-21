package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.AppIcons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.user.ReaderTheme
import androidx.compose.material3.TextButton
import com.example.domain.CanonicalBibleCatalog
import com.example.domain.ReadingPlanEngine
import com.example.domain.ReadingPlanType
import com.example.ui.TikBibleUiState
import com.example.ui.theme.OliveUnlocked
import com.example.ui.theme.OliveUnlockedBg
import com.example.ui.theme.StreakPalette
import com.example.ui.theme.TerracottaLocked
import com.example.ui.theme.TerracottaLockedBg
import com.example.ui.theme.scriptureFontFor
import java.util.Locale

@Composable
fun HomeScreen(
    state: TikBibleUiState,
    onReadToday: () -> Unit,
    onResumeReading: () -> Unit,
    onOpenPermissionRecovery: () -> Unit,
    onCustomizePlan: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isDone = state.streak.isTodayCompleted
    val isPaused = state.isPausedNow
    val resetTimeFormatted = String.format(
        Locale.US,
        "%02d:%02d",
        state.settings.resetHour,
        state.settings.resetMinute,
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_bible_logo),
                        contentDescription = stringResource(R.string.cd_bible_logo),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("home_bible_logo"),
                    )
                    Column {
                        Text(
                            text = "Tik-Bible",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = state.activePlanLabel.ifBlank {
                                ReadingPlanEngine.localizedPlanLabel(
                                    plan = ReadingPlanType.fromId(state.settings.activePlanId),
                                    customBookCodes = state.settings.customPlanBookCodes,
                                    uiLang = state.settings.uiLanguage,
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val isAppDark = isSystemInDarkTheme() || state.settings.readerTheme == ReaderTheme.DARK
                val streakTarget = StreakPalette.styleFor(state.streak.currentStreak, isAppDark)
                val colorAnim = tween<androidx.compose.ui.graphics.Color>(
                    durationMillis = 850,
                    easing = FastOutSlowInEasing,
                )
                val streakBg by animateColorAsState(targetValue = streakTarget.container, animationSpec = colorAnim, label = "streakBg")
                val streakAccent by animateColorAsState(targetValue = streakTarget.accent, animationSpec = colorAnim, label = "streakAccent")
                val streakInk by animateColorAsState(targetValue = streakTarget.onContainer, animationSpec = colorAnim, label = "streakInk")

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(streakBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("home_streak_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.LocalFireDepartment,
                        contentDescription = null,
                        tint = streakAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.home_streak_days, state.streak.currentStreak),
                        style = MaterialTheme.typography.labelLarge,
                        color = streakInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (state.needsPermissionRecovery) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = TerracottaLockedBg),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = TerracottaLocked,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.recovery_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TerracottaLocked,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.recovery_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TerracottaLocked,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onOpenPermissionRecovery,
                            colors = ButtonDefaults.buttonColors(containerColor = TerracottaLocked),
                            modifier = Modifier.testTag("home_fix_permissions_button"),
                        ) {
                            Text(stringResource(R.string.recovery_action))
                        }
                    }
                }
            }
        }

        item {
            val statusBg = when {
                isDone || isPaused -> OliveUnlockedBg
                else -> TerracottaLockedBg
            }
            val statusInk = when {
                isDone || isPaused -> OliveUnlocked
                else -> TerracottaLocked
            }
            val statusTitle = when {
                isDone -> stringResource(R.string.home_unlocked_title)
                isPaused -> stringResource(R.string.home_paused_title)
                else -> stringResource(R.string.home_locked_title)
            }
            val statusDesc = when {
                isDone -> stringResource(R.string.home_unlocked_desc, resetTimeFormatted)
                isPaused -> stringResource(R.string.home_unlocked_desc, resetTimeFormatted)
                else -> stringResource(R.string.home_locked_desc, state.blockedCount)
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = statusBg),
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(statusInk.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isDone || isPaused) AppIcons.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            tint = statusInk,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = statusInk,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = statusInk.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.home_todays_passage).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        TextButton(
                            onClick = onCustomizePlan,
                            modifier = Modifier.testTag("home_customize_plan_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.plan_customize),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = state.todaysPassageSummary.ifBlank { "Matthew 1" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = scriptureFontFor(state.todaysPassageSummary),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val totalPlanChapters = state.activePlanTotalChapters.takeIf { it > 0 }
                        ?: ReadingPlanEngine.chaptersForPlan(
                            ReadingPlanType.fromId(state.settings.activePlanId),
                            state.settings.customPlanBookCodes,
                        ).size
                    val estDays = ReadingPlanEngine.estimateDays(totalPlanChapters, state.settings.dailyGoalChapters)
                    Text(
                        text = stringResource(
                            R.string.plan_summary_format,
                            state.settings.dailyGoalChapters,
                            totalPlanChapters,
                            estDays,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.todaysUsesFallback) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.home_fallback_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onReadToday,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("home_read_today_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(AppIcons.MenuBook, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(if (isDone) R.string.home_read_again else R.string.home_read_now),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val lastBook = CanonicalBibleCatalog.localizedBookName(
                        state.settings.lastReadBookCode,
                        state.settings.uiLanguage,
                    )
                    OutlinedButton(
                        onClick = onResumeReading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_resume_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = "${stringResource(R.string.home_resume_reading)}: $lastBook ${state.settings.lastReadChapter}:${state.settings.lastReadVerse}",
                        )
                    }
                }
            }
        }

        item {
            val isAppDark = isSystemInDarkTheme() || state.settings.readerTheme == ReaderTheme.DARK
            val streakTarget = StreakPalette.styleFor(state.streak.currentStreak, isAppDark)
            val smoothStreakAccent by animateColorAsState(
                targetValue = streakTarget.accent,
                animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                label = "homeWeekStreakAccent",
            )
            val consistencyProgress by animateFloatAsState(
                targetValue = state.streak.consistency7DayPct / 100f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                label = "homeConsistency7Progress",
            )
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
                        Text(
                            text = stringResource(R.string.progress_this_week),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(
                                R.string.progress_consistency_compact,
                                state.streak.consistency7DayPct,
                                state.streak.daysReadLast7,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = smoothStreakAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("home_consistency_label"),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(consistencyProgress.coerceIn(0f, 1f))
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(StreakPalette.accentColors(isAppDark)),
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        state.streak.last7Days.forEach { day ->
                            val dayLabel = day.date.day.toString()
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (day.completed) smoothStreakAccent
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (day.completed) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Text(
                                            text = dayLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
