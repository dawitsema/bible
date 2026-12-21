package com.example.ui.cloud

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudAiUsage
import com.example.data.cloud.CloudSyncRepository
import com.example.data.user.UserPreferencesRepository
import com.example.data.user.UserSettings
import com.example.domain.ReadingDayClock
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

data class CloudSyncSnapshot(
    val aiMessagesUsedToday: Int = 0,
    val aiDailyLimit: Int = CloudAiUsage.DAILY_LIMIT,
    val lastSyncedEpochMs: Long = 0L,
)

/**
 * Syncs only the minimum required daily AI quota counter (today's single document) to Firestore.
 * Bookmarks, favorites, highlights, reading history, and preferences stay strictly local.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CloudSyncViewModel(
    private val repository: CloudSyncRepository,
    private val prefs: UserPreferencesRepository,
    private val currentUserId: String,
) : ViewModel() {

    private var pushSyncJob: Job? = null
    private val lastSyncedMsFlow = MutableStateFlow(0L)

    val syncState: StateFlow<CloudUiState<CloudSyncSnapshot>> =
        prefs.settingsFlow
            .map { todayLogicalIso(it) }
            .distinctUntilChanged()
            .flatMapLatest { todayIso ->
                repository.observeTodayAiUsage(currentUserId, todayIso)
                    .map<CloudAiUsage?, CloudUiState<CloudSyncSnapshot>> { todayCloudUsage ->
                        val local = prefs.getSettingsOnce()
                        if (todayCloudUsage != null) {
                            prefs.reconcileAiUsageFromCloud(
                                logicalDate = todayIso,
                                remoteCount = todayCloudUsage.messageCount.toInt(),
                            )
                        }
                        val usedToday = maxOf(
                            if (local.aiUsageDate == todayIso) local.aiUsageCount else 0,
                            todayCloudUsage?.messageCount?.toInt() ?: 0,
                        ).coerceIn(0, CloudAiUsage.DAILY_LIMIT)

                        val syncedAt = System.currentTimeMillis()
                        lastSyncedMsFlow.value = syncedAt
                        CloudUiState.Success(
                            CloudSyncSnapshot(
                                aiMessagesUsedToday = usedToday,
                                aiDailyLimit = CloudAiUsage.DAILY_LIMIT,
                                lastSyncedEpochMs = syncedAt,
                            ),
                        )
                    }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing minimal cloud quota sync", rootError)
                emit(CloudUiState.Error(rootError.localizedMessage ?: "Failed to sync with Firebase"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading,
            )

    init {
        startMinimalQuotaPushLoop()
    }

    private fun startMinimalQuotaPushLoop() {
        pushSyncJob?.cancel()
        pushSyncJob = viewModelScope.launch {
            syncNowInternal()
            prefs.settingsFlow
                .map { it.aiUsageDate to it.aiUsageCount }
                .distinctUntilChanged()
                .collect { (usageDate, usageCount) ->
                    pushAiQuotaIfNeeded(usageDate, usageCount)
                }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            syncNowInternal()
        }
    }

    fun prepareForSignOut() {
        pushSyncJob?.cancel()
        pushSyncJob = null
    }

    private suspend fun syncNowInternal() {
        val settings = prefs.getSettingsOnce()
        pushAiQuotaIfNeeded(settings.aiUsageDate, settings.aiUsageCount)
    }

    private suspend fun pushAiQuotaIfNeeded(usageDate: String, usageCount: Int) {
        if (usageDate.isNotBlank() && usageCount > 0) {
            repository.upsertAiUsage(
                userId = currentUserId,
                logicalDate = usageDate,
                messageCount = usageCount,
            )
            lastSyncedMsFlow.value = System.currentTimeMillis()
        }
    }

    private fun todayLogicalIso(settings: UserSettings): String =
        ReadingDayClock.evaluateWithTamperGuard(
            nowWallMs = System.currentTimeMillis(),
            nowElapsedMs = SystemClock.elapsedRealtime(),
            timeZone = TimeZone.getDefault(),
            resetHour = settings.resetHour,
            resetMinute = settings.resetMinute,
            lastAnchorWallMs = settings.lastAnchorWallMs,
            lastAnchorElapsedMs = settings.lastAnchorElapsedMs,
            maxLogicalDateSeenIso = settings.maxLogicalDateSeen,
        ).logicalDate.toIsoString()

    override fun onCleared() {
        pushSyncJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
