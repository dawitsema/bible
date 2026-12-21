package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import androidx.compose.material3.Surface
import com.example.domain.ReadingPlanEngine
import com.example.domain.ReadingPlanType
import com.example.ui.TikBibleUiState
import com.example.ui.TikBibleViewModel
import com.example.ui.cloud.CloudSyncSnapshot
import com.example.ui.cloud.CloudUiState
import com.example.ui.theme.TerracottaLocked
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: TikBibleUiState,
    viewModel: TikBibleViewModel,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
    accountDisplayName: String? = null,
    accountEmail: String? = null,
    cloudSyncState: CloudUiState<CloudSyncSnapshot>? = null,
    onSyncNow: () -> Unit = {},
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    val context = LocalContext.current
    var showAppsSheet by remember { mutableStateOf(false) }
    var showPlanSheet by remember { mutableStateOf(false) }
    var showOnlineBiblesSheet by remember { mutableStateOf(false) }
    var showPauseDialog by remember { mutableStateOf(false) }
    var showCopyrightDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showMitDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        item {
            SectionCard(title = stringResource(R.string.settings_account)) {
                if (accountEmail != null || accountDisplayName != null || cloudSyncState != null) {
                    val accountLabel = listOfNotNull(
                        accountDisplayName?.takeIf { it.isNotBlank() },
                        accountEmail?.takeIf { it.isNotBlank() },
                    ).joinToString(" • ").ifBlank { "Google Account" }
                    Text(
                        text = stringResource(R.string.settings_signed_in_as, accountLabel),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val syncStatusText = when (cloudSyncState) {
                        is CloudUiState.Loading -> stringResource(R.string.settings_sync_status_syncing)
                        is CloudUiState.Success -> stringResource(
                            R.string.settings_sync_status_minimal,
                            cloudSyncState.data.aiMessagesUsedToday,
                            cloudSyncState.data.aiDailyLimit,
                        )
                        is CloudUiState.Error -> cloudSyncState.message
                        null -> stringResource(R.string.settings_sync_status_synced)
                    }
                    Text(
                        text = syncStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (cloudSyncState is CloudUiState.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("settings_sync_status_text"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSyncNow,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_sync_now_button"),
                        ) {
                            Text(stringResource(R.string.settings_sync_now))
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_sign_out_button"),
                        ) {
                            Text(stringResource(R.string.settings_sign_out))
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.settings_offline_mode_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("settings_offline_account_text"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onSignIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_in_button"),
                    ) {
                        Text(stringResource(R.string.ai_signin_cta))
                    }
                }
            }
        }

        // Reading & Schedule
        item {
            SectionCard(title = stringResource(R.string.settings_general)) {
                Text(stringResource(R.string.onb_step_language), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.settings.uiLanguage == "en",
                        onClick = { viewModel.setUiLanguage("en") },
                        label = { Text("English") },
                    )
                    FilterChip(
                        selected = state.settings.uiLanguage == "am",
                        onClick = { viewModel.setUiLanguage("am") },
                        label = { Text("አማርኛ") },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.onb_step_translation), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.translations.forEach { t ->
                        FilterChip(
                            selected = state.settings.selectedTranslationId == t.id,
                            onClick = { viewModel.setTranslation(t.id) },
                            label = { Text(t.name) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showOnlineBiblesSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_online_bibles_button"),
                ) {
                    Text(stringResource(R.string.online_bibles_button))
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.onb_step_goal_plan), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                val currentPlanType = ReadingPlanType.fromId(state.settings.activePlanId)
                val currentPlanLabel = state.activePlanLabel.ifBlank {
                    ReadingPlanEngine.localizedPlanLabel(
                        currentPlanType,
                        state.settings.customPlanBookCodes,
                        state.settings.uiLanguage,
                    )
                }
                val currentTotalChapters = state.activePlanTotalChapters.takeIf { it > 0 }
                    ?: ReadingPlanEngine.chaptersForPlan(
                        currentPlanType,
                        state.settings.customPlanBookCodes,
                    ).size
                val estDays = ReadingPlanEngine.estimateDays(
                    currentTotalChapters,
                    state.settings.dailyGoalChapters,
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = currentPlanLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.plan_summary_format,
                                state.settings.dailyGoalChapters,
                                currentTotalChapters,
                                estDays,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showPlanSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_customize_plan_button"),
                        ) {
                            Text(stringResource(R.string.plan_customize))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.onb_reset_time_label), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                HourPickerRow(
                    hour = state.settings.resetHour,
                    minute = state.settings.resetMinute,
                    onAdjustHour = { delta ->
                        viewModel.setResetTime((state.settings.resetHour + delta + 24) % 24, state.settings.resetMinute)
                    },
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.onb_reminder_toggle), style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = state.settings.reminderEnabled,
                        onCheckedChange = {
                            viewModel.setReminder(it, state.settings.reminderHour, state.settings.reminderMinute)
                        },
                    )
                }
                if (state.settings.reminderEnabled) {
                    HourPickerRow(
                        hour = state.settings.reminderHour,
                        minute = state.settings.reminderMinute,
                        onAdjustHour = { delta ->
                            viewModel.setReminder(
                                true,
                                (state.settings.reminderHour + delta + 24) % 24,
                                state.settings.reminderMinute,
                            )
                        },
                    )
                }
            }
        }

        // App Blocking Controls
        item {
            SectionCard(title = stringResource(R.string.settings_blocking)) {
                OutlinedButton(
                    onClick = { showAppsSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_manage_apps_button"),
                ) {
                    Text("${stringResource(R.string.settings_manage_apps)} (${state.blockedCount})")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.onb_step_permissions))
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state.isPausedNow) {
                    Button(
                        onClick = { viewModel.resumeBlockingNow() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.settings_resume_blocking))
                    }
                } else {
                    OutlinedButton(
                        onClick = { showPauseDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_pause_blocking_button"),
                    ) {
                        Text(stringResource(R.string.settings_pause_blocking))
                    }
                }
            }
        }

        // Notices & Licenses
        item {
            SectionCard(title = stringResource(R.string.settings_about)) {
                SettingsRowLink(stringResource(R.string.settings_copyrights)) {
                    showCopyrightDialog = true
                }
                SettingsRowLink(stringResource(R.string.settings_privacy)) {
                    showPrivacyDialog = true
                }
                SettingsRowLink(stringResource(R.string.settings_mit)) {
                    showMitDialog = true
                }
                if (BuildConfig.ENABLE_SUPPORT_LINK) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SUPPORT_LINK_URL)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.settings_support_title))
                    }
                    Text(
                        text = stringResource(R.string.settings_support_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showPlanSheet) {
        ReadingPlanPickerSheet(
            initialPlanType = ReadingPlanType.fromId(state.settings.activePlanId),
            initialCustomBookCodes = state.settings.customPlanBookCodes,
            initialDailyGoal = state.settings.dailyGoalChapters,
            uiLanguage = state.settings.uiLanguage,
            onApply = { planType, books, dailyGoal ->
                viewModel.applyReadingPlan(planType, books, dailyGoal)
            },
            onDismiss = { showPlanSheet = false },
        )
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

    if (showAppsSheet) {
        ModalBottomSheet(onDismissRequest = { showAppsSheet = false }) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.blockedApps, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.toggleBlockedApp(app.packageName, !app.isBlocked) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Checkbox(
                            checked = app.isBlocked,
                            onCheckedChange = { viewModel.toggleBlockedApp(app.packageName, it) },
                        )
                    }
                }
            }
        }
    }

    // 15-second deliberate confirmation delay for Pause Blocking
    if (showPauseDialog) {
        var countdown by remember { mutableIntStateOf(15) }
        LaunchedEffect(showPauseDialog) {
            while (countdown > 0) {
                delay(1000L)
                countdown--
            }
        }
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            title = { Text(stringResource(R.string.settings_pause_confirm_title)) },
            text = { Text(stringResource(R.string.settings_pause_confirm_body, countdown)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.pauseBlockingForOneHour()
                        showPauseDialog = false
                    },
                    enabled = countdown == 0,
                    modifier = Modifier.testTag("pause_confirm_cta"),
                ) {
                    Text(
                        if (countdown > 0) "${stringResource(R.string.settings_pause_confirm_cta)} (${countdown}s)"
                        else stringResource(R.string.settings_pause_confirm_cta),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseDialog = false }) {
                    Text(stringResource(R.string.onb_back))
                }
            },
        )
    }

    if (showCopyrightDialog) {
        AlertDialog(
            onDismissRequest = { showCopyrightDialog = false },
            title = { Text(stringResource(R.string.settings_copyrights)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.translations.forEach { t ->
                        Column {
                            Text(t.name, fontWeight = FontWeight.Bold)
                            Text(t.copyright, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                t.licenseNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCopyrightDialog = false }) { Text("OK") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.settings_privacy)) },
            text = { Text(stringResource(R.string.privacy_policy_body)) },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("OK") }
            },
        )
    }

    if (showMitDialog) {
        AlertDialog(
            onDismissRequest = { showMitDialog = false },
            title = { Text(stringResource(R.string.settings_mit)) },
            text = { Text(stringResource(R.string.mit_license_body)) },
            confirmButton = {
                TextButton(onClick = { showMitDialog = false }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsRowLink(
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
