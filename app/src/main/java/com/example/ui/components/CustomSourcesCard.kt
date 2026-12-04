package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomSourceEntity
import com.example.data.local.SourceFeedType
import com.example.ui.KeyStatusUi
import com.example.ui.SourceTestUi
import com.example.ui.theme.AiEmerald
import com.example.ui.theme.OneUiBlue
import com.example.ui.theme.OneUiBlueBright
import com.example.ui.theme.OneUiBlueContainer
import com.example.ui.theme.OneUiBorderSubtle
import com.example.ui.theme.OneUiCardDark
import com.example.ui.theme.OneUiCardElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CustomSourcesCard(
    sources: List<CustomSourceEntity>,
    status: KeyStatusUi,
    testingIds: Set<Long>,
    testResults: Map<Long, SourceTestUi>,
    onAdd: (name: String, url: String) -> Unit,
    onToggle: (id: Long, enabled: Boolean) -> Unit,
    onDelete: (CustomSourceEntity) -> Unit,
    onTest: (id: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var nameInput by rememberSaveable { mutableStateOf("") }
    var urlInput by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<CustomSourceEntity?>(null) }
    val adding = status is KeyStatusUi.Working

    // Clear the inputs once a source has been saved successfully.
    LaunchedEffect(status) {
        if (status is KeyStatusUi.Success) {
            nameInput = ""
            urlInput = ""
        }
    }

    pendingDelete?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = OneUiCardDark,
            title = { Text("حذف «${source.name}»؟", color = TextPrimary) },
            text = { Text("سيتم حذف الموقع وأخباره المحفوظة من الجهاز.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(source)
                    pendingDelete = null
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("إلغاء", color = TextSecondary) }
            }
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = OneUiCardElevated,
        unfocusedContainerColor = OneUiCardElevated,
        focusedBorderColor = OneUiBlue,
        unfocusedBorderColor = OneUiBorderSubtle,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = OneUiBlueBright,
        unfocusedLabelColor = TextSecondary
    )

    Surface(
        color = OneUiCardDark,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, OneUiBorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("custom_sources_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Public, contentDescription = null, tint = OneUiBlueBright)
                Text(
                    text = "المواقع والمصادر المخصصة",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            Text(
                text = "أضف موقعاً إخبارياً أو رابط خلاصة RSS/Atom. إن لم يكن للموقع خلاصة، تُجلب أخباره عبر Google News.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("اسم الموقع (اختياري)") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_source_name_input")
            )
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("رابط الموقع أو خلاصة RSS") },
                placeholder = { Text("example.com أو https://example.com/feed", color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_source_url_input")
            )

            Button(
                onClick = {
                    onAdd(nameInput, urlInput)
                },
                enabled = urlInput.isNotBlank() && !adding,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_custom_source_button")
            ) {
                if (adding) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Text("  جارٍ البحث عن خلاصة الموقع...")
                } else {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  إضافة موقع")
                }
            }

            when (status) {
                is KeyStatusUi.Success -> {
                    Text(text = status.message, style = MaterialTheme.typography.bodySmall, color = AiEmerald)
                }
                is KeyStatusUi.Error -> Text(
                    text = status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                else -> Unit
            }

            if (sources.isEmpty()) {
                Text(
                    text = "لم تتم إضافة أي موقع بعد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            sources.forEach { source ->
                CustomSourceRow(
                    source = source,
                    testing = source.id in testingIds,
                    testResult = testResults[source.id],
                    onToggle = { onToggle(source.id, it) },
                    onTest = { onTest(source.id) },
                    onDelete = { pendingDelete = source }
                )
            }
        }
    }
}

@Composable
private fun CustomSourceRow(
    source: CustomSourceEntity,
    testing: Boolean,
    testResult: SourceTestUi?,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = OneUiCardElevated,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_source_row_${source.id}")
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (source.type == SourceFeedType.WEBSITE) Icons.Rounded.Public else Icons.Rounded.RssFeed,
                    contentDescription = null,
                    tint = if (source.isEnabled) OneUiBlueBright else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (source.isEnabled) TextPrimary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${typeLabel(source.type)} · ${source.url.removePrefix("https://").removePrefix("http://")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = source.isEnabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = OneUiBlue,
                        uncheckedTrackColor = OneUiCardDark
                    ),
                    modifier = Modifier.testTag("custom_source_switch_${source.id}")
                )
                IconButton(onClick = onDelete, modifier = Modifier.testTag("custom_source_delete_${source.id}")) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "حذف الموقع",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !testing,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, OneUiBorderSubtle),
                    modifier = Modifier.testTag("custom_source_test_${source.id}")
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = OneUiBlueBright)
                    } else {
                        Text("اختبار الموقع", color = OneUiBlueBright, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            testResult?.let { result ->
                Surface(
                    color = if (result.success) OneUiBlueContainer else MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (result.success) AiEmerald else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

private fun typeLabel(type: SourceFeedType): String = when (type) {
    SourceFeedType.RSS -> "RSS"
    SourceFeedType.ATOM -> "Atom"
    SourceFeedType.WEBSITE -> "موقع (عبر Google News)"
}
