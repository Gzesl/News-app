package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.ArticleEntity
import com.example.ui.ReaderContentState
import com.example.ui.theme.AiSparkleContainer
import com.example.ui.theme.AiSparkleViolet
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.OneUiBlue
import com.example.ui.theme.OneUiBlueBright
import com.example.ui.theme.OneUiBlueContainer
import com.example.ui.theme.OneUiBorderSubtle
import com.example.ui.theme.OneUiCardDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * In-app Arabic reader for «قراءة الخبر»: shows the article's text extracted from its page and
 * translated / formatted into Arabic paragraphs. The original website opens only from the
 * secondary «فتح في المتصفح» button.
 */
@Composable
fun ArticleReaderDialog(
    article: ArticleEntity,
    content: ReaderContentState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onAskAi: (ArticleEntity) -> Unit
) {
    val context = LocalContext.current
    val openInBrowser: () -> Unit = {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(article.link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "لا يوجد متصفح لفتح الرابط.", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onClose)

        Surface(
            color = AmoledBlack,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ReaderTopBar(
                    article = article,
                    onClose = onClose,
                    onAskAi = {
                        onClose()
                        onAskAi(article)
                    }
                )
                HorizontalDivider(color = OneUiBorderSubtle)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .testTag("article_reader_content"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReaderHeader(article = article, content = content)

                    when (content) {
                        ReaderContentState.Loading -> ReaderLoading(article)
                        is ReaderContentState.Ready -> {
                            if (!content.content.isFullText) {
                                ReaderNotice("تعذر جلب النص الكامل من موقع المصدر، فهذا عرض موجز بالعربية اعتماداً على المعلومات المتاحة عن الخبر.")
                            }
                            content.content.paragraphs.forEach { paragraph ->
                                Text(
                                    text = paragraph,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 17.sp,
                                        lineHeight = 30.sp
                                    ),
                                    color = TextPrimary,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        is ReaderContentState.Failed -> ReaderFailed(
                            article = article,
                            message = content.message,
                            onRetry = onRetry
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = OneUiBorderSubtle)

                    // Secondary action: the original website, only when the user asks for it.
                    OutlinedButton(
                        onClick = openInBrowser,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reader_open_browser_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.open_in_browser),
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    article: ArticleEntity,
    onClose: () -> Unit,
    onAskAi: () -> Unit
) {
    Surface(color = OneUiCardDark, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_reader_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_reader),
                    tint = TextPrimary
                )
            }
            Text(
                text = article.source,
                style = MaterialTheme.typography.titleSmall,
                color = OneUiBlueBright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onAskAi,
                modifier = Modifier.testTag("reader_ask_ai_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.ask_ai_about_story),
                    tint = AiSparkleViolet,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ReaderHeader(article: ArticleEntity, content: ReaderContentState) {
    val arabicTitle = (content as? ReaderContentState.Ready)?.content?.title
        ?.takeIf { it.isNotBlank() } ?: article.displayTitle
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(text = article.source, background = OneUiBlueContainer, color = OneUiBlueBright)
            if (article.topic.isNotBlank() && article.topic != article.source) {
                Pill(text = article.topic, background = OneUiCardDark, color = TextSecondary)
            }
        }
        Text(
            text = arabicTitle,
            style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 36.sp),
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        // The original headline, kept subtle, when the article was translated.
        if (arabicTitle != article.title) {
            Text(
                text = article.title,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Pill(text: String, background: androidx.compose.ui.graphics.Color, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun ReaderLoading(article: ArticleEntity) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(AiSparkleContainer, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            CircularProgressIndicator(
                color = AiSparkleViolet,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "جارٍ جلب نص الخبر وتجهيزه بالعربية…",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        // Meanwhile, show what we already have.
        SummaryPreview(article)
    }
}

@Composable
private fun ReaderFailed(article: ArticleEntity, message: String, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReaderNotice(message)
        SummaryPreview(article)
        if (!article.hasAiSummary && article.snippet.isNotBlank()) {
            Text(
                text = article.snippet,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp),
                color = TextPrimary
            )
        }
        TextButton(
            onClick = onRetry,
            modifier = Modifier.testTag("reader_retry_button")
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = OneUiBlue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("إعادة المحاولة", color = OneUiBlue)
        }
    }
}

@Composable
private fun SummaryPreview(article: ArticleEntity) {
    if (!article.hasAiSummary) return
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(OneUiCardDark, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Text(
            text = stringResource(R.string.ai_summary_label),
            style = MaterialTheme.typography.labelMedium,
            color = AiSparkleViolet
        )
        listOfNotNull(article.aiSummaryBullet1, article.aiSummaryBullet2).forEach {
            Text(
                text = "• $it",
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun ReaderNotice(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(OneUiCardDark, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Box(modifier = Modifier.padding(top = 2.dp)) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
