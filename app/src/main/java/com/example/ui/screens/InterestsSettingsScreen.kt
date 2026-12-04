package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.preferences.NewsLanguage
import com.example.ui.KeyStatusUi
import com.example.ui.NabdhUiState
import com.example.ui.UpdateUiState
import com.example.ui.components.CustomSourcesCard
import com.example.ui.components.UpdateSettingsCard
import com.example.data.local.CustomSourceEntity
import com.example.data.remote.GeminiModels
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.ui.theme.AiEmerald
import com.example.ui.theme.AiEmeraldContainer
import com.example.ui.theme.OneUiBlue
import com.example.ui.theme.OneUiBlueBright
import com.example.ui.theme.OneUiBlueContainer
import com.example.ui.theme.OneUiBorderSubtle
import com.example.ui.theme.OneUiCardDark
import com.example.ui.theme.OneUiCardElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsSettingsScreen(
    uiState: NabdhUiState,
    onAddTopic: (String) -> Unit,
    onRemoveTopic: (String) -> Unit,
    onAddMuted: (String) -> Unit,
    onRemoveMuted: (String) -> Unit,
    onSelectLanguage: (NewsLanguage) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onVerifyAndSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onClearCache: () -> Unit,
    updateState: UpdateUiState,
    onCheckForUpdates: () -> Unit,
    onSaveGitHubToken: (String) -> Unit,
    onClearGitHubToken: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onAddCustomSource: (String, String) -> Unit,
    onToggleCustomSource: (Long, Boolean) -> Unit,
    onDeleteCustomSource: (CustomSourceEntity) -> Unit,
    onTestCustomSource: (Long) -> Unit,
    onSelectGeminiModel: (String) -> Unit,
    onToggleGeminiFallback: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var topicInput by rememberSaveable { mutableStateOf("") }
    var mutedInput by rememberSaveable { mutableStateOf("") }
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var showKeyPlain by rememberSaveable { mutableStateOf(false) }

    val suggestedTopics = listOf(
        "الذكاء الاصطناعي",
        "السعودية",
        "الرياضة",
        "الفضاء",
        "الأمن السيبراني",
        "World News",
        "Business"
    ).filter { suggestion ->
        uiState.favoriteTopics.none { it.equals(suggestion, ignoreCase = true) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("interests_settings_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "settings_header") {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = stringResource(R.string.interests_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.interests_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // 1. Encrypted Gemini API Key Card
        item(key = "gemini_key_card") {
            Surface(
                color = OneUiCardDark,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, OneUiBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = OneUiBlueBright
                            )
                            Text(
                                text = stringResource(R.string.gemini_key_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Surface(
                            color = if (uiState.hasApiKey) AiEmeraldContainer else OneUiCardElevated,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (uiState.hasApiKey) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (uiState.hasApiKey) AiEmerald else TextSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (uiState.hasApiKey) "مشفر ومحفوظ" else "غير مضاف",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.hasApiKey) AiEmerald else TextSecondary
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.gemini_key_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (uiState.maskedApiKey != null) {
                        Surface(
                            color = OneUiCardElevated,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "المفتاح الحالي: ${uiState.maskedApiKey}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AiEmerald
                                )
                                TextButton(
                                    onClick = onClearApiKey,
                                    modifier = Modifier.testTag("clear_key_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.clear_key),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.gemini_key_hint),
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKeyPlain = !showKeyPlain }) {
                                Icon(
                                    imageVector = if (showKeyPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "إظهار أو إخفاء المفتاح",
                                    tint = TextSecondary
                                )
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = OneUiCardElevated,
                            unfocusedContainerColor = OneUiCardElevated,
                            focusedBorderColor = OneUiBlue,
                            unfocusedBorderColor = OneUiBorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onVerifyAndSaveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            },
                            enabled = apiKeyInput.isNotBlank() && uiState.keyStatus !is KeyStatusUi.Working,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("verify_save_key_button")
                        ) {
                            if (uiState.keyStatus is KeyStatusUi.Working) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Text(stringResource(R.string.verify_key))
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                onSaveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            },
                            enabled = apiKeyInput.isNotBlank() && uiState.keyStatus !is KeyStatusUi.Working,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = OneUiBlueContainer,
                                contentColor = OneUiBlueBright
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_key_button")
                        ) {
                            Text(stringResource(R.string.save_key))
                        }
                    }

                    when (val status = uiState.keyStatus) {
                        is KeyStatusUi.Success -> {
                            Text(
                                text = status.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = AiEmerald
                            )
                        }
                        is KeyStatusUi.Error -> {
                            Text(
                                text = status.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> Unit
                    }

                    // Gemini model selection + automatic fallback
                    Text(
                        text = "نموذج الذكاء الاصطناعي",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GeminiModels.SELECTABLE.forEach { model ->
                            val selected = uiState.geminiModelSettings.preferredModel == model
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectGeminiModel(model) },
                                label = { Text(GeminiModels.label(model)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = OneUiCardElevated,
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
                                modifier = Modifier.testTag("gemini_model_chip_$model")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "التبديل التلقائي إلى نموذج بديل",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "إذا توقف النموذج أو كان مشغولاً يُستخدم التالي: 3.5 Flash-Lite ← 3.8 Flash ← 3.5 Flash ← 2.5 Flash-Lite",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = uiState.geminiModelSettings.autoFallback,
                            onCheckedChange = onToggleGeminiFallback,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = OneUiBlue,
                                uncheckedTrackColor = OneUiCardElevated
                            ),
                            modifier = Modifier.testTag("gemini_fallback_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                            context.startActivity(intent)
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, OneUiBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.get_free_key))
                    }
                }
            }
        }

        // 2. Favorite Topics Card
        item(key = "topics_card") {
            Surface(
                color = OneUiCardDark,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, OneUiBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = OneUiBlueBright
                        )
                        Text(
                            text = stringResource(R.string.favorite_topics_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.add_topic_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = OneUiCardElevated,
                                unfocusedContainerColor = OneUiCardElevated,
                                focusedBorderColor = OneUiBlue,
                                unfocusedBorderColor = OneUiBorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_topic_input")
                        )
                        Button(
                            onClick = {
                                if (topicInput.isNotBlank()) {
                                    onAddTopic(topicInput)
                                    topicInput = ""
                                }
                            },
                            enabled = topicInput.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("add_topic_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "إضافة موضوع")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.favoriteTopics.forEach { topic ->
                            InputChip(
                                selected = true,
                                onClick = { onRemoveTopic(topic) },
                                label = { Text(topic, style = MaterialTheme.typography.labelLarge) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "حذف $topic",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = OneUiBlueContainer,
                                    selectedLabelColor = OneUiBlueBright,
                                    selectedTrailingIconColor = OneUiBlueBright
                                ),
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }

                    if (suggestedTopics.isNotEmpty()) {
                        Text(
                            text = "اقتراحات سريعة:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            suggestedTopics.forEach { suggestion ->
                                SuggestionChip(
                                    onClick = { onAddTopic(suggestion) },
                                    label = { Text("+ $suggestion", style = MaterialTheme.typography.labelMedium) },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = OneUiCardElevated,
                                        labelColor = TextSecondary
                                    ),
                                    border = BorderStroke(1.dp, OneUiBorderSubtle),
                                    shape = RoundedCornerShape(50)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Muted Keywords Card
        item(key = "muted_card") {
            Surface(
                color = OneUiCardDark,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, OneUiBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = stringResource(R.string.muted_keywords_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = mutedInput,
                            onValueChange = { mutedInput = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.add_muted_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = OneUiCardElevated,
                                unfocusedContainerColor = OneUiCardElevated,
                                focusedBorderColor = OneUiBlue,
                                unfocusedBorderColor = OneUiBorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_muted_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                if (mutedInput.isNotBlank()) {
                                    onAddMuted(mutedInput)
                                    mutedInput = ""
                                }
                            },
                            enabled = mutedInput.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("add_muted_button")
                        ) {
                            Text("كتم")
                        }
                    }

                    if (uiState.mutedKeywords.isEmpty()) {
                        Text(
                            text = "لا توجد كلمات مكتومة حالياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            uiState.mutedKeywords.forEach { kw ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRemoveMuted(kw) },
                                    label = { Text(kw, style = MaterialTheme.typography.labelMedium) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "إزالة كتم $kw",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = InputChipDefaults.inputChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                                        selectedTrailingIconColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    shape = RoundedCornerShape(50)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Language & RSS Sources Card
        item(key = "language_card") {
            Surface(
                color = OneUiCardDark,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, OneUiBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = OneUiBlueBright
                        )
                        Text(
                            text = stringResource(R.string.language_sources_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NewsLanguage.entries.forEach { lang ->
                            val selected = uiState.preferredLanguage == lang
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.labelAr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = OneUiCardElevated,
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
                                modifier = Modifier.testTag("lang_chip_${lang.name}")
                            )
                        }
                    }

                    Text(
                        text = "المصادر الحية: Google News RSS (SA:ar و US:en)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }

        // Custom websites / feeds
        item(key = "custom_sources_card") {
            CustomSourcesCard(
                sources = uiState.customSources,
                status = uiState.sourceStatus,
                testingIds = uiState.testingSourceIds,
                testResults = uiState.sourceTestResults,
                onAdd = onAddCustomSource,
                onToggle = onToggleCustomSource,
                onDelete = onDeleteCustomSource,
                onTest = onTestCustomSource
            )
        }

        // App self-update from GitHub Releases
        item(key = "app_update_card") {
            UpdateSettingsCard(
                state = updateState,
                onCheck = onCheckForUpdates,
                onSaveToken = onSaveGitHubToken,
                onClearToken = onClearGitHubToken,
                onOpenDialog = onOpenUpdateDialog
            )
        }

        // 5. Room Cache Card
        item(key = "cache_card") {
            Surface(
                color = OneUiCardDark,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, OneUiBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "التخزين المحلي الذكي (Room)",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${uiState.totalCachedArticles} خبراً محفوظاً دون تكرار",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, OneUiBorderSubtle),
                        modifier = Modifier.testTag("clear_cache_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مسح وتحديث")
                    }
                }
            }
        }
    }
}
