package com.example.ui.screens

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
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.data.local.ArticleEntity
import com.example.ui.NabdhUiState
import com.example.ui.theme.AiEmerald
import com.example.ui.theme.AiEmeraldContainer
import com.example.ui.theme.AiSparkleContainer
import com.example.ui.theme.AiSparkleViolet
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.OneUiBlue
import com.example.ui.theme.OneUiBlueBright
import com.example.ui.theme.OneUiBlueContainer
import com.example.ui.theme.OneUiBorderSubtle
import com.example.ui.theme.OneUiCardDark
import com.example.ui.theme.OneUiCardElevated
import com.example.ui.theme.OneUiPillSurface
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
    onAskAi: (ArticleEntity) -> Unit,
    onGoToSettings: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pullState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = uiState.isRefreshing,
                containerColor = OneUiCardElevated,
                color = OneUiBlue,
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nav_discover),
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.discover_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    Surface(
                        color = OneUiCardElevated,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, OneUiBorderSubtle)
                    ) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("refresh_feed_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.refresh_news),
                                tint = OneUiBlueBright
                            )
                        }
                    }
                }
            }

            if (!uiState.hasApiKey) {
                item(key = "api_key_prompt") {
                    Surface(
                        color = AiSparkleContainer,
                        shape = RoundedCornerShape(22.dp),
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
                AnimatedVisibility(visible = uiState.feedError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(18.dp),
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
                                containerColor = OneUiCardDark,
                                labelColor = TextSecondary,
                                selectedContainerColor = OneUiBlueContainer,
                                selectedLabelColor = OneUiBlueBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = OneUiBorderSubtle,
                                selectedBorderColor = OneUiBlue
                            ),
                            shape = RoundedCornerShape(50),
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
                                containerColor = OneUiCardDark,
                                labelColor = TextSecondary,
                                selectedContainerColor = AiEmeraldContainer,
                                selectedLabelColor = AiEmerald,
                                selectedLeadingIconColor = AiEmerald
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = uiState.unreadOnly,
                                borderColor = OneUiBorderSubtle,
                                selectedBorderColor = AiEmerald
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("unread_only_chip")
                        )
                    }

                    val chipTopics = (uiState.favoriteTopics + uiState.enabledSourceNames)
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
                                containerColor = OneUiCardDark,
                                labelColor = TextSecondary,
                                selectedContainerColor = OneUiBlueContainer,
                                selectedLabelColor = OneUiBlueBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = OneUiBorderSubtle,
                                selectedBorderColor = OneUiBlue
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("topic_chip_$topic")
                        )
                    }
                }
            }

            if (uiState.articles.isEmpty() && !uiState.isRefreshing) {
                item(key = "empty_state") {
                    Surface(
                        color = OneUiCardDark,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, OneUiBorderSubtle),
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
                                    .background(OneUiBlueContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = OneUiBlueBright,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.no_articles_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.no_articles_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onRefresh,
                                colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                                shape = RoundedCornerShape(50),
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
                        onAskAiClick = { onAskAi(article) },
                        onGoToSettings = onGoToSettings
                    )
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
    onAskAiClick: () -> Unit,
    onGoToSettings: () -> Unit
) {
    val contentAlpha = if (article.isRead) 0.72f else 1f

    Surface(
        color = OneUiCardDark,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (article.isRead) OneUiBorderSubtle.copy(alpha = 0.55f) else OneUiBorderSubtle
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
                        color = OneUiPillSurface,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = article.source,
                            style = MaterialTheme.typography.labelMedium,
                            color = OneUiBlueBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = OneUiCardElevated,
                        shape = RoundedCornerShape(50)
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
                            shape = RoundedCornerShape(50)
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
                                .background(OneUiBlue)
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

            // 2-Bullet Arabic AI Summary Box
            Surface(
                color = OneUiCardElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    if (article.hasAiSummary) AiSparkleViolet.copy(alpha = 0.25f) else OneUiBorderSubtle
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
                                    text = "جاري تلخيص الخبر في نقطتين...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        else -> {
                            // A translated article's snippet is in the original language: keep
                            // the card Arabic and let the summarize button produce the summary.
                            if (article.snippet.isNotBlank() && !article.isTranslated) {
                                Text(
                                    text = article.snippet,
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
                                        color = OneUiBlueBright
                                    )
                                }
                            }
                        }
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
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, OneUiBorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = AmoledBlack,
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
                        tint = OneUiBlueBright
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.read_article),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = onAskAiClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OneUiBlueContainer,
                        contentColor = OneUiBlueBright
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
                    Brush.linearGradient(listOf(OneUiBlue, AiSparkleViolet))
                )
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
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
                color = OneUiCardElevated,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, OneUiBorderSubtle)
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
