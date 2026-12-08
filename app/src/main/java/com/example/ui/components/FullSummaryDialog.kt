package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.ArticleEntity
import com.example.data.remote.FullArticleSummary
import com.example.ui.FullSummaryState
import com.example.ui.theme.AiEmerald
import com.example.ui.theme.AiSparkleContainer
import com.example.ui.theme.AiSparkleViolet
import com.example.ui.theme.Amber
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.Hairline
import com.example.ui.theme.InkBackground
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * «ملخص كامل»: a full-screen, scrollable Arabic summary of one story in clear sections
 * (overview, key points, figures and names, background, takeaway). Text is never truncated.
 */
@Composable
fun FullSummaryDialog(
    article: ArticleEntity,
    state: FullSummaryState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onReadArticle: (ArticleEntity) -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler(onBack = onClose)
        Surface(
            color = InkBackground,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                SummaryTopBar(article = article, onClose = onClose)
                HorizontalDivider(color = Hairline)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .testTag("full_summary_content"),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val headline = (state as? FullSummaryState.Ready)?.summary?.headline
                        ?.takeIf { it.isNotBlank() } ?: article.displayTitle
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 36.sp),
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    when (state) {
                        FullSummaryState.Loading -> SummaryLoading()
                        is FullSummaryState.Ready -> SummaryBody(state.summary)
                        is FullSummaryState.Failed -> {
                            SummaryNotice(state.message)
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier.testTag("full_summary_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("إعادة المحاولة", color = Amber)
                            }
                        }
                    }

                    HorizontalDivider(color = Hairline)
                    Button(
                        onClick = { onReadArticle(article) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberContainer,
                            contentColor = AmberBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("full_summary_read_article_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.read_article), style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun SummaryTopBar(article: ArticleEntity, onClose: () -> Unit) {
    Surface(color = SlateSurface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("close_full_summary_button")) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_reader), tint = TextPrimary)
            }
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AiSparkleViolet, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.full_summary),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = "· ${article.source}",
                style = MaterialTheme.typography.titleSmall,
                color = AmberBright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryBody(summary: FullArticleSummary) {
    if (!summary.isFullText) {
        SummaryNotice("تعذر جلب نص المقال من موقع المصدر، فهذا الملخص مبني على العنوان والمقتطف المتاحين فقط.")
    }

    SummarySection(title = "عن الخبر", accent = Amber) {
        BodyText(summary.overview)
    }

    SummarySection(title = "أبرز النقاط", accent = AiSparkleViolet) {
        summary.keyPoints.forEachIndexed { index, point ->
            NumberedPoint(number = index + 1, text = point)
        }
    }

    if (summary.keyFacts.isNotEmpty()) {
        SummarySection(title = "أرقام وأسماء وتفاصيل", accent = AmberBright) {
            summary.keyFacts.forEach { fact -> FactRow(fact) }
        }
    }

    if (summary.context.isNotBlank()) {
        SummarySection(title = "خلفية", accent = TextSecondary) {
            BodyText(summary.context)
        }
    }

    if (summary.takeaway.isNotBlank()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(AiSparkleContainer, RoundedCornerShape(12.dp))
                .padding(16.dp)
                .testTag("full_summary_takeaway")
        ) {
            Text(
                text = "الخلاصة",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = AiEmerald
            )
            BodyText(summary.takeaway)
        }
    }
}

@Composable
private fun SummarySection(title: String, accent: Color, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 18.dp)
                    .background(accent, RoundedCornerShape(2.dp))
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }
        content()
    }
}

@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 30.sp),
        color = TextPrimary,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NumberedPoint(number: Int, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 3.dp)
                .size(24.dp)
                .background(AiSparkleContainer, CircleShape)
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = AiSparkleViolet
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 28.sp),
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FactRow(text: String) {
    Surface(
        color = SlateElevated,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 24.sp),
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun SummaryLoading() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(AiSparkleContainer, RoundedCornerShape(10.dp))
            .padding(14.dp)
    ) {
        CircularProgressIndicator(color = AiSparkleViolet, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Text(
            text = "جارٍ قراءة الخبر كاملاً وكتابة ملخص شامل بالعربية…",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
private fun SummaryNotice(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateSurface, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Box(modifier = Modifier.padding(top = 2.dp)) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
        Text(text = text, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp), color = TextSecondary)
    }
}
