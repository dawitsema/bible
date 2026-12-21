package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.bible.remote.BibleDownloadState
import androidx.compose.ui.draw.clip
import com.example.data.bible.TranslationInfo
import com.example.data.bible.remote.EthiopianLanguageMatcher
import com.example.data.bible.remote.RemoteBibleCatalogState
import com.example.data.bible.remote.RemoteTranslationItem
import com.example.ui.theme.AppIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineBiblesSheet(
    catalog: RemoteBibleCatalogState,
    uiLanguage: String,
    onRefresh: () -> Unit,
    onAddTranslation: (RemoteTranslationItem) -> Unit,
    onRemoveTranslation: (String) -> Unit,
    onDownloadTranslation: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val twoItems = remember(catalog.items) {
        catalog.items.filter { it.id in TranslationInfo.ALLOWED_AMHARIC_IDS }
            .ifEmpty { com.example.data.bible.remote.TwoBibleCatalog.ALL_ITEMS }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("online_bibles_sheet"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.online_bibles_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.online_bibles_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !catalog.isLoading,
                    modifier = Modifier.testTag("online_bibles_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.online_bibles_refresh),
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("online_bibles_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.verse_study_close),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // API.Bible key status & monthly quota banner
            val limitReached = catalog.apiBibleConfigured &&
                catalog.apiBibleMonthlyUsed >= catalog.apiBibleMonthlyLimit
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(14.dp),
                color = when {
                    limitReached -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    catalog.apiBibleConfigured -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                },
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("online_bibles_api_status"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val statusTint = when {
                        limitReached -> MaterialTheme.colorScheme.onErrorContainer
                        catalog.apiBibleConfigured -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Text(
                        text = stringResource(
                            if (catalog.apiBibleConfigured) {
                                R.string.online_bibles_api_connected
                            } else {
                                R.string.online_bibles_api_missing_key
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (catalog.apiBibleConfigured) FontWeight.SemiBold else FontWeight.Normal,
                        color = statusTint,
                    )
                    if (catalog.apiBibleConfigured) {
                        Text(
                            text = if (limitReached) {
                                stringResource(
                                    R.string.online_bibles_api_limit_reached,
                                    catalog.apiBibleMonthlyLimit,
                                )
                            } else {
                                stringResource(
                                    R.string.online_bibles_api_quota,
                                    catalog.apiBibleMonthlyUsed,
                                    catalog.apiBibleMonthlyLimit,
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = statusTint,
                            modifier = Modifier.testTag("online_bibles_api_quota"),
                        )
                    }
                    if (!catalog.openBibleStatus.isNullOrBlank()) {
                        Text(
                            text = catalog.openBibleStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusTint.copy(alpha = 0.85f),
                        )
                    }
                    if (!catalog.apiBibleStatus.isNullOrBlank()) {
                        Text(
                            text = catalog.apiBibleStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusTint.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            if (!catalog.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = catalog.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            if (catalog.isLoading) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.online_bibles_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(twoItems, key = { it.id }) { item ->
                    val isAdded = item.id in catalog.enabledIds
                    val cachedCount = catalog.cachedChapterCounts[item.id] ?: 0
                    val downloadState = catalog.downloads[item.id]
                    RemoteTranslationCard(
                        item = item,
                        isAdded = isAdded,
                        cachedChapterCount = cachedCount,
                        downloadState = downloadState,
                        onAdd = { onAddTranslation(item) },
                        onDownload = { onDownloadTranslation(item.id) },
                        onCancelDownload = { onCancelDownload(item.id) },
                        onClearCache = { onRemoveTranslation(item.id) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun RemoteTranslationCard(
    item: RemoteTranslationItem,
    isAdded: Boolean,
    cachedChapterCount: Int,
    downloadState: BibleDownloadState?,
    onAdd: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onClearCache: () -> Unit,
) {
    val isPinned = remember(item) { EthiopianLanguageMatcher.isPinned(item) }
    val totalChapters = item.chapterCount.takeIf { it > 0 } ?: 1_189
    val isDownloading = downloadState?.isDownloading == true
    val isFullyDownloaded = cachedChapterCount >= totalChapters || downloadState?.isComplete == true
    val shownCompleted = maxOf(cachedChapterCount, downloadState?.completedChapters ?: 0).coerceAtMost(totalChapters)
    val percent = ((shownCompleted.toFloat() / totalChapters) * 100f).toInt().coerceIn(0, 100)
    val hasPartial = shownCompleted in 1 until totalChapters

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_bible_card_${item.remoteId}"),
        shape = RoundedCornerShape(16.dp),
        color = when {
            isAdded -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            isPinned -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = when {
            isAdded -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            isPinned -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
            else -> null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isPinned) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("online_bible_pinned_${item.remoteId}"),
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
                                    text = stringResource(R.string.online_bibles_pinned_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        if (isFullyDownloaded) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.testTag("online_bible_ready_${item.remoteId}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.online_bibles_downloaded_all),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "${item.localName.ifBlank { item.name }} (${item.shortName})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (item.localName.isNotBlank() && item.localName != item.name) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val (sourceResId, badgeColor) = when (item.source) {
                        TranslationInfo.SOURCE_API_BIBLE ->
                            R.string.online_bibles_source_api to MaterialTheme.colorScheme.tertiaryContainer
                        TranslationInfo.SOURCE_GET_BIBLE ->
                            R.string.online_bibles_source_getbible to MaterialTheme.colorScheme.primaryContainer
                        TranslationInfo.SOURCE_BOLLS_LIFE ->
                            R.string.online_bibles_source_bolls to MaterialTheme.colorScheme.surfaceVariant
                        else ->
                            R.string.online_bibles_source_open to MaterialTheme.colorScheme.secondaryContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor,
                    ) {
                        Text(
                            text = stringResource(sourceResId),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = "${item.languageName} • ${stringResource(R.string.online_bibles_books_count, item.bookCount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (shownCompleted > 0) {
                        stringResource(R.string.online_bibles_cached_chapters_count, shownCompleted)
                    } else {
                        stringResource(R.string.online_bibles_cached_note)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                )
            }

            if (isDownloading || (hasPartial && downloadState != null)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { (shownCompleted.toFloat() / totalChapters).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .testTag("online_bible_progress_${item.remoteId}"),
                    )
                    val bookName = downloadState?.currentBookName.orEmpty()
                    Text(
                        text = if (bookName.isNotBlank()) {
                            stringResource(
                                R.string.online_bibles_download_progress_book,
                                bookName,
                                shownCompleted,
                                totalChapters,
                                percent,
                            )
                        } else {
                            stringResource(
                                R.string.online_bibles_download_progress,
                                shownCompleted,
                                totalChapters,
                                percent,
                            )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.source == TranslationInfo.SOURCE_API_BIBLE &&
                        downloadState != null &&
                        (downloadState.cacheHits > 0 || downloadState.upstreamRequests > 0)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.online_bibles_download_cache_stats,
                                downloadState.cacheHits,
                                downloadState.upstreamRequests,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            if (!downloadState?.errorMessage.isNullOrBlank()) {
                Text(
                    text = downloadState?.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isAdded) {
                    Button(
                        onClick = onAdd,
                        modifier = Modifier.testTag("online_bible_add_${item.remoteId}"),
                    ) {
                        Text(stringResource(R.string.online_bibles_add))
                    }
                } else {
                    if (isDownloading) {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.testTag("online_bible_stop_${item.remoteId}"),
                        ) {
                            Text(stringResource(R.string.online_bibles_cancel_download))
                        }
                    } else if (!isFullyDownloaded) {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.testTag("online_bible_download_${item.remoteId}"),
                        ) {
                            Icon(
                                imageVector = AppIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (hasPartial) R.string.online_bibles_resume_download
                                    else R.string.online_bibles_download,
                                ),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = cachedChapterCount > 0 || isDownloading,
                        modifier = Modifier.testTag("online_bible_remove_${item.remoteId}"),
                    ) {
                        Text(stringResource(R.string.online_bibles_remove))
                    }
                }
            }
        }
    }
}
