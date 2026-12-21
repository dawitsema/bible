package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.example.R
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiUsageQuota
import com.example.ai.FirebaseVerseStudyGateway
import com.example.ai.StudyRole
import com.example.ai.StudyStreamEvent
import com.example.ai.VerseStudyContext
import com.example.ai.VerseStudyGateway
import com.example.ai.VerseStudyMessage
import com.example.ai.VerseStudyPromptBuilder
import com.example.ai.VerseStudyUiState
import com.example.blocking.BlockingPermissionState
import com.example.blocking.BlockingScheduler
import com.example.blocking.PermissionHelper
import com.example.blocking.SocialAppDiscovery
import com.example.data.bible.BibleBook
import com.example.data.bible.BibleDatabaseManager
import com.example.data.bible.BibleVerse
import com.example.data.bible.ChapterRef
import com.example.data.bible.CrossTranslationVerse
import com.example.data.bible.SearchResult
import com.example.data.bible.TranslationInfo
import com.example.data.bible.remote.BibleDownloadState
import com.example.data.bible.remote.BollsBibleService
import com.example.data.bible.remote.EthiopianLanguageMatcher
import com.example.data.bible.remote.GetBibleService
import com.example.data.bible.remote.OpenBibleService
import com.example.data.bible.remote.RemoteBibleCacheStore
import com.example.data.bible.remote.RemoteBibleCatalogState
import com.example.data.bible.remote.RemoteTranslationItem
import com.example.data.bible.remote.TwoBibleCatalog
import com.example.data.user.BlockedAppEntity
import com.example.data.user.BookmarkEntity
import com.example.data.user.DailyCompletionEntity
import com.example.data.user.HighlightEntity
import com.example.data.user.ReadChapterEntity
import com.example.data.user.ReaderMode
import com.example.data.user.ReaderTheme
import com.example.data.user.ReadingPlanStateEntity
import com.example.data.user.UserDatabase
import com.example.data.user.UserPreferencesRepository
import com.example.data.user.UserSettings
import com.example.domain.CanonicalBibleCatalog
import com.example.domain.CompletionRuleEngine
import com.example.domain.DataExportManager
import com.example.domain.LogicalDate
import com.example.domain.ReadingDayClock
import com.example.domain.ReadingPlanEngine
import com.example.domain.ReadingPlanType
import com.example.domain.StreakCalculator
import com.example.domain.StreakSummary
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PassageChapterContent(
    val bookCode: String,
    val bookNameEn: String,
    val bookNameAm: String,
    val chapter: Int,
    val translationUsed: String,
    val translationLanguage: String = "en",
    val isFallbackTranslation: Boolean,
    val verses: List<BibleVerse>,
)

data class ReaderSessionState(
    val isGuidedTodayMode: Boolean = false,
    val activeTranslationId: String = TranslationInfo.ID_AMH_1954,
    val currentBookCode: String = "MAT",
    val currentChapter: Int = 1,
    val currentVerse: Int = 1,
    val targetScrollVerse: Int? = null,
    val chapters: List<PassageChapterContent> = emptyList(),
    val hasPreviousChapter: Boolean = false,
    val hasNextChapter: Boolean = false,
    val isUsingFallback: Boolean = false,
    val requiredSeconds: Int = 15,
    val elapsedSeconds: Int = 0,
    val reachedEnd: Boolean = false,
    val showCelebration: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val crossTranslationResults: List<CrossTranslationVerse> = emptyList(),
    val isLoadingComparisons: Boolean = false,
    val isLoading: Boolean = false,
    val chapterErrorMessage: String? = null,
) {
    val canCompleteToday: Boolean
        get() = isGuidedTodayMode &&
            CompletionRuleEngine.canComplete(reachedEnd, elapsedSeconds, requiredSeconds)
}

data class TikBibleUiState(
    val isReady: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val translations: List<TranslationInfo> = emptyList(),
    val currentBooks: List<BibleBook> = emptyList(),
    val blockedApps: List<BlockedAppEntity> = emptyList(),
    val permissions: BlockingPermissionState = BlockingPermissionState(
        usageAccessGranted = false,
        overlayGranted = false,
        notificationsGranted = false,
        batteryUnrestricted = true,
    ),
    val logicalToday: LogicalDate = LogicalDate(2026, 1, 1),
    val isClockTamperDetected: Boolean = false,
    val completions: List<DailyCompletionEntity> = emptyList(),
    val recentChapters: List<ReadChapterEntity> = emptyList(),
    val streak: StreakSummary = StreakSummary(0, 0, 0, 0, false, emptyList()),
    val todaysPassageRefs: List<ChapterRef> = emptyList(),
    val todaysPassageSummary: String = "",
    val todaysUsesFallback: Boolean = false,
    val activePlanLabel: String = "",
    val activePlanTotalChapters: Int = 0,
    val activePlanCurrentIndex: Int = 0,
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList(),
    val reader: ReaderSessionState = ReaderSessionState(),
    val verseStudy: VerseStudyUiState = VerseStudyUiState(),
    val remoteCatalog: RemoteBibleCatalogState = RemoteBibleCatalogState(),
    val statusMessage: String? = null,
) {
    val blockedCount: Int get() = blockedApps.count { it.isBlocked }
    val isPausedNow: Boolean get() = settings.pauseUntilEpochMs > System.currentTimeMillis()
    val needsPermissionRecovery: Boolean
        get() = settings.onboardingCompleted && blockedCount > 0 && !permissions.allRequiredBlockingGranted
}

class TikBibleViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = UserPreferencesRepository(appContext)
    private val userDb = UserDatabase.getInstance(appContext)
    private val bibleDb = BibleDatabaseManager(appContext)
    private val openBibleService = OpenBibleService()
    private val getBibleService = GetBibleService()
    private val bollsBibleService = BollsBibleService()
    private val remoteCache = RemoteBibleCacheStore(appContext)

    private val permissionsFlow = MutableStateFlow(PermissionHelper.inspect(appContext))
    private val translationsFlow = MutableStateFlow(TwoBibleCatalog.toTranslationInfos())
    private val currentBooksFlow = MutableStateFlow(CanonicalBibleCatalog.books)
    private val readerStateFlow = MutableStateFlow(ReaderSessionState(isLoading = true))
    private val verseStudyFlow = MutableStateFlow(VerseStudyUiState())
    private val remoteCatalogFlow = MutableStateFlow(
        RemoteBibleCatalogState(
            items = TwoBibleCatalog.ALL_ITEMS,
            enabledIds = TranslationInfo.ALLOWED_AMHARIC_IDS,
        )
    )
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val readyFlow = MutableStateFlow(false)

    private val defaultVerseStudyGateway: VerseStudyGateway by lazy { FirebaseVerseStudyGateway() }
    @Volatile
    private var verseStudyGatewayOverride: VerseStudyGateway? = null
    private fun activeStudyGateway(): VerseStudyGateway = verseStudyGatewayOverride ?: defaultVerseStudyGateway

    private var readingTimerJob: Job? = null
    private var chapterLoadJob: Job? = null
    private var verseStudyJob: Job? = null
    private val downloadJobs = mutableMapOf<String, Job>()
    private var verseStudyMessageCounter = 0L
    private var isAppendingNextChapter = false
    @Volatile
    private var preferredOtTranslationId: String? = null

    val uiState: StateFlow<TikBibleUiState> = combine(
        prefs.settingsFlow,
        userDb.blockedAppDao().observeAll(),
        userDb.readingPlanDao().observeAll(),
        userDb.dailyCompletionDao().observeAll(),
        userDb.readChapterDao().observeAll(),
        userDb.bookmarkDao().observeAll(),
        userDb.highlightDao().observeAll(),
        permissionsFlow,
        translationsFlow,
        currentBooksFlow,
        readerStateFlow,
        verseStudyFlow,
        statusMessageFlow,
        readyFlow,
        remoteCatalogFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val settings = values[0] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val blockedApps = values[1] as List<BlockedAppEntity>
        @Suppress("UNCHECKED_CAST")
        val planStates = values[2] as List<ReadingPlanStateEntity>
        @Suppress("UNCHECKED_CAST")
        val completions = values[3] as List<DailyCompletionEntity>
        @Suppress("UNCHECKED_CAST")
        val readChapters = values[4] as List<ReadChapterEntity>
        @Suppress("UNCHECKED_CAST")
        val bookmarks = values[5] as List<BookmarkEntity>
        @Suppress("UNCHECKED_CAST")
        val highlights = values[6] as List<HighlightEntity>
        val perms = values[7] as BlockingPermissionState
        @Suppress("UNCHECKED_CAST")
        val translations = values[8] as List<TranslationInfo>
        @Suppress("UNCHECKED_CAST")
        val books = values[9] as List<BibleBook>
        val reader = values[10] as ReaderSessionState
        val verseStudy = values[11] as VerseStudyUiState
        val statusMsg = values[12] as String?
        val isReady = values[13] as Boolean
        val remoteCatalog = values[14] as RemoteBibleCatalogState

        val clockEval = ReadingDayClock.evaluateWithTamperGuard(
            nowWallMs = System.currentTimeMillis(),
            nowElapsedMs = SystemClock.elapsedRealtime(),
            timeZone = TimeZone.getDefault(),
            resetHour = settings.resetHour,
            resetMinute = settings.resetMinute,
            lastAnchorWallMs = settings.lastAnchorWallMs,
            lastAnchorElapsedMs = settings.lastAnchorElapsedMs,
            maxLogicalDateSeenIso = settings.maxLogicalDateSeen,
        )
        val streak = StreakCalculator.calculate(completions, clockEval.logicalDate, readChapters)
        val planType = ReadingPlanType.fromId(settings.activePlanId)
        val planStateKey = ReadingPlanEngine.stateKey(planType, settings.customPlanBookCodes)
        val planIndex = planStates.firstOrNull { it.planId == planStateKey }?.currentChapterIndex ?: 0
        val planTotalChapters = ReadingPlanEngine.chaptersForPlan(planType, settings.customPlanBookCodes).size
        val planLabel = ReadingPlanEngine.localizedPlanLabel(
            plan = planType,
            customBookCodes = settings.customPlanBookCodes,
            uiLang = settings.uiLanguage,
        )
        val todaysRefs = ReadingPlanEngine.getTodaysChapters(
            plan = planType,
            currentIndex = planIndex,
            dailyGoalChapters = settings.dailyGoalChapters,
            customBookCodes = settings.customPlanBookCodes,
        )
        val activeTranslation = translations.firstOrNull { it.id == settings.selectedTranslationId }
        val usesFallback = activeTranslation?.testamentCoverage == "NT" &&
            todaysRefs.any { CanonicalBibleCatalog.byCode[it.bookCode]?.testament == "OT" }
        val passageLanguage = if (usesFallback) "en" else (activeTranslation?.language ?: settings.uiLanguage)
        val summary = ReadingPlanEngine.formatPassageSummary(todaysRefs, passageLanguage)

        val todayIso = clockEval.logicalDate.toIsoString()
        val dailyAiUsed = AiUsageQuota.usedCountForDate(
            storedDate = settings.aiUsageDate,
            storedCount = settings.aiUsageCount,
            todayIso = todayIso,
        )
        val syncedVerseStudy = verseStudy.copy(
            dailyUsedCount = dailyAiUsed,
            dailyLimit = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
        )

        TikBibleUiState(
            isReady = isReady,
            settings = settings,
            translations = translations,
            currentBooks = books,
            blockedApps = blockedApps,
            permissions = perms,
            logicalToday = clockEval.logicalDate,
            isClockTamperDetected = clockEval.isBackwardTamperDetected,
            completions = completions,
            recentChapters = readChapters,
            streak = streak,
            todaysPassageRefs = todaysRefs,
            todaysPassageSummary = summary,
            todaysUsesFallback = usesFallback,
            activePlanLabel = planLabel,
            activePlanTotalChapters = planTotalChapters,
            activePlanCurrentIndex = planIndex,
            bookmarks = bookmarks,
            highlights = highlights,
            reader = reader,
            verseStudy = syncedVerseStudy,
            remoteCatalog = remoteCatalog,
            statusMessage = statusMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TikBibleUiState(),
    )

    init {
        viewModelScope.launch {
            // Unpack bundled offline amh_1954.db.gz into filesDir/bibles on first launch
            val bundledTranslations = bibleDb.getTranslations()
            val bundledAmh = bundledTranslations.firstOrNull { it.id == TranslationInfo.ID_AMH_1954 }
            // Clean up any leftover cached NASV chapters from earlier builds
            remoteCache.deleteTranslationCache("apibible_nasv")
            val bundledChapters = bundledAmh?.chapterCount?.takeIf { it > 0 } ?: 1_189
            val cachedCounts = mapOf(
                TranslationInfo.ID_AMH_1954 to if (bundledAmh != null) {
                    bundledChapters
                } else {
                    remoteCache.getCachedChapterCount(TranslationInfo.ID_AMH_1954)
                },
            )
            val onlyTranslations = TranslationInfo.sortPinnedFirst(
                TwoBibleCatalog.toTranslationInfos(cachedCounts).map { info ->
                    if (info.id == TranslationInfo.ID_AMH_1954 && bundledAmh != null) {
                        info.copy(
                            dbFileName = bundledAmh.dbFileName,
                            source = TranslationInfo.SOURCE_BUNDLED,
                            copyright = bundledAmh.copyright,
                            licenseNotice = bundledAmh.licenseNotice,
                            bookCount = bundledAmh.bookCount,
                            chapterCount = bundledAmh.chapterCount,
                            verseCount = bundledAmh.verseCount,
                            isCachedOffline = true,
                        )
                    } else {
                        info
                    }
                }
            )
            translationsFlow.value = onlyTranslations
            remoteCatalogFlow.update {
                it.copy(
                    items = TwoBibleCatalog.ALL_ITEMS,
                    enabledIds = TranslationInfo.ALLOWED_AMHARIC_IDS,
                    cachedChapterCounts = cachedCounts,
                )
            }

            val settings = prefs.getSettingsOnce()
            val validTranslation = if (settings.selectedTranslationId in TranslationInfo.ALLOWED_AMHARIC_IDS) {
                settings.selectedTranslationId
            } else {
                TranslationInfo.ID_AMH_1954
            }
            if (validTranslation != settings.selectedTranslationId) {
                prefs.setSelectedTranslation(validTranslation)
            }
            preferredOtTranslationId = TranslationInfo.ID_AMH_1954
            currentBooksFlow.value = loadBooksForTranslation(validTranslation)
            refreshInstalledApps()
            loadLastReadInFreeReader()
            readyFlow.value = true
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    private suspend fun loadBooksForTranslation(translationId: String): List<BibleBook> {
        val bundledBooks = bibleDb.getBooks(translationId)
        if (bundledBooks.isNotEmpty()) return mergeWithCanonicalBooks(bundledBooks)
        val cached = remoteCache.loadBooks(translationId)
        if (!cached.isNullOrEmpty()) return mergeWithCanonicalBooks(cached)
        return CanonicalBibleCatalog.books
    }

    fun refreshOnlineBibleCatalog() {
        viewModelScope.launch {
            remoteCatalogFlow.update {
                it.copy(
                    isLoading = true,
                    items = TwoBibleCatalog.ALL_ITEMS,
                    enabledIds = TranslationInfo.ALLOWED_AMHARIC_IDS,
                    errorMessage = null,
                )
            }

            if (!isNetworkAvailable(appContext)) {
                remoteCatalogFlow.update {
                    it.copy(
                        isLoading = false,
                        items = TwoBibleCatalog.ALL_ITEMS,
                        enabledIds = TranslationInfo.ALLOWED_AMHARIC_IDS,
                        errorMessage = appContext.getString(R.string.online_bibles_offline_hint),
                    )
                }
                return@launch
            }

            // Resolve and cache 1954 Amharic Bible endpoint across free keyless sources
            val resolved1954 = discover1954AmharicEndpoint()
            val openStatus = if (resolved1954 != null) {
                "1954 ready via ${resolved1954.first}"
            } else {
                "1954 Amharic open source unreachable right now"
            }

            remoteCatalogFlow.update {
                it.copy(
                    isLoading = false,
                    openBibleStatus = openStatus,
                    items = TwoBibleCatalog.ALL_ITEMS,
                    enabledIds = TranslationInfo.ALLOWED_AMHARIC_IDS,
                    errorMessage = if (resolved1954 == null) openStatus else null,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                )
            }
        }
    }

    private suspend fun discover1954AmharicEndpoint(): Pair<String, String>? {
        val candidates = mutableListOf<RemoteTranslationItem>()
        getBibleService.fetchCatalog().onSuccess { candidates.addAll(it) }
            .onFailure { Log.w("TikBibleOnline", "GetBible catalog error: ${it.message}") }
        bollsBibleService.fetchCatalog().onSuccess { candidates.addAll(it) }
            .onFailure { Log.w("TikBibleOnline", "Bolls catalog error: ${it.message}") }
        openBibleService.fetchCatalog().onSuccess { candidates.addAll(it) }
            .onFailure { Log.w("TikBibleOnline", "OpenBible catalog error: ${it.message}") }
        val best = TwoBibleCatalog.pickBest1954(candidates) ?: return null
        remoteCache.saveResolvedEndpoint(TranslationInfo.ID_AMH_1954, best.source, best.remoteId)
        return best.source to best.remoteId
    }

    fun enableRemoteTranslation(item: RemoteTranslationItem) {
        if (item.id in TranslationInfo.ALLOWED_AMHARIC_IDS) {
            setTranslation(item.id)
        }
    }

    fun removeRemoteTranslation(translationId: String) {
        // Bundled offline Bible stays permanently inside the app
        val info = translationsFlow.value.firstOrNull { it.id == translationId }
        if (info?.source == TranslationInfo.SOURCE_BUNDLED) return
        // Cancel any active download and clear offline cache without removing the pinned Bible
        cancelOfflineBibleDownload(translationId)
        viewModelScope.launch {
            remoteCache.deleteTranslationCache(translationId)
            translationsFlow.update { list ->
                list.map { if (it.id == translationId) it.copy(isCachedOffline = false) else it }
            }
            remoteCatalogFlow.update { state ->
                state.copy(
                    cachedChapterCounts = state.cachedChapterCounts + (translationId to 0),
                    downloads = state.downloads - translationId,
                )
            }
            val label = info?.shortName ?: translationId
            statusMessageFlow.value = appContext.getString(R.string.online_bibles_removed_toast, label)
        }
    }

    fun startOfflineBibleDownload(translationId: String) {
        if (translationId !in TranslationInfo.ALLOWED_AMHARIC_IDS) return
        if (downloadJobs[translationId]?.isActive == true) return
        val existingInfo = translationsFlow.value.firstOrNull { it.id == translationId }
        if (existingInfo?.source == TranslationInfo.SOURCE_BUNDLED && existingInfo.isCachedOffline) {
            val total = existingInfo.chapterCount.takeIf { it > 0 } ?: 1_189
            updateDownloadState(translationId) {
                BibleDownloadState(
                    translationId = translationId,
                    isDownloading = false,
                    completedChapters = total,
                    totalChapters = total,
                    isComplete = true,
                )
            }
            return
        }
        if (!isNetworkAvailable(appContext)) {
            updateDownloadState(translationId) {
                it.copy(
                    isDownloading = false,
                    errorMessage = appContext.getString(R.string.online_bibles_offline_hint),
                )
            }
            return
        }

        val job = viewModelScope.launch {
            val uiLang = uiState.value.settings.uiLanguage
            val books = CanonicalBibleCatalog.books
            val totalChapters = books.sumOf { it.chapterCount }
            val cachedKeys = remoteCache.getCachedChapterKeys(translationId).toMutableSet()
            var completed = cachedKeys.size.coerceAtMost(totalChapters)

            updateDownloadState(translationId) {
                BibleDownloadState(
                    translationId = translationId,
                    isDownloading = true,
                    completedChapters = completed,
                    totalChapters = totalChapters,
                    currentBookName = "",
                    errorMessage = null,
                    isComplete = completed >= totalChapters,
                )
            }

            if (completed >= totalChapters) {
                markTranslationCached(translationId)
                return@launch
            }

            // 1. Try single-file whole-Bible download first (1 request saves all 1,189 chapters locally)
            val savedFromBundle = tryDownloadAndSaveWholeBible(translationId, totalChapters)
            if (savedFromBundle > 0) {
                cachedKeys.addAll(remoteCache.getCachedChapterKeys(translationId))
                completed = cachedKeys.size.coerceAtMost(totalChapters)
                markTranslationCached(translationId)
            }

            // 2. Fall back to chapter-by-chapter sync only for any chapters still missing locally
            if (isActive && completed < totalChapters) {
                for (book in books) {
                    if (!isActive) break
                    val missingChapters = (1..book.chapterCount).filter { ch ->
                        "${book.usfmCode}_$ch" !in cachedKeys
                    }
                    if (missingChapters.isEmpty()) continue
                    val bookLabel = book.localizedName(uiLang)
                    updateDownloadState(translationId) {
                        it.copy(currentBookName = bookLabel, completedChapters = completed, totalChapters = totalChapters)
                    }
                    for (ch in missingChapters) {
                        if (!isActive) break
                        val (verses, err) = load1954AmharicChapter(book.usfmCode, ch)
                        if (verses.isNotEmpty()) {
                            if (cachedKeys.add("${book.usfmCode}_$ch")) {
                                completed = cachedKeys.size.coerceAtMost(totalChapters)
                            }
                            updateDownloadState(translationId) {
                                it.copy(
                                    isDownloading = true,
                                    completedChapters = completed,
                                    totalChapters = totalChapters,
                                    currentBookName = bookLabel,
                                )
                            }
                        } else if (err != null) {
                            updateDownloadState(translationId) {
                                it.copy(
                                    isDownloading = false,
                                    completedChapters = completed,
                                    currentBookName = bookLabel,
                                    errorMessage = err,
                                )
                            }
                            return@launch
                        }
                    }
                }
            }

            if (isActive) {
                remoteCache.saveBooks(translationId, CanonicalBibleCatalog.books)
                markTranslationCached(translationId)
                updateDownloadState(translationId) {
                    it.copy(
                        isDownloading = false,
                        completedChapters = completed,
                        totalChapters = totalChapters,
                        currentBookName = "",
                        errorMessage = null,
                        isComplete = completed >= totalChapters,
                    )
                }
                val label = translationsFlow.value.firstOrNull { it.id == translationId }?.shortName ?: translationId
                statusMessageFlow.value = appContext.getString(R.string.online_bibles_download_complete_toast, label)
            }
        }
        downloadJobs[translationId] = job
        job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                updateDownloadState(translationId) {
                    it.copy(isDownloading = false)
                }
            }
            if (downloadJobs[translationId] === job) {
                downloadJobs.remove(translationId)
            }
        }
    }

    fun cancelOfflineBibleDownload(translationId: String) {
        downloadJobs.remove(translationId)?.cancel()
        updateDownloadState(translationId) {
            it.copy(isDownloading = false)
        }
    }

    private fun updateDownloadState(
        translationId: String,
        transform: (BibleDownloadState) -> BibleDownloadState,
    ) {
        remoteCatalogFlow.update { state ->
            val current = state.downloads[translationId] ?: BibleDownloadState(
                translationId = translationId,
                completedChapters = state.cachedChapterCounts[translationId] ?: 0,
            )
            state.copy(downloads = state.downloads + (translationId to transform(current)))
        }
    }

    fun refreshPermissionsAndApps() {
        permissionsFlow.value = PermissionHelper.inspect(appContext)
        viewModelScope.launch {
            refreshInstalledApps()
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    private suspend fun refreshInstalledApps() {
        val discovered = SocialAppDiscovery.discoverLaunchableApps(appContext)
        val existing = userDb.blockedAppDao().getAllOnce()
        val isInitial = existing.isEmpty()
        val merged = SocialAppDiscovery.mergeWithExisting(discovered, existing, isInitial)
        userDb.blockedAppDao().upsertAll(merged)
    }

    fun toggleBlockedApp(packageName: String, blocked: Boolean) {
        viewModelScope.launch {
            userDb.blockedAppDao().setBlocked(packageName, blocked)
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    fun setUiLanguage(lang: String) {
        viewModelScope.launch {
            prefs.setUiLanguage(lang)
        }
    }

    fun setTranslation(translationId: String) {
        viewModelScope.launch {
            applyTranslationPreference(translationId)
            val latestReader = readerStateFlow.value
            if (latestReader.isGuidedTodayMode) {
                openTodaysPassage()
            } else {
                openChapter(
                    bookCode = latestReader.currentBookCode,
                    chapter = latestReader.currentChapter,
                    targetVerse = latestReader.currentVerse.takeIf { it > 1 },
                )
            }
        }
    }

    fun switchToTranslationAtVerse(
        translationId: String,
        bookCode: String,
        chapter: Int,
        targetVerse: Int?,
    ) {
        viewModelScope.launch {
            applyTranslationPreference(translationId)
            openChapter(
                bookCode = bookCode,
                chapter = chapter,
                targetVerse = targetVerse,
            )
        }
    }

    private suspend fun applyTranslationPreference(translationId: String) {
        val translations = translationsFlow.value
        val currentReader = readerStateFlow.value
        val previousId = currentReader.chapters
            .firstOrNull {
                it.bookCode == currentReader.currentBookCode && it.chapter == currentReader.currentChapter
            }?.translationUsed
            ?: currentReader.chapters.firstOrNull()?.translationUsed
            ?: prefs.getSettingsOnce().selectedTranslationId
        if (translations.any { it.id == translationId && it.testamentCoverage == "OT_NT" && !it.isRemote }) {
            preferredOtTranslationId = translationId
        } else if (translations.any { it.id == previousId && it.testamentCoverage == "OT_NT" && !it.isRemote }) {
            preferredOtTranslationId = previousId
        }

        prefs.setSelectedTranslation(translationId)
        currentBooksFlow.value = loadBooksForTranslation(translationId)
    }

    fun openNewTestamentInSelectedTranslation() {
        openChapter("MAT", 1, null)
    }

    fun setDailyGoal(chapters: Int) {
        viewModelScope.launch { prefs.setDailyGoalChapters(chapters) }
    }

    fun setActivePlan(planId: String) {
        viewModelScope.launch {
            val settings = prefs.getSettingsOnce()
            val planType = ReadingPlanType.fromId(planId)
            val stateKey = ReadingPlanEngine.stateKey(planType, settings.customPlanBookCodes)
            prefs.setActivePlanId(planType.id)
            if (userDb.readingPlanDao().getByPlanId(stateKey) == null) {
                userDb.readingPlanDao().upsert(
                    ReadingPlanStateEntity(stateKey, 0, System.currentTimeMillis())
                )
            }
        }
    }

    fun applyReadingPlan(
        planType: ReadingPlanType,
        customBookCodes: List<String>,
        dailyGoalChapters: Int,
    ) {
        viewModelScope.launch {
            val clampedGoal = dailyGoalChapters.coerceIn(
                ReadingPlanEngine.MIN_DAILY_CHAPTERS,
                ReadingPlanEngine.MAX_DAILY_CHAPTERS,
            )
            val normalizedBooks = when (planType) {
                ReadingPlanType.BY_BOOK -> {
                    listOf(customBookCodes.firstOrNull { it in CanonicalBibleCatalog.byCode } ?: "JHN")
                }
                ReadingPlanType.CUSTOM_BOOKS -> {
                    val validSet = customBookCodes.filter { it in CanonicalBibleCatalog.byCode }.toSet()
                    if (validSet.isEmpty()) listOf("JHN")
                    else CanonicalBibleCatalog.books.filter { it.usfmCode in validSet }.map { it.usfmCode }
                }
                else -> customBookCodes
            }
            if (planType == ReadingPlanType.BY_BOOK || planType == ReadingPlanType.CUSTOM_BOOKS) {
                prefs.setCustomPlanBookCodes(normalizedBooks)
            }
            prefs.setDailyGoalChapters(clampedGoal)
            prefs.setActivePlanId(planType.id)
            val stateKey = ReadingPlanEngine.stateKey(planType, normalizedBooks)
            if (userDb.readingPlanDao().getByPlanId(stateKey) == null) {
                userDb.readingPlanDao().upsert(
                    ReadingPlanStateEntity(stateKey, 0, System.currentTimeMillis())
                )
            }
        }
    }

    fun setResetTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            prefs.setResetTime(hour, minute)
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            prefs.setReminder(enabled, hour, minute)
            BlockingScheduler.scheduleReminderAlarm(appContext, enabled, hour, minute)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            prefs.setOnboardingCompleted(true)
            val settings = prefs.getSettingsOnce()
            val planType = ReadingPlanType.fromId(settings.activePlanId)
            val stateKey = ReadingPlanEngine.stateKey(planType, settings.customPlanBookCodes)
            if (userDb.readingPlanDao().getByPlanId(stateKey) == null) {
                userDb.readingPlanDao().upsert(
                    ReadingPlanStateEntity(stateKey, 0, System.currentTimeMillis())
                )
            }
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    fun markReaderGuideSeen() {
        viewModelScope.launch {
            prefs.setReaderGuideSeen(true)
        }
    }

    fun openTodaysPassage() {
        chapterLoadJob?.cancel()
        chapterLoadJob = viewModelScope.launch {
            readerStateFlow.update { it.copy(isLoading = true, showCelebration = false) }
            val settings = prefs.getSettingsOnce()
            val planType = ReadingPlanType.fromId(settings.activePlanId)
            val stateKey = ReadingPlanEngine.stateKey(planType, settings.customPlanBookCodes)
            val planIndex = userDb.readingPlanDao().getByPlanId(stateKey)?.currentChapterIndex ?: 0
            val refs = ReadingPlanEngine.getTodaysChapters(
                plan = planType,
                currentIndex = planIndex,
                dailyGoalChapters = settings.dailyGoalChapters,
                customBookCodes = settings.customPlanBookCodes,
            )
            val (loaded, errorMsg) = loadPassageChaptersWithError(settings.selectedTranslationId, refs)
            val allVerseTexts = loaded.flatMap { ch -> ch.verses.map { it.text } }
            val requiredSec = CompletionRuleEngine.requiredReadingSeconds(allVerseTexts)
            val first = loaded.firstOrNull()

            readerStateFlow.value = ReaderSessionState(
                isGuidedTodayMode = true,
                activeTranslationId = settings.selectedTranslationId,
                currentBookCode = first?.bookCode ?: "MAT",
                currentChapter = first?.chapter ?: 1,
                targetScrollVerse = null,
                chapters = loaded,
                isUsingFallback = false,
                requiredSeconds = requiredSec,
                elapsedSeconds = 0,
                reachedEnd = false,
                showCelebration = false,
                isLoading = false,
                chapterErrorMessage = errorMsg,
            )
            startReadingTimer()
        }
    }

    fun loadLastReadInFreeReader() {
        chapterLoadJob?.cancel()
        chapterLoadJob = viewModelScope.launch {
            val settings = prefs.getSettingsOnce()
            loadChapterInternal(
                bookCode = settings.lastReadBookCode,
                chapter = settings.lastReadChapter,
                targetVerse = settings.lastReadVerse,
            )
        }
    }

    fun openChapter(bookCode: String, chapter: Int, targetVerse: Int?) {
        stopReadingTimer()
        isAppendingNextChapter = false
        chapterLoadJob?.cancel()
        chapterLoadJob = viewModelScope.launch {
            loadChapterInternal(bookCode, chapter, targetVerse)
        }
    }

    private suspend fun loadChapterInternal(bookCode: String, chapter: Int, targetVerse: Int?) {
        readerStateFlow.update { it.copy(isLoading = true, showCelebration = false, chapterErrorMessage = null) }
        val settings = prefs.getSettingsOnce()
        val (loaded, errorMsg) = loadPassageChaptersWithError(
            preferredTranslationId = settings.selectedTranslationId,
            refs = listOf(ChapterRef(bookCode, chapter)),
        )
        val actualTranslation = loaded.firstOrNull()?.translationUsed ?: settings.selectedTranslationId
        prefs.setLastReadPosition(actualTranslation, bookCode, chapter, targetVerse ?: 1)

        readerStateFlow.value = ReaderSessionState(
            isGuidedTodayMode = false,
            activeTranslationId = settings.selectedTranslationId,
            currentBookCode = bookCode,
            currentChapter = chapter,
            currentVerse = targetVerse ?: 1,
            targetScrollVerse = targetVerse,
            chapters = loaded,
            hasPreviousChapter = adjacentChapterRef(bookCode, chapter, -1) != null,
            hasNextChapter = adjacentChapterRef(bookCode, chapter, +1) != null,
            isUsingFallback = false,
            isLoading = false,
            chapterErrorMessage = errorMsg,
        )
    }

    fun openPreviousChapter() {
        val cur = readerStateFlow.value
        val prev = adjacentChapterRef(cur.currentBookCode, cur.currentChapter, -1) ?: return
        openChapter(prev.bookCode, prev.chapter, null)
    }

    fun openNextChapter() {
        val cur = readerStateFlow.value
        val next = adjacentChapterRef(cur.currentBookCode, cur.currentChapter, +1) ?: return
        openChapter(next.bookCode, next.chapter, null)
    }

    fun appendNextChapterInFreeReader() {
        val cur = readerStateFlow.value
        if (cur.isGuidedTodayMode || cur.isLoading || isAppendingNextChapter) return
        val lastLoaded = cur.chapters.lastOrNull() ?: return
        val nextRef = adjacentChapterRef(lastLoaded.bookCode, lastLoaded.chapter, +1) ?: return
        if (cur.chapters.any { it.bookCode == nextRef.bookCode && it.chapter == nextRef.chapter }) return

        isAppendingNextChapter = true
        viewModelScope.launch {
            try {
                val nextLoaded = loadPassageChapters(cur.activeTranslationId, listOf(nextRef))
                readerStateFlow.update { latest ->
                    if (latest.isGuidedTodayMode || latest.isLoading) {
                        latest
                    } else if (latest.chapters.any { it.bookCode == nextRef.bookCode && it.chapter == nextRef.chapter }) {
                        latest
                    } else {
                        latest.copy(
                            chapters = latest.chapters + nextLoaded,
                            isUsingFallback = latest.isUsingFallback || nextLoaded.any { it.isFallbackTranslation },
                        )
                    }
                }
            } finally {
                isAppendingNextChapter = false
            }
        }
    }

    private fun mergeWithCanonicalBooks(translationBooks: List<BibleBook>): List<BibleBook> {
        val byCode = translationBooks.associateBy { it.usfmCode }
        val mergedCanonical = CanonicalBibleCatalog.books.map { canonical ->
            byCode[canonical.usfmCode] ?: canonical
        }
        val extra = translationBooks.filter { it.usfmCode !in CanonicalBibleCatalog.byCode }
        return mergedCanonical + extra
    }

    private fun adjacentChapterRef(bookCode: String, chapter: Int, delta: Int): ChapterRef? =
        CanonicalBibleCatalog.adjacentChapter(
            bookCode = bookCode,
            chapter = chapter,
            delta = delta,
            availableBooks = currentBooksFlow.value,
        )

    private suspend fun loadPassageChapters(
        preferredTranslationId: String,
        refs: List<ChapterRef>,
    ): List<PassageChapterContent> = loadPassageChaptersWithError(preferredTranslationId, refs).first

    private suspend fun loadPassageChaptersWithError(
        preferredTranslationId: String,
        refs: List<ChapterRef>,
    ): Pair<List<PassageChapterContent>, String?> {
        val targetId = if (preferredTranslationId in TranslationInfo.ALLOWED_AMHARIC_IDS) {
            preferredTranslationId
        } else {
            TranslationInfo.ID_AMH_1954
        }
        val info = translationsFlow.value.firstOrNull { it.id == targetId }
            ?: TwoBibleCatalog.toTranslationInfos().firstOrNull { it.id == targetId }
            ?: TwoBibleCatalog.AMH_1954_ITEM.toTranslationInfo()
        var firstError: String? = null
        val chapters = refs.map { ref ->
            val (verses, err) = loadTwoBibleChapterWithCache(info, ref.bookCode, ref.chapter)
            if (err != null && firstError == null) firstError = err
            val bookMeta = CanonicalBibleCatalog.byCode[ref.bookCode]
            PassageChapterContent(
                bookCode = ref.bookCode,
                bookNameEn = bookMeta?.nameEn ?: ref.bookCode,
                bookNameAm = bookMeta?.nameAm ?: ref.bookCode,
                chapter = ref.chapter,
                translationUsed = info.id,
                translationLanguage = "am",
                isFallbackTranslation = false,
                verses = verses,
            )
        }
        val allEmpty = chapters.all { it.verses.isEmpty() }
        return chapters to if (allEmpty) firstError else null
    }

    private suspend fun loadTwoBibleChapterWithCache(
        info: TranslationInfo,
        bookCode: String,
        chapter: Int,
    ): Pair<List<BibleVerse>, String?> {
        // 1. Read straight from the bundled offline SQLite database inside the APK (instant, zero network)
        val bundled = bibleDb.getChapterVerses(info.id, bookCode, chapter)
        if (bundled.isNotEmpty()) return bundled to null

        // 2. Fallback to any locally cached chapter JSON
        val cached = remoteCache.loadChapter(info.id, bookCode, chapter)
        if (!cached.isNullOrEmpty()) return cached to null

        if (!isNetworkAvailable(appContext)) {
            return emptyList<BibleVerse>() to appContext.getString(
                R.string.online_bibles_chapter_offline_error,
                info.shortName,
            )
        }

        return load1954AmharicChapter(bookCode, chapter)
    }

    private suspend fun load1954AmharicChapter(
        bookCode: String,
        chapter: Int,
    ): Pair<List<BibleVerse>, String?> {
        // 1. Try previously discovered endpoint first
        val cachedEndpoint = remoteCache.loadResolvedEndpoint(TranslationInfo.ID_AMH_1954)
        if (cachedEndpoint != null) {
            val fetched = fetchFromSource(cachedEndpoint.first, cachedEndpoint.second, bookCode, chapter)
            if (!fetched.isNullOrEmpty()) {
                remoteCache.saveChapter(TranslationInfo.ID_AMH_1954, bookCode, chapter, fetched)
                markTranslationCached(TranslationInfo.ID_AMH_1954)
                return fetched to null
            }
        }

        // 2. Discover across GetBible v2 -> Bolls Life -> HelloAO Open Bible
        val discovered = discover1954AmharicEndpoint()
        if (discovered != null) {
            val fetched = fetchFromSource(discovered.first, discovered.second, bookCode, chapter)
            if (!fetched.isNullOrEmpty()) {
                remoteCache.saveChapter(TranslationInfo.ID_AMH_1954, bookCode, chapter, fetched)
                markTranslationCached(TranslationInfo.ID_AMH_1954)
                return fetched to null
            }
        }

        // 3. Direct well-known slug fallback probes (GetBible/Bolls)
        val directFallbacks = listOf(
            TranslationInfo.SOURCE_GET_BIBLE to "amharic",
            TranslationInfo.SOURCE_GET_BIBLE to "hsab",
            TranslationInfo.SOURCE_BOLLS_LIFE to "AMH",
            TranslationInfo.SOURCE_BOLLS_LIFE to "AMH1954",
        )
        for ((src, slug) in directFallbacks) {
            val fetched = fetchFromSource(src, slug, bookCode, chapter)
            if (!fetched.isNullOrEmpty()) {
                remoteCache.saveResolvedEndpoint(TranslationInfo.ID_AMH_1954, src, slug)
                remoteCache.saveChapter(TranslationInfo.ID_AMH_1954, bookCode, chapter, fetched)
                markTranslationCached(TranslationInfo.ID_AMH_1954)
                return fetched to null
            }
        }

        return emptyList<BibleVerse>() to appContext.getString(
            R.string.online_bibles_chapter_offline_error,
            "1954",
        )
    }

    private suspend fun tryDownloadAndSaveWholeBible(
        translationId: String,
        totalChapters: Int,
    ): Int {
        val candidates = mutableListOf<Pair<String, String>>()
        remoteCache.loadResolvedEndpoint(translationId)?.let { candidates.add(it) }
        if (candidates.isEmpty()) {
            discover1954AmharicEndpoint()?.let { candidates.add(it) }
        }
        candidates.addAll(
            listOf(
                TranslationInfo.SOURCE_GET_BIBLE to "amharic",
                TranslationInfo.SOURCE_GET_BIBLE to "hsab",
                TranslationInfo.SOURCE_BOLLS_LIFE to "AMH",
                TranslationInfo.SOURCE_BOLLS_LIFE to "AMH1954",
            )
        )
        for ((src, slug) in candidates.distinct()) {
            val fullMap = when (src) {
                TranslationInfo.SOURCE_GET_BIBLE ->
                    getBibleService.fetchFullBible(slug).getOrNull()
                TranslationInfo.SOURCE_BOLLS_LIFE ->
                    bollsBibleService.fetchFullBible(slug).getOrNull()
                else -> null
            }
            if (!fullMap.isNullOrEmpty()) {
                remoteCache.saveResolvedEndpoint(translationId, src, slug)
                remoteCache.saveBooks(translationId, CanonicalBibleCatalog.books)
                val saved = remoteCache.saveAllChaptersBatch(translationId, fullMap) { count, _ ->
                    updateDownloadState(translationId) {
                        it.copy(
                            isDownloading = true,
                            completedChapters = count.coerceAtMost(totalChapters),
                            totalChapters = totalChapters,
                            currentBookName = "",
                        )
                    }
                }
                return saved
            }
        }
        return 0
    }

    private suspend fun fetchFromSource(
        source: String,
        remoteId: String,
        bookCode: String,
        chapter: Int,
    ): List<BibleVerse>? = when (source) {
        TranslationInfo.SOURCE_GET_BIBLE ->
            getBibleService.fetchChapterVerses(remoteId, bookCode, chapter).getOrNull()
        TranslationInfo.SOURCE_BOLLS_LIFE ->
            bollsBibleService.fetchChapterVerses(remoteId, bookCode, chapter).getOrNull()
        TranslationInfo.SOURCE_OPEN_BIBLE ->
            openBibleService.fetchChapterVerses(remoteId, bookCode, chapter).getOrNull()
        else -> null
    }?.takeIf { it.isNotEmpty() }

    private fun markTranslationCached(translationId: String) {
        val count = remoteCache.getCachedChapterCount(translationId)
        translationsFlow.update { list ->
            list.map { if (it.id == translationId && !it.isCachedOffline) it.copy(isCachedOffline = true) else it }
        }
        remoteCatalogFlow.update { state ->
            state.copy(cachedChapterCounts = state.cachedChapterCounts + (translationId to count))
        }
    }

    fun setReaderActiveVisibility(visible: Boolean) {
        if (visible && readerStateFlow.value.isGuidedTodayMode && !readerStateFlow.value.showCelebration) {
            startReadingTimer()
        } else {
            stopReadingTimer()
        }
    }

    private fun startReadingTimer() {
        if (readingTimerJob?.isActive == true) return
        readingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                readerStateFlow.update { state ->
                    if (state.isGuidedTodayMode && !state.showCelebration) {
                        state.copy(elapsedSeconds = state.elapsedSeconds + 1)
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun stopReadingTimer() {
        readingTimerJob?.cancel()
        readingTimerJob = null
    }

    fun onReachedPassageEnd() {
        readerStateFlow.update { state ->
            if (!state.reachedEnd) state.copy(reachedEnd = true) else state
        }
    }

    fun saveScrollVerse(bookCode: String, chapter: Int, verse: Int) {
        val hasPrev = adjacentChapterRef(bookCode, chapter, -1) != null
        val hasNext = adjacentChapterRef(bookCode, chapter, +1) != null
        readerStateFlow.update { state ->
            val currentCh = state.chapters.firstOrNull {
                it.bookCode == bookCode && it.chapter == chapter
            }
            val updatedFallback = if (state.isGuidedTodayMode) {
                state.isUsingFallback
            } else {
                currentCh?.isFallbackTranslation ?: state.isUsingFallback
            }
            if (!state.isGuidedTodayMode &&
                (state.currentBookCode != bookCode || state.currentChapter != chapter || state.currentVerse != verse || state.isUsingFallback != updatedFallback)
            ) {
                state.copy(
                    currentBookCode = bookCode,
                    currentChapter = chapter,
                    currentVerse = verse,
                    hasPreviousChapter = hasPrev,
                    hasNextChapter = hasNext,
                    isUsingFallback = updatedFallback,
                )
            } else if (state.currentVerse != verse) {
                state.copy(currentVerse = verse)
            } else {
                state
            }
        }
        viewModelScope.launch {
            val trans = readerStateFlow.value.chapters
                .firstOrNull { it.bookCode == bookCode && it.chapter == chapter }
                ?.translationUsed
                ?: readerStateFlow.value.chapters.firstOrNull()?.translationUsed
                ?: prefs.getSettingsOnce().selectedTranslationId
            prefs.setLastReadPosition(trans, bookCode, chapter, verse)
        }
    }

    /**
     * Records a chapter finished in free reading locally (offline & signed-out friendly) so
     * chapters read, recent readings, daily streak, and consistency stay accurate for all users.
     */
    fun recordFreeChapterCompleted(
        translationId: String,
        bookCode: String,
        chapter: Int,
        lastVerse: Int = 1,
    ) {
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            val settings = prefs.getSettingsOnce()
            val eval = ReadingDayClock.evaluateWithTamperGuard(
                nowWallMs = nowMs,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                timeZone = TimeZone.getDefault(),
                resetHour = settings.resetHour,
                resetMinute = settings.resetMinute,
                lastAnchorWallMs = settings.lastAnchorWallMs,
                lastAnchorElapsedMs = settings.lastAnchorElapsedMs,
                maxLogicalDateSeenIso = settings.maxLogicalDateSeen,
            )
            val logicalIso = eval.logicalDate.toIsoString()
            val existingChapter = userDb.readChapterDao().getByChapter(bookCode, chapter)
            val alreadyCountedToday = existingChapter?.readDateIso == logicalIso

            val existingCount = existingChapter?.readCount ?: 0
            userDb.readChapterDao().upsert(
                ReadChapterEntity(
                    bookCode = bookCode,
                    chapter = chapter,
                    translationId = translationId,
                    lastReadVerse = maxOf(lastVerse, 1),
                    readDateIso = logicalIso,
                    readAtEpochMs = nowMs,
                    readCount = if (alreadyCountedToday) maxOf(existingCount, 1) else existingCount + 1,
                )
            )

            if (!alreadyCountedToday) {
                val existingDay = userDb.dailyCompletionDao().getByDate(logicalIso)
                val summary = ReadingPlanEngine.formatPassageSummary(
                    listOf(ChapterRef(bookCode, chapter)),
                    settings.uiLanguage,
                )
                userDb.dailyCompletionDao().upsert(
                    DailyCompletionEntity(
                        logicalDate = logicalIso,
                        planId = existingDay?.planId ?: settings.activePlanId,
                        chaptersCompleted = (existingDay?.chaptersCompleted ?: 0) + 1,
                        readingSeconds = existingDay?.readingSeconds ?: 0,
                        passageSummary = if (existingDay == null || existingDay.passageSummary.isBlank()) {
                            summary
                        } else {
                            existingDay.passageSummary
                        },
                        completedAtEpochMs = nowMs,
                    )
                )
                prefs.updateClockAnchor(nowMs, SystemClock.elapsedRealtime(), logicalIso)
            }
        }
    }

    fun completeTodayReading() {
        val reader = readerStateFlow.value
        if (!reader.canCompleteToday) return
        stopReadingTimer()

        viewModelScope.launch {
            val settings = prefs.getSettingsOnce()
            val eval = ReadingDayClock.evaluateWithTamperGuard(
                nowWallMs = System.currentTimeMillis(),
                nowElapsedMs = SystemClock.elapsedRealtime(),
                timeZone = TimeZone.getDefault(),
                resetHour = settings.resetHour,
                resetMinute = settings.resetMinute,
                lastAnchorWallMs = settings.lastAnchorWallMs,
                lastAnchorElapsedMs = settings.lastAnchorElapsedMs,
                maxLogicalDateSeenIso = settings.maxLogicalDateSeen,
            )
            val logicalIso = eval.logicalDate.toIsoString()
            val planType = ReadingPlanType.fromId(settings.activePlanId)
            val stateKey = ReadingPlanEngine.stateKey(planType, settings.customPlanBookCodes)
            val currentIdx = userDb.readingPlanDao().getByPlanId(stateKey)?.currentChapterIndex ?: 0
            val refs = ReadingPlanEngine.getTodaysChapters(
                plan = planType,
                currentIndex = currentIdx,
                dailyGoalChapters = settings.dailyGoalChapters,
                customBookCodes = settings.customPlanBookCodes,
            )
            val summary = ReadingPlanEngine.formatPassageSummary(refs, settings.uiLanguage)

            val nowMs = System.currentTimeMillis()
            val existingDay = userDb.dailyCompletionDao().getByDate(logicalIso)
            val guidedChaptersAdded = refs.count { ref ->
                userDb.readChapterDao().getByChapter(ref.bookCode, ref.chapter)?.readDateIso != logicalIso
            }
            userDb.dailyCompletionDao().upsert(
                DailyCompletionEntity(
                    logicalDate = logicalIso,
                    planId = planType.id,
                    chaptersCompleted = maxOf(
                        (existingDay?.chaptersCompleted ?: 0) + guidedChaptersAdded,
                        refs.size,
                    ),
                    readingSeconds = (existingDay?.readingSeconds ?: 0) + reader.elapsedSeconds,
                    passageSummary = summary,
                    completedAtEpochMs = nowMs,
                )
            )
            refs.forEach { ref ->
                val prev = userDb.readChapterDao().getByChapter(ref.bookCode, ref.chapter)
                val alreadyToday = prev?.readDateIso == logicalIso
                val prevCount = prev?.readCount ?: 0
                val usedTrans = reader.chapters
                    .firstOrNull { it.bookCode == ref.bookCode && it.chapter == ref.chapter }
                    ?.translationUsed
                    ?: settings.selectedTranslationId
                userDb.readChapterDao().upsert(
                    ReadChapterEntity(
                        bookCode = ref.bookCode,
                        chapter = ref.chapter,
                        translationId = usedTrans,
                        lastReadVerse = prev?.lastReadVerse ?: 1,
                        readDateIso = logicalIso,
                        readAtEpochMs = nowMs,
                        readCount = if (alreadyToday) maxOf(prevCount, 1) else prevCount + 1,
                    )
                )
            }
            val nextIdx = ReadingPlanEngine.advanceIndex(
                plan = planType,
                currentIndex = currentIdx,
                chaptersRead = refs.size,
                customBookCodes = settings.customPlanBookCodes,
            )
            userDb.readingPlanDao().upsert(
                ReadingPlanStateEntity(stateKey, nextIdx, nowMs)
            )
            prefs.updateClockAnchor(
                nowMs,
                SystemClock.elapsedRealtime(),
                logicalIso,
            )

            BlockingScheduler.evaluateAndSync(appContext)
            readerStateFlow.update { it.copy(showCelebration = true) }
        }
    }

    fun dismissCelebration() {
        readerStateFlow.update { it.copy(showCelebration = false, isGuidedTodayMode = false) }
    }

    fun searchScripture(query: String) {
        readerStateFlow.update { it.copy(searchQuery = query) }
        viewModelScope.launch {
            val transId = prefs.getSettingsOnce().selectedTranslationId
            val bundledResults = bibleDb.searchVerses(transId, query)
            val primaryResults = if (bundledResults.isNotEmpty()) {
                bundledResults
            } else {
                remoteCache.searchCachedChapters(transId, query)
            }
            readerStateFlow.update { it.copy(searchResults = primaryResults.take(80)) }
        }
    }

    fun openSearchResult(result: SearchResult) {
        viewModelScope.launch {
            val selectedId = prefs.getSettingsOnce().selectedTranslationId
            val selectedTrans = translationsFlow.value.firstOrNull { it.id == selectedId }
            val isOtBook = CanonicalBibleCatalog.byCode[result.bookCode]?.testament == "OT"
            if (result.translationId == selectedId ||
                (selectedTrans?.testamentCoverage == "NT" && isOtBook)
            ) {
                openChapter(result.bookCode, result.chapter, result.verse)
            } else {
                switchToTranslationAtVerse(result.translationId, result.bookCode, result.chapter, result.verse)
            }
        }
    }

    fun toggleBookmark(translationId: String, verse: BibleVerse) {
        viewModelScope.launch {
            val existing = userDb.bookmarkDao().getAllOnce().firstOrNull {
                it.translationId == translationId &&
                    it.bookCode == verse.bookCode &&
                    it.chapter == verse.chapter &&
                    it.verse == verse.verse
            }
            if (existing != null) {
                userDb.bookmarkDao().delete(translationId, verse.bookCode, verse.chapter, verse.verse)
            } else {
                userDb.bookmarkDao().upsert(
                    BookmarkEntity(
                        translationId = translationId,
                        bookCode = verse.bookCode,
                        chapter = verse.chapter,
                        verse = verse.verse,
                        verseLabel = verse.verseLabel,
                        snippet = verse.text.take(120),
                        createdAtEpochMs = System.currentTimeMillis(),
                        isFavorite = false,
                    )
                )
            }
        }
    }

    fun markFavoriteVerse(translationId: String, verse: BibleVerse) {
        viewModelScope.launch {
            val existing = userDb.bookmarkDao().getAllOnce().firstOrNull {
                it.translationId == translationId &&
                    it.bookCode == verse.bookCode &&
                    it.chapter == verse.chapter &&
                    it.verse == verse.verse
            }
            userDb.bookmarkDao().upsert(
                BookmarkEntity(
                    translationId = translationId,
                    bookCode = verse.bookCode,
                    chapter = verse.chapter,
                    verse = verse.verse,
                    verseLabel = verse.verseLabel,
                    snippet = verse.text.take(120),
                    createdAtEpochMs = existing?.createdAtEpochMs ?: System.currentTimeMillis(),
                    isFavorite = true,
                )
            )
        }
    }

    fun loadCrossTranslationVerse(bookCode: String, chapter: Int, verse: Int) {
        readerStateFlow.update { it.copy(isLoadingComparisons = true, crossTranslationResults = emptyList()) }
        viewModelScope.launch {
            val activeId = prefs.getSettingsOnce().selectedTranslationId
            val items = translationsFlow.value.map { info ->
                val verses = if (info.id == activeId) {
                    bibleDb.getChapterVerses(info.id, bookCode, chapter).takeIf { it.isNotEmpty() }
                        ?: remoteCache.loadChapter(info.id, bookCode, chapter)
                } else {
                    loadTwoBibleChapterWithCache(info, bookCode, chapter).first.takeIf { it.isNotEmpty() }
                }
                val match = verses?.firstOrNull { it.verse == verse }
                    ?: verses?.firstOrNull { v ->
                        val parts = v.verseLabel.split("-")
                        if (parts.size == 2) {
                            val start = parts[0].filter { ch -> ch.isDigit() }.toIntOrNull()
                            val end = parts[1].filter { ch -> ch.isDigit() }.toIntOrNull()
                            start != null && end != null && verse in start..end
                        } else {
                            false
                        }
                    }
                CrossTranslationVerse(translation = info, verse = match)
            }
            readerStateFlow.update {
                it.copy(
                    crossTranslationResults = items,
                    isLoadingComparisons = false,
                )
            }
        }
    }

    fun postStatusMessage(message: String) {
        statusMessageFlow.value = message
    }

    fun setHighlight(translationId: String, verse: BibleVerse, colorIndex: Int?) {
        viewModelScope.launch {
            if (colorIndex == null) {
                userDb.highlightDao().delete(translationId, verse.bookCode, verse.chapter, verse.verse)
            } else {
                userDb.highlightDao().upsert(
                    HighlightEntity(
                        translationId = translationId,
                        bookCode = verse.bookCode,
                        chapter = verse.chapter,
                        verse = verse.verse,
                        colorIndex = colorIndex.coerceIn(0, 3),
                        createdAtEpochMs = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    fun setReaderTheme(theme: ReaderTheme) {
        viewModelScope.launch { prefs.setReaderTheme(theme) }
    }

    fun setReaderMode(mode: ReaderMode) {
        if (mode == ReaderMode.LIST) {
            readerStateFlow.update { cur ->
                if (!cur.isGuidedTodayMode && cur.chapters.size > 1) {
                    val single = cur.chapters.firstOrNull {
                        it.bookCode == cur.currentBookCode && it.chapter == cur.currentChapter
                    }
                    if (single != null) cur.copy(chapters = listOf(single)) else cur
                } else {
                    cur
                }
            }
        }
        viewModelScope.launch { prefs.setReaderMode(mode) }
    }

    fun setReaderFontSize(sp: Float) {
        viewModelScope.launch { prefs.setReaderFontSize(sp) }
    }

    fun setReaderFontStyle(styleKey: String) {
        viewModelScope.launch { prefs.setReaderFontStyle(styleKey) }
    }

    fun pauseBlockingForOneHour() {
        viewModelScope.launch {
            prefs.setPauseUntil(System.currentTimeMillis() + 60 * 60 * 1000L)
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    fun resumeBlockingNow() {
        viewModelScope.launch {
            prefs.setPauseUntil(0L)
            BlockingScheduler.evaluateAndSync(appContext)
        }
    }

    fun exportDataToUri(uri: Uri) {
        viewModelScope.launch {
            val json = DataExportManager.buildExportJson(prefs.getSettingsOnce(), userDb)
            val result = DataExportManager.writeToUri(appContext, uri, json)
            statusMessageFlow.value = if (result.isSuccess) {
                "Data exported successfully"
            } else {
                "Export failed: ${result.exceptionOrNull()?.message}"
            }
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            stopReadingTimer()
            userDb.dailyCompletionDao().deleteAll()
            userDb.readChapterDao().deleteAll()
            userDb.readingPlanDao().deleteAll()
            userDb.bookmarkDao().deleteAll()
            userDb.highlightDao().deleteAll()
            userDb.blockedAppDao().deleteAll()
            prefs.resetAllPreferences()
            refreshInstalledApps()
            BlockingScheduler.evaluateAndSync(appContext)
            statusMessageFlow.value = "All data reset"
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    internal fun setVerseStudyGatewayForTesting(gateway: VerseStudyGateway) {
        verseStudyGatewayOverride = gateway
    }

    private fun logicalDateIsoFor(settings: UserSettings): String =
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

    fun openVerseStudy(translationId: String, verse: BibleVerse) {
        verseStudyJob?.cancel()
        viewModelScope.launch {
            val transInfo = translationsFlow.value.firstOrNull { it.id == translationId }
            val lang = transInfo?.language ?: if (translationId.startsWith("amh")) "am" else "en"
            val bookName = CanonicalBibleCatalog.localizedBookName(verse.bookCode, lang)
            val loadedChapterVerses = readerStateFlow.value.chapters
                .firstOrNull { it.bookCode == verse.bookCode && it.chapter == verse.chapter }
                ?.verses
                ?: bibleDb.getChapterVerses(translationId, verse.bookCode, verse.chapter).takeIf { it.isNotEmpty() }
                ?: remoteCache.loadChapter(translationId, verse.bookCode, verse.chapter).orEmpty()
            val excerpt = VerseStudyPromptBuilder.buildChapterExcerpt(loadedChapterVerses, verse.verse)
            val studyCtx = VerseStudyContext(
                translationId = translationId,
                translationName = transInfo?.name ?: translationId,
                language = lang,
                bookCode = verse.bookCode,
                bookName = bookName,
                chapter = verse.chapter,
                verse = verse,
                chapterExcerpt = excerpt,
            )
            val settings = prefs.getSettingsOnce()
            val todayIso = logicalDateIsoFor(settings)
            val usedToday = AiUsageQuota.usedCountForDate(
                storedDate = settings.aiUsageDate,
                storedCount = settings.aiUsageCount,
                todayIso = todayIso,
            )
            verseStudyFlow.value = VerseStudyUiState(
                isOpen = true,
                context = studyCtx,
                messages = emptyList(),
                isLoading = false,
                streamingText = "",
                errorMessage = null,
                dailyUsedCount = usedToday,
                dailyLimit = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
            )
            if (usedToday < AiUsageQuota.DAILY_AI_MESSAGE_LIMIT) {
                sendVerseStudyMessage(VerseStudyPromptBuilder.buildOverviewPrompt(studyCtx))
            }
        }
    }

    fun sendVerseStudyMessage(rawInput: String) {
        val text = rawInput.trim()
        val current = verseStudyFlow.value
        val studyCtx = current.context ?: return
        if (text.isEmpty() || current.isLoading || current.streamingText.isNotEmpty()) return

        verseStudyJob?.cancel()
        verseStudyJob = viewModelScope.launch {
            val settings = prefs.getSettingsOnce()
            val todayIso = logicalDateIsoFor(settings)
            val usedToday = AiUsageQuota.usedCountForDate(
                storedDate = settings.aiUsageDate,
                storedCount = settings.aiUsageCount,
                todayIso = todayIso,
            )
            if (usedToday >= AiUsageQuota.DAILY_AI_MESSAGE_LIMIT) {
                verseStudyFlow.update { state ->
                    state.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = null,
                        dailyUsedCount = usedToday,
                        dailyLimit = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
                    )
                }
                return@launch
            }

            val priorHistory = verseStudyFlow.value.messages
            val userMsg = VerseStudyMessage(
                id = ++verseStudyMessageCounter,
                role = StudyRole.USER,
                text = text,
            )
            verseStudyFlow.update {
                it.copy(
                    messages = priorHistory + userMsg,
                    isLoading = true,
                    streamingText = "",
                    errorMessage = null,
                    dailyUsedCount = usedToday,
                    dailyLimit = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
                )
            }

            if (verseStudyGatewayOverride == null && !isNetworkAvailable(appContext)) {
                verseStudyFlow.update { state ->
                    state.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = appContext.getString(R.string.ai_offline_error),
                    )
                }
                return@launch
            }

            try {
                activeStudyGateway().streamReply(studyCtx, priorHistory, text).collect { event ->
                    when (event) {
                        is StudyStreamEvent.Chunk -> {
                            verseStudyFlow.update { state ->
                                state.copy(
                                    isLoading = false,
                                    streamingText = event.accumulatedText,
                                )
                            }
                        }
                        is StudyStreamEvent.Complete -> {
                            val updatedCount = prefs.recordAiMessageSent(todayIso)
                            val replyMsg = VerseStudyMessage(
                                id = ++verseStudyMessageCounter,
                                role = StudyRole.MODEL,
                                text = event.fullText,
                            )
                            verseStudyFlow.update { state ->
                                state.copy(
                                    messages = state.messages + replyMsg,
                                    isLoading = false,
                                    streamingText = "",
                                    errorMessage = null,
                                    dailyUsedCount = updatedCount,
                                )
                            }
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("TikBibleViewModel", "Verse study timed out", e)
                verseStudyFlow.update { state ->
                    state.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = "Study request timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TikBibleViewModel", "Verse study failed", e)
                verseStudyFlow.update { state ->
                    state.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = e.localizedMessage ?: "Unable to get an explanation from Gemini right now.",
                    )
                }
            }
        }
    }

    fun retryLastVerseStudyMessage() {
        val current = verseStudyFlow.value
        val studyCtx = current.context ?: return
        val lastUser = current.messages.lastOrNull { it.role == StudyRole.USER }
        if (lastUser == null) {
            sendVerseStudyMessage(VerseStudyPromptBuilder.buildOverviewPrompt(studyCtx))
            return
        }
        val historyWithoutFailed = current.messages.dropLast(1)
        verseStudyFlow.update {
            it.copy(messages = historyWithoutFailed, errorMessage = null)
        }
        sendVerseStudyMessage(lastUser.text)
    }

    fun closeVerseStudy() {
        verseStudyJob?.cancel()
        verseStudyJob = null
        verseStudyFlow.value = VerseStudyUiState(isOpen = false)
    }

    override fun onCleared() {
        stopReadingTimer()
        verseStudyJob?.cancel()
        super.onCleared()
    }

    private fun isNetworkAvailable(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching true
        val activeNetwork = cm.activeNetwork ?: return@runCatching false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}
