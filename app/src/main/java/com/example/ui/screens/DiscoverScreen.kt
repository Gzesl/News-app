package com.example.ui.screens

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import com.example.data.local.CustomSourceEntity
import com.example.data.remote.GoogleNewsRssParser
import com.example.ui.FeedMode
import com.example.ui.components.CustomSourcesCard
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ArticleEntity
import com.example.ui.NabdhUiState
import com.example.ui.theme.OnAmber
import com.example.ui.theme.AiEmerald
import com.example.ui.theme.AiEmeraldContainer
import com.example.ui.theme.AiSparkleContainer
import com.example.ui.theme.AiSparkleViolet
import com.example.ui.theme.InkBackground
import com.example.ui.theme.Amber
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.Hairline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlatePill
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.ArabicTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    uiState: NabdhUiState,
    onRefresh: () -> Unit,
    onSelectTopic: (String?) -> Unit,
    onToggleUnreadOnly: () -> Unit,
    onReadArticle: (ArticleEntity) -> Unit,
    onSummarizeArticle: (ArticleEntity) -> Unit,
    onFullSummary: (ArticleEntity) -> Unit,
    refreshProgress: Float? = null,
    onAskAi: (ArticleEntity) -> Unit,
    onGoToSettings: () -> Unit,
    onDismissError: () -> Unit,
    onSelectFeedMode: (FeedMode) -> Unit,
    onAddSource: (name: String, url: String) -> Unit,
    onToggleSource: (id: Long, enabled: Boolean) -> Unit,
    onDeleteSource: (CustomSourceEntity) -> Unit,
    onTestSource: (id: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val pullState = rememberPullToRefreshState()
    val sourcesMode = uiState.feedMode == FeedMode.SOURCES
    var manageSourcesExpanded by rememberSaveable { mutableStateOf(false) }

    // Back from «المواقع المضافة» returns to «اكتشف» before leaving the app.
    BackHandler(enabled = sourcesMode) { onSelectFeedMode(FeedMode.DISCOVER) }

    Column(modifier = modifier.fillMaxSize()) {
    FeedModeSwitcher(
        selected = uiState.feedMode,
        sourcesCount = uiState.enabledSourceNames.size,
        onSelect = onSelectFeedMode
    )
    // Thin, non-blocking progress while sources load; cached news stays readable meanwhile.
    if (refreshProgress != null) {
        val animated by animateFloatAsState(targetValue = refreshProgress, label = "refresh_progress")
        LinearProgressIndicator(
            progress = { animated },
            color = Amber,
            trackColor = SlateElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .testTag("refresh_progress")
        )
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier
            .weight(1f)
            .fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = uiState.isRefreshing,
                containerColor = SlateElevated,
                color = Amber,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("discover_feed_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sourcesMode) {
                            stringResource(R.string.added_sources_subtitle)
                        } else {
                            stringResource(R.string.discover_subtitle)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = SlateElevated,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Hairline)
                    ) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("refresh_feed_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.refresh_news),
                                tint = AmberBright
                            )
                        }
                    }
                }
            }

            if (sourcesMode) {
                item(key = "manage_sources") {
                    ManageSourcesSection(
                        uiState = uiState,
                        // Open by default until the user has at least one site.
                        expanded = manageSourcesExpanded || uiState.customSources.isEmpty(),
                        onToggleExpanded = { manageSourcesExpanded = !manageSourcesExpanded },
                        onAddSource = onAddSource,
                        onToggleSource = onToggleSource,
                        onDeleteSource = onDeleteSource,
                        onTestSource = onTestSource
                    )
                }
            }

            if (!uiState.hasApiKey) {
                item(key = "api_key_prompt") {
                    Surface(
                        color = AiSparkleContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AiSparkleViolet.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(AiSparkleViolet.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = AiSparkleViolet,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "تفعيل الملخصات الذكية",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = stringResource(R.string.add_api_key_prompt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            FilledTonalButton(
                                onClick = onGoToSettings,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = AiSparkleViolet.copy(alpha = 0.22f),
                                    contentColor = TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("api_key_banner_cta")
                            ) {
                                Text(
                                    text = stringResource(R.string.go_to_settings),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            item(key = "error_banner") {
                androidx.compose.animation.AnimatedVisibility(visible = uiState.feedError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = uiState.feedError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissError) {
                                Text("حسناً")
                            }
                        }
                    }
                }
            }

            item(key = "topic_chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    item(key = "chip_all") {
                        val selected = uiState.selectedTopicFilter == null
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTopic(null) },
                            label = {
                                Text(
                                    text = stringResource(R.string.all_topics),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SlateSurface,
                                labelColor = TextSecondary,
                                selectedContainerColor = AmberContainer,
                                selectedLabelColor = AmberBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = Hairline,
                                selectedBorderColor = Amber
                            ),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("topic_chip_all")
                        )
                    }

                    item(key = "chip_unread") {
                        FilterChip(
                            selected = uiState.unreadOnly,
                            onClick = onToggleUnreadOnly,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.unread_only),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SlateSurface,
                                labelColor = TextSecondary,
                                selectedContainerColor = AiEmeraldContainer,
                                selectedLabelColor = AiEmerald,
                                selectedLeadingIconColor = AiEmerald
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = uiState.unreadOnly,
                                borderColor = Hairline,
                                selectedBorderColor = AiEmerald
                            ),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("unread_only_chip")
                        )
                    }

                    val chipTopics = (if (sourcesMode) uiState.enabledSourceNames else uiState.favoriteTopics + uiState.enabledSourceNames)
                        .distinctBy { it.trim().lowercase() }
                    items(chipTopics, key = { "topic_${it.trim().lowercase()}" }) { topic ->
                        val selected = uiState.selectedTopicFilter.equals(topic, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTopic(if (selected) null else topic) },
                            label = {
                                Text(
                                    text = topic,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SlateSurface,
                                labelColor = TextSecondary,
                                selectedContainerColor = AmberContainer,
                                selectedLabelColor = AmberBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = Hairline,
                                selectedBorderColor = Amber
                            ),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("topic_chip_$topic")
                        )
                    }
                }
            }

            if (uiState.articles.isEmpty() && !uiState.isRefreshing) {
                item(key = "empty_state") {
                    Surface(
                        color = SlateSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(AmberContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = AmberBright,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = when {
                                    sourcesMode && uiState.enabledSourceNames.isEmpty() ->
                                        stringResource(R.string.no_added_sources_title)
                                    else -> stringResource(R.string.no_articles_title)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = if (sourcesMode) {
                                    stringResource(R.string.no_added_sources_subtitle)
                                } else {
                                    stringResource(R.string.no_articles_subtitle)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onRefresh,
                                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = OnAmber),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("empty_refresh_button")
                            ) {
                                Text(stringResource(R.string.refresh_news))
                            }
                        }
                    }
                }
            } else {
                items(uiState.articles, key = { it.id }) { article ->
                    ArticleDiscoverCard(
                        article = article,
                        hasApiKey = uiState.hasApiKey,
                        isSummarizing = uiState.summarizingArticleIds.contains(article.id),
                        otherSources = uiState.otherSourcesByArticleId[article.id].orEmpty(),
                        onReadClick = { onReadArticle(article) },
                        onReadOtherSource = { onReadArticle(it) },
                        onSummarizeClick = { onSummarizeArticle(article) },
                        onFullSummaryClick = { onFullSummary(article) },
                        onAskAiClick = { onAskAi(article) },
                        onGoToSettings = onGoToSettings
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun ArticleDiscoverCard(
    article: ArticleEntity,
    hasApiKey: Boolean,
    isSummarizing: Boolean,
    otherSources: List<ArticleEntity>,
    onReadClick: () -> Unit,
    onReadOtherSource: (ArticleEntity) -> Unit,
    onSummarizeClick: () -> Unit,
    onFullSummaryClick: () -> Unit,
    onAskAiClick: () -> Unit,
    onGoToSettings: () -> Unit
) {
    val contentAlpha = if (article.isRead) 0.72f else 1f

    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (article.isRead) Hairline.copy(alpha = 0.55f) else Hairline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("article_card_${article.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top metadata row: Source badge, topic chip, time ago, read status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = SlatePill,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = article.source,
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    // Added sites use their name as both source and topic: show one badge only.
                    val topicIsSource = article.topic.trim().equals(article.source.trim(), ignoreCase = true)
                    if (article.topic.isNotBlank() && !topicIsSource) {
                        Surface(
                            color = SlateElevated,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = article.topic,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = ArabicTimeFormatter.formatRelativeTime(article.publishedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    if (article.isRead) {
                        Surface(
                            color = AiEmeraldContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = stringResource(R.string.read_badge),
                                    tint = AiEmerald,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.read_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AiEmerald
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Amber)
                        )
                    }
                }
            }

            // Headline: the Arabic translation (when the source isn't Arabic) is prominent,
            // the original headline stays visible but subtle.
            Column(
                modifier = Modifier.alpha(contentAlpha),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = article.displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                if (article.isTranslated) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("original_title_${article.id}")
                    )
                }
            }

            // The same story from other sources, merged into this card.
            if (otherSources.isNotEmpty()) {
                OtherSourcesRow(
                    articleId = article.id,
                    otherSources = otherSources,
                    onSourceClick = onReadOtherSource
                )
            }

            // Arabic AI summary box: two quick points, and «ملخص كامل» for the full summary.
            Surface(
                color = SlateElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (article.hasAiSummary) AiSparkleViolet.copy(alpha = 0.25f) else Hairline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(contentAlpha)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = AiSparkleViolet,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_summary_label),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = AiSparkleViolet
                        )
                    }

                    when {
                        article.hasAiSummary -> {
                            SummaryBulletRow(text = article.aiSummaryBullet1.orEmpty())
                            SummaryBulletRow(text = article.aiSummaryBullet2.orEmpty())
                        }
                        isSummarizing -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = AiSparkleViolet
                                )
                                Text(
                                    text = "جارٍ تلخيص الخبر…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        else -> {
                            // Only a clean snippet (no "Article URL:/Comments URL:" boilerplate),
                            // and only in Arabic when Gemini can produce the Arabic summary.
                            val snippet = article.displaySnippet
                            val snippetIsArabic = GoogleNewsRssParser.detectLanguage(snippet, fallback = "ar") == "ar"
                            if (snippet.isNotBlank() && (snippetIsArabic || !hasApiKey)) {
                                Text(
                                    text = snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hasApiKey) {
                                TextButton(
                                    onClick = onSummarizeClick,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("summarize_btn_${article.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = AiSparkleViolet
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.summarize_with_ai),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AiSparkleViolet
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = onGoToSettings,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "أضف مفتاح Gemini لتلخيص الخبر تلقائياً ←",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberBright
                                    )
                                }
                            }
                        }
                    }

                    if (hasApiKey) {
                        FullSummaryButton(articleId = article.id, onClick = onFullSummaryClick)
                    }
                }
            }

            // Bottom Action Row (Read Full Article + Ask AI About Story)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onReadClick,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, Hairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = InkBackground,
                        contentColor = TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("read_article_btn_${article.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = AmberBright
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.read_article),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = onAskAiClick,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberContainer,
                        contentColor = AmberBright
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ask_ai_btn_${article.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ask_ai_about_story),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FullSummaryButton(articleId: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, AiSparkleViolet.copy(alpha = 0.4f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AiSparkleViolet),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("full_summary_btn_$articleId")
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.full_summary),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun SummaryBulletRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(Amber, AiSparkleViolet))
                )
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

/** «تغطية أيضاً من»: badges for the other sources of a deduplicated story; tap to read one. */
@Composable
private fun OtherSourcesRow(
    articleId: String,
    otherSources: List<ArticleEntity>,
    onSourceClick: (ArticleEntity) -> Unit
) {
    val shown = otherSources.take(MAX_SOURCE_BADGES)
    val hidden = otherSources.size - shown.size
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("other_sources_$articleId")
    ) {
        Text(
            text = "تغطية أيضاً من:",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        shown.forEach { other ->
            Surface(
                onClick = { onSourceClick(other) },
                color = SlateElevated,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, Hairline)
            ) {
                Text(
                    text = other.source,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
        if (hidden > 0) {
            Text(
                text = "+$hidden",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

private const val MAX_SOURCE_BADGES = 4

/**
 * Social-style top switcher: «اكتشف» | «المواقع المضافة» side by side, with an amber underline
 * under the active tab. Lives in the home feed header, so the bottom navigation stays as is.
 */
@Composable
private fun FeedModeSwitcher(
    selected: FeedMode,
    sourcesCount: Int,
    onSelect: (FeedMode) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(InkBackground)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("feed_mode_switcher")
        ) {
            FeedModeTab(
                label = stringResource(R.string.nav_discover),
                selected = selected == FeedMode.DISCOVER,
                onClick = { onSelect(FeedMode.DISCOVER) },
                modifier = Modifier.weight(1f).testTag("feed_tab_discover")
            )
            FeedModeTab(
                label = stringResource(R.string.added_sources_tab),
                badge = sourcesCount.takeIf { it > 0 }?.toString(),
                selected = selected == FeedMode.SOURCES,
                onClick = { onSelect(FeedMode.SOURCES) },
                modifier = Modifier.weight(1f).testTag("feed_tab_sources")
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hairline)
        )
    }
}

@Composable
private fun FeedModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                ),
                color = if (selected) TextPrimary else TextMuted
            )
            if (badge != null) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) OnAmber else TextSecondary,
                    modifier = Modifier
                        .background(if (selected) Amber else SlatePill, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(56.dp)
                    .height(3.dp)
                    .background(Amber, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
            )
        }
    }
}

/** «إدارة المواقع»: add / enable-disable / test / remove added sites, right from the tab. */
@Composable
private fun ManageSourcesSection(
    uiState: NabdhUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAddSource: (name: String, url: String) -> Unit,
    onToggleSource: (id: Long, enabled: Boolean) -> Unit,
    onDeleteSource: (CustomSourceEntity) -> Unit,
    onTestSource: (id: Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            onClick = onToggleExpanded,
            color = SlateSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Hairline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manage_sources_toggle")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.manage_sources_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    val enabled = uiState.enabledSourceNames.size
                    val total = uiState.customSources.size
                    Text(
                        text = if (total == 0) "أضف موقعاً أو رابط RSS لتظهر أخباره هنا"
                        else "$enabled مفعّل من أصل $total • إضافة، تفعيل أو حذف",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            CustomSourcesCard(
                sources = uiState.customSources,
                status = uiState.sourceStatus,
                testingIds = uiState.testingSourceIds,
                testResults = uiState.sourceTestResults,
                onAdd = onAddSource,
                onToggle = onToggleSource,
                onDelete = onDeleteSource,
                onTest = onTestSource
            )
        }
    }
}
