package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ArticleEntity
import com.example.data.local.CustomSourceEntity
import com.example.data.local.NabdhDatabase
import com.example.data.local.SourceFeedType
import com.example.data.preferences.NewsLanguage
import com.example.data.preferences.SecurePreferencesRepository
import com.example.data.remote.ArabicArticle
import com.example.data.remote.ChatHistoryTurn
import com.example.data.remote.GeminiModelSettings
import com.example.data.repository.CachedBriefing
import com.example.data.repository.NewsRepository
import com.example.data.repository.StoryDeduplicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class MainTab {
    DISCOVER,
    BRIEFING,
    ASSISTANT,
    INTERESTS
}

/** State of the in-app Arabic reader opened by «قراءة الخبر». */
/** State of the «ملخص كامل» screen. */
sealed interface FullSummaryState {
    data object Loading : FullSummaryState
    data class Ready(val summary: com.example.data.remote.FullArticleSummary) : FullSummaryState
    data class Failed(val message: String) : FullSummaryState
}

sealed interface ReaderContentState {
    data object Loading : ReaderContentState
    data class Ready(val content: ArabicArticle) : ReaderContentState
    data class Failed(val message: String) : ReaderContentState
}

/** Home feed top switcher: «اكتشف» (everything) | «المواقع المضافة» (user-added sources only). */
enum class FeedMode { DISCOVER, SOURCES }

sealed interface BriefingUiState {
    data object Idle : BriefingUiState
    data object Loading : BriefingUiState
    data class Ready(val briefing: CachedBriefing) : BriefingUiState
    data class Error(val message: String, val previous: CachedBriefing? = null) : BriefingUiState
}

sealed interface KeyStatusUi {
    data object Idle : KeyStatusUi
    data object Working : KeyStatusUi
    data class Success(val message: String) : KeyStatusUi
    data class Error(val message: String) : KeyStatusUi
}

/** Outcome of "اختبار الموقع" for one custom source. */
data class SourceTestUi(
    val success: Boolean,
    val message: String
)

data class ChatMessageUi(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class NabdhUiState(
    val currentTab: MainTab = MainTab.DISCOVER,
    val articles: List<ArticleEntity> = emptyList(),
    val selectedTopicFilter: String? = null,
    val unreadOnly: Boolean = false,
    val isRefreshing: Boolean = false,
    val summarizingArticleIds: Set<String> = emptySet(),
    /** Same story from other sources, keyed by the id of the card shown in the feed. */
    val otherSourcesByArticleId: Map<String, List<ArticleEntity>> = emptyMap(),
    val feedMode: FeedMode = FeedMode.DISCOVER,
    val feedError: String? = null,
    val briefingState: BriefingUiState = BriefingUiState.Idle,
    val chatMessages: List<ChatMessageUi> = emptyList(),
    val focusedArticle: ArticleEntity? = null,
    val isAssistantTyping: Boolean = false,
    val assistantError: String? = null,
    val favoriteTopics: List<String> = emptyList(),
    val mutedKeywords: List<String> = emptyList(),
    val preferredLanguage: NewsLanguage = NewsLanguage.BOTH,
    val hasApiKey: Boolean = false,
    val maskedApiKey: String? = null,
    val totalCachedArticles: Int = 0,
    val keyStatus: KeyStatusUi = KeyStatusUi.Idle,
    val readerArticle: ArticleEntity? = null,
    val customSources: List<CustomSourceEntity> = emptyList(),
    val sourceStatus: KeyStatusUi = KeyStatusUi.Idle,
    val testingSourceIds: Set<Long> = emptySet(),
    val sourceTestResults: Map<Long, SourceTestUi> = emptyMap(),
    val geminiModelSettings: GeminiModelSettings = GeminiModelSettings()
) {
    /** Names of enabled custom sources: shown as filter chips next to the topics. */
    val enabledSourceNames: List<String>
        get() = customSources.filter { it.isEnabled }.map { it.name }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = NabdhDatabase.getInstance(application)
    private val preferences = SecurePreferencesRepository(application)
    private val repository = NewsRepository(
        articleDao = database.articleDao(),
        preferences = preferences,
        customSourceDao = database.customSourceDao()
    )

    private val _currentTab = MutableStateFlow(MainTab.DISCOVER)
    private val _selectedTopicFilter = MutableStateFlow<String?>(null)
    private val _feedMode = MutableStateFlow(FeedMode.DISCOVER)
    private val _unreadOnly = MutableStateFlow(false)
    private val _isRefreshing = MutableStateFlow(false)

    /** Share of sources fetched during a refresh (0..1), null when idle. */
    private val _refreshProgress = MutableStateFlow<Float?>(null)
    val refreshProgress: StateFlow<Float?> = _refreshProgress.asStateFlow()
    private val _summarizingIds = MutableStateFlow<Set<String>>(emptySet())
    private val _feedError = MutableStateFlow<String?>(null)

    private val _isBriefingLoading = MutableStateFlow(false)
    private val _briefingError = MutableStateFlow<String?>(null)

    private val _chatMessages = MutableStateFlow<List<ChatMessageUi>>(
        listOf(
            ChatMessageUi(
                id = "welcome",
                isUser = false,
                text = "أهلاً بك في «حديث الساعة». أنا على اطلاع دائم بجميع أخبار اليوم الملتقطة في خلاصتك. اسألني عن أي خبر أو اطلب تحليلاً لأي موضوع!"
            )
        )
    )
    private val _focusedArticle = MutableStateFlow<ArticleEntity?>(null)
    private val _isAssistantTyping = MutableStateFlow(false)
    private val _assistantError = MutableStateFlow<String?>(null)
    private val _keyStatus = MutableStateFlow<KeyStatusUi>(KeyStatusUi.Idle)
    private val _readerArticle = MutableStateFlow<ArticleEntity?>(null)
    private val _readerContent = MutableStateFlow<ReaderContentState>(ReaderContentState.Loading)
    val readerContent: StateFlow<ReaderContentState> = _readerContent.asStateFlow()
    private var readerJob: Job? = null

    private val _summaryArticle = MutableStateFlow<ArticleEntity?>(null)
    val summaryArticle: StateFlow<ArticleEntity?> = _summaryArticle.asStateFlow()
    private val _fullSummary = MutableStateFlow<FullSummaryState>(FullSummaryState.Loading)
    val fullSummary: StateFlow<FullSummaryState> = _fullSummary.asStateFlow()
    private var summaryJob: Job? = null
    private val _sourceStatus = MutableStateFlow<KeyStatusUi>(KeyStatusUi.Idle)
    private val _testingSourceIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _sourceTestResults = MutableStateFlow<Map<Long, SourceTestUi>>(emptyMap())

    private val sourcesUiFlow = combine(
        repository.customSources,
        _sourceStatus,
        _testingSourceIds,
        _sourceTestResults
    ) { sources, status, testing, results ->
        SourcesSlice(sources, status, testing, results)
    }

    private val feedUiFlow = combine(
        combine(repository.filteredArticles, repository.customSources) { articles, sources ->
            articles to sources.filter { it.isEnabled }.map { it.name.trim().lowercase() }.toSet()
        },
        combine(_selectedTopicFilter, _feedMode) { topic, mode -> topic to mode },
        _unreadOnly,
        _isRefreshing,
        _summarizingIds
    ) { (articles, enabledSources), (topicFilter, feedMode), unreadOnly, isRefreshing, summarizingIds ->
        val filtered = articles.filter { article ->
            // «المواقع المضافة»: only articles fetched from the user's added & enabled sources
            // (their topic is the source name), never the general topic/headline feeds.
            val modeOk = feedMode == FeedMode.DISCOVER || article.topic.trim().lowercase() in enabledSources
            val topicOk = topicFilter == null || article.topic.equals(topicFilter, ignoreCase = true)
            val unreadOk = !unreadOnly || !article.isRead
            modeOk && topicOk && unreadOk
        }
        // One card per story: duplicates from other sources become badges on that card.
        val stories = StoryDeduplicator.group(filtered)
        FeedSlice(
            articles = stories.map { it.primary },
            otherSources = stories.filter { it.otherSources.isNotEmpty() }
                .associate { it.primary.id to it.otherSources },
            topicFilter = topicFilter,
            feedMode = feedMode,
            unreadOnly = unreadOnly,
            isRefreshing = isRefreshing,
            summarizingIds = summarizingIds
        )
    }.flowOn(Dispatchers.Default)

    private val prefsFlow = combine(
        combine(repository.favoriteTopics, sourcesUiFlow) { topics, sources -> topics to sources },
        repository.mutedKeywords,
        repository.preferredLanguage,
        combine(repository.hasApiKey, repository.geminiModelSettings) { hasKey, model -> hasKey to model },
        repository.maskedApiKey
    ) { (topics, sources), muted, lang, (hasKey, modelSettings), masked ->
        PrefsSlice(topics, muted, lang, hasKey, masked, sources, modelSettings)
    }

    private val briefingUiFlow = combine(
        repository.latestBriefing,
        _isBriefingLoading,
        _briefingError
    ) { cached, loading, error ->
        when {
            loading -> BriefingUiState.Loading
            error != null -> BriefingUiState.Error(error, cached)
            cached != null -> BriefingUiState.Ready(cached)
            else -> BriefingUiState.Idle
        }
    }

    private val assistantUiFlow = combine(
        _chatMessages,
        _focusedArticle,
        _isAssistantTyping,
        _assistantError
    ) { msgs, focused, typing, error ->
        AssistantSlice(msgs, focused, typing, error)
    }

    private val metaUiFlow = combine(
        _currentTab,
        _feedError,
        repository.articleCount,
        _keyStatus,
        _readerArticle
    ) { tab, feedErr, count, keyStatus, reader ->
        MetaSlice(tab, feedErr, count, keyStatus, reader)
    }

    val uiState: StateFlow<NabdhUiState> = combine(
        feedUiFlow,
        prefsFlow,
        briefingUiFlow,
        assistantUiFlow,
        metaUiFlow
    ) { feed, prefs, briefing, assistant, meta ->
        NabdhUiState(
            currentTab = meta.tab,
            articles = feed.articles,
            selectedTopicFilter = feed.topicFilter,
            unreadOnly = feed.unreadOnly,
            isRefreshing = feed.isRefreshing,
            summarizingArticleIds = feed.summarizingIds,
            otherSourcesByArticleId = feed.otherSources,
            feedMode = feed.feedMode,
            feedError = meta.feedError,
            briefingState = briefing,
            chatMessages = assistant.messages,
            focusedArticle = assistant.focusedArticle,
            isAssistantTyping = assistant.isTyping,
            assistantError = assistant.error,
            favoriteTopics = prefs.topics,
            mutedKeywords = prefs.muted,
            preferredLanguage = prefs.lang,
            hasApiKey = prefs.hasKey,
            maskedApiKey = prefs.maskedKey,
            totalCachedArticles = meta.articleCount,
            keyStatus = meta.keyStatus,
            readerArticle = meta.readerArticle,
            customSources = prefs.sources.sources,
            sourceStatus = prefs.sources.status,
            testingSourceIds = prefs.sources.testingIds,
            sourceTestResults = prefs.sources.testResults,
            geminiModelSettings = prefs.modelSettings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NabdhUiState()
    )

    /** Ids already sent for translation / summarizing, so a failure doesn't loop. */
    private val arabicTitleAttempted = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val arabicSummaryAttempted = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    init {
        viewModelScope.launch { repository.migrateGeminiModelPreference() }
        refreshFeed()
        keepVisibleFeedArabic()
    }

    /**
     * Whatever the user is looking at (either tab, any chip) gets Arabic headlines and
     * «ملخص ذكي» summaries automatically, a short while after the list settles.
     */
    private fun keepVisibleFeedArabic() {
        viewModelScope.launch {
            uiState
                .map { state -> if (state.hasApiKey) state.articles.take(VISIBLE_ARABIC_WINDOW) else emptyList() }
                .distinctUntilChanged()
                // Process the latest list after each pass; never cancel a pass midway (a saved
                // translation re-emits the feed, which must not abort the summaries in flight).
                .conflate()
                .collect { visible ->
                    if (visible.isEmpty()) return@collect
                    delay(700)
                    val titles = visible.filter {
                        it.titleAr.isNullOrBlank() && it.language != "ar" && arabicTitleAttempted.add(it.id)
                    }
                    val summaries = visible.take(SUMMARY_WINDOW).filter {
                        !it.hasAiSummary && it.id !in _summarizingIds.value && arabicSummaryAttempted.add(it.id)
                    }.take(6)
                    if (titles.isEmpty() && summaries.isEmpty()) return@collect
                    _summarizingIds.update { it + summaries.map { a -> a.id } }
                    try {
                        repository.ensureArabicFor(titles, summarizeLimit = 0)
                        repository.ensureArabicFor(summaries, summarizeLimit = summaries.size)
                    } finally {
                        _summarizingIds.update { it - summaries.map { a -> a.id }.toSet() }
                    }
                }
        }
    }

    fun selectTab(tab: MainTab) {
        _currentTab.value = tab
    }

    fun selectTopicFilter(topic: String?) {
        _selectedTopicFilter.value = topic
    }

    fun selectFeedMode(mode: FeedMode) {
        if (_feedMode.value == mode) return
        _feedMode.value = mode
        // Chips differ per tab (topics vs. added sites), so start from «الكل».
        _selectedTopicFilter.value = null
    }

    fun toggleUnreadOnly() {
        _unreadOnly.update { !it }
    }

    fun dismissFeedError() {
        _feedError.value = null
    }

    fun refreshFeed() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            _feedError.value = null
            try {
                // Each source's articles land in Room as soon as it answers, so the list fills in
                // progressively; Arabic titles and summaries follow for the visible cards only.
                val result = repository.refreshNews { done, total ->
                    _refreshProgress.value = if (total == 0) null else done.toFloat() / total
                }
                if (result.isFailure) {
                    _feedError.value = "تعذر تحديث الأخبار الآن. تحقق من الاتصال بالإنترنت."
                }
            } finally {
                _isRefreshing.value = false
                _refreshProgress.value = null
            }
        }
    }

    fun summarizeArticle(article: ArticleEntity) {
        if (_summarizingIds.value.contains(article.id)) return
        viewModelScope.launch {
            _summarizingIds.update { it + article.id }
            val result = repository.summarizeSingleArticle(article)
            if (result.isFailure) {
                _feedError.value = result.exceptionOrNull()?.message
            }
            _summarizingIds.update { it - article.id }
        }
    }

    fun openArticleReader(article: ArticleEntity) {
        _readerArticle.value = article
        loadReaderContent(article.id, forceRefresh = false)
        // Reading a story marks its merged copies from other sources as read too.
        val sameStory = uiState.value.otherSourcesByArticleId[article.id].orEmpty()
        viewModelScope.launch {
            repository.markAsRead(article.id)
            sameStory.forEach { repository.markAsRead(it.id) }
        }
    }

    fun retryArticleReader() {
        val article = _readerArticle.value ?: return
        loadReaderContent(article.id, forceRefresh = true)
    }

    private fun loadReaderContent(articleId: String, forceRefresh: Boolean) {
        readerJob?.cancel()
        _readerContent.value = ReaderContentState.Loading
        readerJob = viewModelScope.launch {
            val result = repository.loadArabicReader(articleId, forceRefresh)
            if (_readerArticle.value?.id != articleId) return@launch
            _readerContent.value = result.fold(
                onSuccess = { ReaderContentState.Ready(it) },
                onFailure = { ReaderContentState.Failed(it.message ?: "تعذر تحميل الخبر.") }
            )
        }
    }

    fun openFullSummary(article: ArticleEntity) {
        _summaryArticle.value = article
        loadFullSummary(article.id, forceRefresh = false)
        viewModelScope.launch { repository.markAsRead(article.id) }
    }

    fun retryFullSummary() {
        val article = _summaryArticle.value ?: return
        loadFullSummary(article.id, forceRefresh = true)
    }

    private fun loadFullSummary(articleId: String, forceRefresh: Boolean) {
        summaryJob?.cancel()
        _fullSummary.value = FullSummaryState.Loading
        summaryJob = viewModelScope.launch {
            val result = repository.loadFullSummary(articleId, forceRefresh)
            if (_summaryArticle.value?.id != articleId) return@launch
            _fullSummary.value = result.fold(
                onSuccess = { FullSummaryState.Ready(it) },
                onFailure = { FullSummaryState.Failed(it.message ?: "تعذر إنشاء الملخص.") }
            )
        }
    }

    fun closeFullSummary() {
        summaryJob?.cancel()
        _summaryArticle.value = null
        _fullSummary.value = FullSummaryState.Loading
    }

    /** From the summary screen to the full in-app reader of the same story. */
    fun readFromSummary(article: ArticleEntity) {
        closeFullSummary()
        openArticleReader(article)
    }

    fun closeArticleReader() {
        readerJob?.cancel()
        _readerArticle.value = null
        _readerContent.value = ReaderContentState.Loading
    }

    fun askAiAboutArticle(article: ArticleEntity) {
        _focusedArticle.value = article
        _assistantError.value = null
        _chatMessages.update { current ->
            val contextNotice = ChatMessageUi(
                id = "ctx_${article.id}_${System.currentTimeMillis()}",
                isUser = false,
                text = "تم تحميل سياق الخبر: «${article.displayTitle}» (${article.source}). اسألني أي سؤال عنه أو اختر أحد الاقتراحات أدناه!"
            )
            current + contextNotice
        }
        _currentTab.value = MainTab.ASSISTANT
    }

    fun clearFocusedArticle() {
        _focusedArticle.value = null
    }

    fun generateDailyBriefing() {
        if (_isBriefingLoading.value) return
        viewModelScope.launch {
            _isBriefingLoading.value = true
            _briefingError.value = null
            val result = repository.generateDailyBriefing()
            if (result.isFailure) {
                _briefingError.value = result.exceptionOrNull()?.message ?: "تعذر توليد ملخص اليوم."
            }
            _isBriefingLoading.value = false
        }
    }

    fun sendChatMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _isAssistantTyping.value) return

        val userTurn = ChatMessageUi(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = text
        )
        val historyTurns = _chatMessages.value
            .filter { it.id != "welcome" && !it.id.startsWith("ctx_") }
            .map { ChatHistoryTurn(role = if (it.isUser) "user" else "model", text = it.text) }

        _chatMessages.update { it + userTurn }
        _isAssistantTyping.value = true
        _assistantError.value = null

        viewModelScope.launch {
            val result = repository.sendAssistantMessage(
                userMessage = text,
                history = historyTurns,
                focusedArticle = _focusedArticle.value
            )
            if (result.isSuccess) {
                val reply = result.getOrThrow()
                _chatMessages.update {
                    it + ChatMessageUi(
                        id = "m_${System.currentTimeMillis()}",
                        isUser = false,
                        text = reply
                    )
                }
            } else {
                _assistantError.value = result.exceptionOrNull()?.message ?: "حدث خطأ أثناء الاتصال بالمساعد."
            }
            _isAssistantTyping.value = false
        }
    }

    fun clearChat() {
        _focusedArticle.value = null
        _assistantError.value = null
        _chatMessages.value = listOf(
            ChatMessageUi(
                id = "welcome_${System.currentTimeMillis()}",
                isUser = false,
                text = "تم بدء محادثة جديدة. كيف يمكنني مساعدتك في أخبار اليوم؟"
            )
        )
    }

    fun addTopic(topic: String) {
        viewModelScope.launch {
            repository.addTopic(topic)
            refreshFeed()
        }
    }

    fun removeTopic(topic: String) {
        viewModelScope.launch {
            if (_selectedTopicFilter.value.equals(topic, ignoreCase = true)) {
                _selectedTopicFilter.value = null
            }
            repository.removeTopic(topic)
        }
    }

    fun addMutedKeyword(keyword: String) {
        viewModelScope.launch {
            repository.addMutedKeyword(keyword)
        }
    }

    fun removeMutedKeyword(keyword: String) {
        viewModelScope.launch {
            repository.removeMutedKeyword(keyword)
        }
    }

    fun setPreferredLanguage(language: NewsLanguage) {
        viewModelScope.launch {
            repository.setPreferredLanguage(language)
            refreshFeed()
        }
    }

    fun saveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            _keyStatus.value = KeyStatusUi.Error("الرجاء إدخال مفتاح Gemini API أولاً.")
            return
        }
        viewModelScope.launch {
            _keyStatus.value = KeyStatusUi.Working
            repository.saveGeminiApiKey(clean)
            _keyStatus.value = KeyStatusUi.Success("تم حفظ المفتاح مشفراً بأمان. جاري تلخيص الأخبار...")
            refreshFeed()
        }
    }

    fun verifyAndSaveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            _keyStatus.value = KeyStatusUi.Error("أدخل المفتاح لاختباره.")
            return
        }
        viewModelScope.launch {
            _keyStatus.value = KeyStatusUi.Working
            val res = repository.verifyGeminiApiKey(clean)
            if (res.isSuccess) {
                repository.saveGeminiApiKey(clean)
                _keyStatus.value = KeyStatusUi.Success("المفتاح صالح وتم حفظه مشفراً بنجاح!")
                refreshFeed()
            } else {
                _keyStatus.value = KeyStatusUi.Error(res.exceptionOrNull()?.message ?: "فشل التحقق من المفتاح.")
            }
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            repository.clearGeminiApiKey()
            _keyStatus.value = KeyStatusUi.Success("تم حذف المفتاح من الجهاز.")
        }
    }

    fun setGeminiModel(model: String) {
        viewModelScope.launch { repository.setGeminiModel(model) }
    }

    fun setGeminiAutoFallback(enabled: Boolean) {
        viewModelScope.launch { repository.setGeminiAutoFallback(enabled) }
    }

    fun resetKeyStatus() {
        _keyStatus.value = KeyStatusUi.Idle
    }

    fun addCustomSource(name: String, url: String) {
        if (url.isBlank()) {
            _sourceStatus.value = KeyStatusUi.Error("أدخل رابط الموقع أو خلاصة RSS أولاً.")
            return
        }
        if (_sourceStatus.value is KeyStatusUi.Working) return
        viewModelScope.launch {
            _sourceStatus.value = KeyStatusUi.Working
            val result = repository.addCustomSource(name, url)
            _sourceStatus.value = result.fold(
                onSuccess = { source ->
                    val how = when (source.type) {
                        SourceFeedType.RSS -> "خلاصة RSS"
                        SourceFeedType.ATOM -> "خلاصة Atom"
                        SourceFeedType.WEBSITE -> "أخبار Google عن الموقع (لا توجد خلاصة مباشرة)"
                    }
                    KeyStatusUi.Success("تمت إضافة «${source.name}» عبر $how.")
                },
                onFailure = { KeyStatusUi.Error(it.message ?: "تعذرت إضافة الموقع.") }
            )
        }
    }

    fun setCustomSourceEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.setCustomSourceEnabled(id, enabled)
            if (enabled) refreshFeed()
            if (!enabled && _selectedTopicFilter.value != null &&
                repository.customSources.first().any { it.id == id && it.name.equals(_selectedTopicFilter.value, ignoreCase = true) }
            ) {
                _selectedTopicFilter.value = null
            }
        }
    }

    fun deleteCustomSource(source: CustomSourceEntity) {
        viewModelScope.launch {
            if (_selectedTopicFilter.value.equals(source.name, ignoreCase = true)) {
                _selectedTopicFilter.value = null
            }
            repository.deleteCustomSource(source.id)
            _sourceTestResults.update { it - source.id }
        }
    }

    fun testCustomSource(id: Long) {
        if (id in _testingSourceIds.value) return
        viewModelScope.launch {
            _testingSourceIds.update { it + id }
            val result = repository.testCustomSource(id)
            val test = result.fold(
                onSuccess = { articles ->
                    if (articles.isEmpty()) {
                        SourceTestUi(false, "لم يُرجع الموقع أي أخبار حالياً (أو لا توجد أخبار باللغة المختارة).")
                    } else {
                        SourceTestUi(true, "✓ ${articles.size} خبراً — أحدثها: «${articles.first().title.take(70)}»")
                    }
                },
                onFailure = { SourceTestUi(false, it.message ?: "فشل اختبار الموقع.") }
            )
            _sourceTestResults.update { it + (id to test) }
            _testingSourceIds.update { it - id }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
            refreshFeed()
        }
    }

    private data class FeedSlice(
        val articles: List<ArticleEntity>,
        val otherSources: Map<String, List<ArticleEntity>>,
        val topicFilter: String?,
        val feedMode: FeedMode,
        val unreadOnly: Boolean,
        val isRefreshing: Boolean,
        val summarizingIds: Set<String>
    )

    private data class PrefsSlice(
        val topics: List<String>,
        val muted: List<String>,
        val lang: NewsLanguage,
        val hasKey: Boolean,
        val maskedKey: String?,
        val sources: SourcesSlice,
        val modelSettings: GeminiModelSettings
    )

    private data class SourcesSlice(
        val sources: List<CustomSourceEntity>,
        val status: KeyStatusUi,
        val testingIds: Set<Long>,
        val testResults: Map<Long, SourceTestUi>
    )

    private data class AssistantSlice(
        val messages: List<ChatMessageUi>,
        val focusedArticle: ArticleEntity?,
        val isTyping: Boolean,
        val error: String?
    )

    private data class MetaSlice(
        val tab: MainTab,
        val feedError: String?,
        val articleCount: Int,
        val keyStatus: KeyStatusUi,
        val readerArticle: ArticleEntity?
    )

    private companion object {
        const val VISIBLE_ARABIC_WINDOW = 40
        const val SUMMARY_WINDOW = 12
    }
}
