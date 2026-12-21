package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.blocking.PermissionHelper
import com.example.domain.ReadingPlanType
import com.example.ui.TikBibleUiState
import com.example.ui.TikBibleViewModel
import com.example.ui.theme.OliveUnlocked
import com.example.ui.theme.scriptureFontFor
import java.util.Locale

@Composable
fun OnboardingScreen(
    state: TikBibleUiState,
    viewModel: TikBibleViewModel,
) {
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 7

    BackHandler(enabled = step > 0) {
        step--
    }

    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissionsAndApps()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (step > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { step-- }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.onb_back),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (step + 1) / totalSteps.toFloat() },
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (step) {
                    0 -> WelcomeStep(
                        onStart = { step = 1 },
                        onSkipToBible = { viewModel.completeOnboarding() },
                    )
                    1 -> LanguageStep(
                        selectedLang = state.settings.uiLanguage,
                        onSelect = viewModel::setUiLanguage,
                    )
                    2 -> TranslationStep(
                        state = state,
                        onSelect = viewModel::setTranslation,
                    )
                    3 -> GoalAndPlanStep(
                        state = state,
                        onGoalChange = viewModel::setDailyGoal,
                        onPlanChange = viewModel::setActivePlan,
                        onApplyPlan = viewModel::applyReadingPlan,
                    )
                    4 -> ScheduleStep(
                        state = state,
                        onResetTime = viewModel::setResetTime,
                        onReminder = viewModel::setReminder,
                    )
                    5 -> PermissionsStep(
                        state = state,
                        onGrantUsage = { context.startActivity(PermissionHelper.usageAccessIntent(context)) },
                        onGrantOverlay = { context.startActivity(PermissionHelper.overlayPermissionIntent(context)) },
                        onGrantNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenBattery = {
                            context.startActivity(PermissionHelper.batteryOptimizationSettingsIntent())
                        },
                    )
                    6 -> AppSelectionStep(
                        state = state,
                        onToggleApp = viewModel::toggleBlockedApp,
                    )
                }
            }

            if (step > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (step < totalSteps - 1) {
                        Button(
                            onClick = { step++ },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("onb_next_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(stringResource(R.string.onb_next))
                        }
                    } else {
                        Button(
                            onClick = { viewModel.completeOnboarding() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("onb_finish_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(stringResource(R.string.onb_finish))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    onStart: () -> Unit,
    onSkipToBible: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_bible_logo),
                contentDescription = stringResource(R.string.cd_bible_logo),
                modifier = Modifier
                    .size(196.dp)
                    .testTag("welcome_bible_logo"),
                contentScale = ContentScale.Fit,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onb_get_started_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.onb_get_started))
            }
            TextButton(
                onClick = onSkipToBible,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("onb_skip_to_reader_button"),
            ) {
                Text(stringResource(R.string.onb_skip_setup))
            }
        }
    }
}

@Composable
private fun LanguageStep(
    selectedLang: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Text(
            text = stringResource(R.string.onb_step_language),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(modifier = Modifier.height(20.dp))
        SelectableOptionCard(
            title = "አማርኛ (Amharic)",
            subtitle = "1954 የአማርኛ መጽሐፍ ቅዱስ እና NASV",
            selected = selectedLang == "am",
            onClick = { onSelect("am") },
            modifier = Modifier.testTag("lang_am_card"),
        )
        Spacer(modifier = Modifier.height(12.dp))
        SelectableOptionCard(
            title = "English",
            subtitle = "App interface in English",
            selected = selectedLang == "en",
            onClick = { onSelect("en") },
            modifier = Modifier.testTag("lang_en_card"),
        )
    }
}

@Composable
private fun TranslationStep(
    state: TikBibleUiState,
    onSelect: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onb_step_translation),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        items(state.translations, key = { it.id }) { t ->
            val coverageLabel = if (t.testamentCoverage == "NT") {
                "New Testament (${t.bookCount} books)"
            } else {
                "Old & New Testament (${t.bookCount} books)"
            }
            SelectableOptionCard(
                title = t.name,
                subtitle = "$coverageLabel • ${t.copyright}",
                selected = state.settings.selectedTranslationId == t.id,
                badgeText = if (t.isPinnedPriority) stringResource(R.string.online_bibles_pinned_badge) else null,
                onClick = { onSelect(t.id) },
                modifier = Modifier.testTag("translation_${t.id}"),
            )
        }
    }
}

@Composable
private fun GoalAndPlanStep(
    state: TikBibleUiState,
    onGoalChange: (Int) -> Unit,
    onPlanChange: (String) -> Unit,
    onApplyPlan: (ReadingPlanType, List<String>, Int) -> Unit,
) {
    var showCustomPicker by remember { mutableStateOf(false) }
    var pickerInitialPlan by remember { mutableStateOf(ReadingPlanType.fromId(state.settings.activePlanId)) }
    val activePlan = ReadingPlanType.fromId(state.settings.activePlanId)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onb_step_goal_plan),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(16.dp))
            DailyGoalStepper(
                dailyGoal = state.settings.dailyGoalChapters,
                onGoalChange = onGoalChange,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.onb_plan_label),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(
                    onClick = {
                        pickerInitialPlan = activePlan
                        showCustomPicker = true
                    },
                    modifier = Modifier.testTag("onb_customize_plan_button"),
                ) {
                    Text(stringResource(R.string.plan_choose_books_action))
                }
            }
        }
        com.example.domain.ReadingPlanGroup.entries.forEach { group ->
            item(key = "onb_group_${group.name}") {
                Text(
                    text = group.localizedTitle(state.settings.uiLanguage),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            val groupPlans = ReadingPlanType.entries.filter { it.group == group }
            items(groupPlans, key = { it.id }) { plan ->
                val isCustomMode = plan == ReadingPlanType.BY_BOOK || plan == ReadingPlanType.CUSTOM_BOOKS
                val customBooks = if (isCustomMode) state.settings.customPlanBookCodes else emptyList()
                val totalChapters = com.example.domain.ReadingPlanEngine.chaptersForPlan(plan, customBooks).size
                val estDays = com.example.domain.ReadingPlanEngine.estimateDays(
                    totalChapters,
                    state.settings.dailyGoalChapters,
                )
                val title = if (isCustomMode && state.settings.activePlanId == plan.id) {
                    com.example.domain.ReadingPlanEngine.localizedPlanLabel(
                        plan,
                        state.settings.customPlanBookCodes,
                        state.settings.uiLanguage,
                    )
                } else {
                    plan.localizedTitle(state.settings.uiLanguage)
                }
                val subtitle = "${plan.localizedDesc(state.settings.uiLanguage)}\n" +
                    stringResource(R.string.plan_chapters_estimate, totalChapters, estDays)
                SelectableOptionCard(
                    title = title,
                    subtitle = subtitle,
                    selected = state.settings.activePlanId == plan.id,
                    onClick = {
                        if (isCustomMode) {
                            pickerInitialPlan = plan
                            showCustomPicker = true
                        } else {
                            onPlanChange(plan.id)
                        }
                    },
                    modifier = Modifier.testTag("plan_${plan.id}"),
                )
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showCustomPicker) {
        ReadingPlanPickerSheet(
            initialPlanType = pickerInitialPlan,
            initialCustomBookCodes = state.settings.customPlanBookCodes,
            initialDailyGoal = state.settings.dailyGoalChapters,
            uiLanguage = state.settings.uiLanguage,
            onApply = onApplyPlan,
            onDismiss = { showCustomPicker = false },
        )
    }
}

@Composable
private fun ScheduleStep(
    state: TikBibleUiState,
    onResetTime: (Int, Int) -> Unit,
    onReminder: (Boolean, Int, Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.onb_step_schedule),
            style = MaterialTheme.typography.headlineSmall,
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.onb_reset_time_label),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.onb_reset_time_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                HourPickerRow(
                    hour = state.settings.resetHour,
                    minute = state.settings.resetMinute,
                    onAdjustHour = { delta ->
                        val next = (state.settings.resetHour + delta + 24) % 24
                        onResetTime(next, state.settings.resetMinute)
                    },
                )
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.onb_reminder_toggle),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Switch(
                        checked = state.settings.reminderEnabled,
                        onCheckedChange = {
                            onReminder(it, state.settings.reminderHour, state.settings.reminderMinute)
                        },
                    )
                }
                if (state.settings.reminderEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.onb_reminder_time_label),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    HourPickerRow(
                        hour = state.settings.reminderHour,
                        minute = state.settings.reminderMinute,
                        onAdjustHour = { delta ->
                            val next = (state.settings.reminderHour + delta + 24) % 24
                            onReminder(true, next, state.settings.reminderMinute)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun HourPickerRow(
    hour: Int,
    minute: Int,
    onAdjustHour: (Int) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = { onAdjustHour(-1) }) { Text("-1h") }
        Text(
            text = String.format(Locale.US, "%02d:%02d", hour, minute),
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedButton(onClick = { onAdjustHour(1) }) { Text("+1h") }
    }
}

@Composable
private fun PermissionsStep(
    state: TikBibleUiState,
    onGrantUsage: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantNotifications: () -> Unit,
    onOpenBattery: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onb_step_permissions),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        item {
            PermissionExplanationCard(
                title = stringResource(R.string.onb_perm_usage_title),
                description = stringResource(R.string.onb_perm_usage_desc),
                granted = state.permissions.usageAccessGranted,
                buttonLabel = stringResource(R.string.onb_grant),
                onAction = onGrantUsage,
                testTag = "perm_usage_btn",
            )
        }
        item {
            PermissionExplanationCard(
                title = stringResource(R.string.onb_perm_overlay_title),
                description = stringResource(R.string.onb_perm_overlay_desc),
                granted = state.permissions.overlayGranted,
                buttonLabel = stringResource(R.string.onb_grant),
                onAction = onGrantOverlay,
                testTag = "perm_overlay_btn",
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                PermissionExplanationCard(
                    title = stringResource(R.string.onb_perm_notif_title),
                    description = stringResource(R.string.onb_perm_notif_desc),
                    granted = state.permissions.notificationsGranted,
                    buttonLabel = stringResource(R.string.onb_grant),
                    onAction = onGrantNotifications,
                    testTag = "perm_notif_btn",
                )
            }
        }
        item {
            PermissionExplanationCard(
                title = stringResource(R.string.onb_perm_battery_title),
                description = stringResource(R.string.onb_perm_battery_desc),
                granted = state.permissions.batteryUnrestricted,
                buttonLabel = stringResource(R.string.onb_open_settings),
                onAction = onOpenBattery,
                testTag = "perm_battery_btn",
            )
        }
    }
}

@Composable
fun PermissionExplanationCard(
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    onAction: () -> Unit,
    testTag: String,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (granted) Icons.Default.CheckCircle else AppIcons.Shield,
                        contentDescription = null,
                        tint = if (granted) OliveUnlocked else MaterialTheme.colorScheme.primary,
                    )
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                if (granted) {
                    Text(
                        text = stringResource(R.string.onb_granted),
                        color = OliveUnlocked,
                        style = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    TextButton(
                        onClick = onAction,
                        modifier = Modifier.testTag(testTag),
                    ) {
                        Text(buttonLabel)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppSelectionStep(
    state: TikBibleUiState,
    onToggleApp: (String, Boolean) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onb_step_apps),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.onb_apps_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        items(state.blockedApps, key = { it.packageName }) { app ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onToggleApp(app.packageName, !app.isBlocked) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (app.isKnownSocial) "Social media • ${app.packageName}" else app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(
                    checked = app.isBlocked,
                    onCheckedChange = { onToggleApp(app.packageName, it) },
                )
            }
        }
    }
}

@Composable
fun SelectableOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    else MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = scriptureFontFor(title),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = scriptureFontFor(subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
