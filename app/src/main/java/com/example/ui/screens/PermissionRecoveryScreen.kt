package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.blocking.PermissionHelper
import com.example.ui.TikBibleUiState

@Composable
fun PermissionRecoveryScreen(
    state: TikBibleUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        onRefresh()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.onb_back))
                }
                Text(
                    text = stringResource(R.string.onb_step_permissions),
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.recovery_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    PermissionExplanationCard(
                        title = stringResource(R.string.onb_perm_usage_title),
                        description = stringResource(R.string.onb_perm_usage_desc),
                        granted = state.permissions.usageAccessGranted,
                        buttonLabel = stringResource(R.string.onb_grant),
                        onAction = { context.startActivity(PermissionHelper.usageAccessIntent(context)) },
                        testTag = "recovery_usage_btn",
                    )
                }
                item {
                    PermissionExplanationCard(
                        title = stringResource(R.string.onb_perm_overlay_title),
                        description = stringResource(R.string.onb_perm_overlay_desc),
                        granted = state.permissions.overlayGranted,
                        buttonLabel = stringResource(R.string.onb_grant),
                        onAction = { context.startActivity(PermissionHelper.overlayPermissionIntent(context)) },
                        testTag = "recovery_overlay_btn",
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    item {
                        PermissionExplanationCard(
                            title = stringResource(R.string.onb_perm_notif_title),
                            description = stringResource(R.string.onb_perm_notif_desc),
                            granted = state.permissions.notificationsGranted,
                            buttonLabel = stringResource(R.string.onb_grant),
                            onAction = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            testTag = "recovery_notif_btn",
                        )
                    }
                }
                item {
                    PermissionExplanationCard(
                        title = stringResource(R.string.onb_perm_battery_title),
                        description = stringResource(R.string.onb_perm_battery_desc),
                        granted = state.permissions.batteryUnrestricted,
                        buttonLabel = stringResource(R.string.onb_open_settings),
                        onAction = { context.startActivity(PermissionHelper.batteryOptimizationSettingsIntent()) },
                        testTag = "recovery_battery_btn",
                    )
                }
            }

            Button(
                onClick = {
                    onRefresh()
                    onBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .height(52.dp),
            ) {
                Text(stringResource(R.string.onb_back))
            }
        }
    }
}
