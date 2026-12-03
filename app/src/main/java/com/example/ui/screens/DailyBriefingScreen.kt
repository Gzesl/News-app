package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.BriefingTopicSection
import com.example.data.repository.CachedBriefing
import com.example.ui.BriefingUiState
import com.example.ui.NabdhUiState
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.ArabicTimeFormatter

@Composable
fun DailyBriefingScreen(
    uiState: NabdhUiState,
    onGenerateBriefing: () -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val briefingState = uiState.briefingState

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("daily_briefing_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "briefing_hero") {
            Surface(
                color = OneUiCardDark,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, OneUiBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_briefing_hero),
                        contentDescription = stringResource(R.string.briefing_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        AmoledBlack.copy(alpha = 0.25f),
                                        AmoledBlack.copy(alpha = 0.75f),
                                        OneUiCardDark
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Spacer(modifier = Modifier.height(36.dp))
                        Surface(
                            color = AiSparkleContainer.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, AiSparkleViolet.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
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
                                    text = "نشرة تنفيذية ذكية",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.briefing_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.briefing_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = if (uiState.hasApiKey) onGenerateBriefing else onGoToSettings,
                            enabled = briefingState !is BriefingUiState.Loading,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OneUiBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("generate_briefing_button")
                        ) {
                            if (briefingState is BriefingUiState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("جاري تحليل وصياغة ملخص اليوم...")
                            } else if (!uiState.hasApiKey) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("أضف مفتاح Gemini أولاً في اهتماماتي")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (briefingState is BriefingUiState.Ready) {
                                        stringResource(R.string.regenerate_briefing_cta)
                                    } else {
                                        stringResource(R.string.generate_briefing_cta)
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        when (briefingState) {
            is BriefingUiState.Idle -> {
                item(key = "briefing_idle") {
                    Surface(
                        color = OneUiCardDark,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, OneUiBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "كيف يعمل ملخص اليوم؟",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.briefing_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            is BriefingUiState.Loading -> {
                item(key = "briefing_loading") {
                    Surface(
                        color = OneUiCardDark,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, OneUiBlue.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = OneUiBlue)
                            Text(
                                text = "يجمع Gemini أهم أخبار آخر ٢٤ ساعة ويرتبها حسب الموضوع...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            is BriefingUiState.Error -> {
                item(key = "briefing_error") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = briefingState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            if (!uiState.hasApiKey) {
                                FilledTonalButton(onClick = onGoToSettings) {
                                    Text(stringResource(R.string.go_to_settings))
                                }
                            }
                        }
                    }
                }
                briefingState.previous?.let { cached ->
                    item(key = "prev_exec") { ExecutiveDigestCard(cached) }
                    items(cached.digest.sections, key = { "prev_${it.topic}" }) { section ->
                        TopicBriefingCard(section)
                    }
                }
            }

            is BriefingUiState.Ready -> {
                item(key = "exec_overview") {
                    ExecutiveDigestCard(briefingState.briefing)
                }
                items(briefingState.briefing.digest.sections, key = { "sec_${it.topic}" }) { section ->
                    TopicBriefingCard(section)
                }
            }
        }
    }
}

@Composable
private fun ExecutiveDigestCard(briefing: CachedBriefing) {
    Surface(
        color = OneUiCardDark,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, OneUiBlue.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = OneUiBlueBright,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = ArabicTimeFormatter.formatDateTime(briefing.generatedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Surface(
                    color = OneUiBlueContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "تحليل ${briefing.articleCount} خبراً",
                        style = MaterialTheme.typography.labelSmall,
                        color = OneUiBlueBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = briefing.digest.title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = briefing.digest.executiveSummary,
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun TopicBriefingCard(section: BriefingTopicSection) {
    Surface(
        color = OneUiCardDark,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, OneUiBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = OneUiPillSurface,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = section.topic,
                    style = MaterialTheme.typography.titleSmall,
                    color = OneUiBlueBright,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            section.summaryPoints.forEach { point ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(AiSparkleViolet)
                    )
                    Text(
                        text = point,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (section.keyStories.isNotEmpty()) {
                Surface(
                    color = OneUiCardElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "أبرز العناوين المرتبطة:",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        section.keyStories.forEach { headline ->
                            Text(
                                text = "• $headline",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
