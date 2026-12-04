package com.example.ui.components

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.UpdateLaunchRequest
import com.example.ui.UpdateStatus
import com.example.ui.UpdateUiState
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

/** Launches the package installer / "install unknown apps" settings when the ViewModel asks. */
@Composable
fun UpdateLaunchEffect(
    launchRequest: UpdateLaunchRequest?,
    onConsumed: () -> Unit,
    onPermissionScreenClosed: () -> Unit,
    onLaunchFailed: (String) -> Unit
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { onPermissionScreenClosed() }

    LaunchedEffect(launchRequest) {
        val request = launchRequest ?: return@LaunchedEffect
        onConsumed()
        try {
            when (request) {
                is UpdateLaunchRequest.Install -> context.startActivity(request.intent)
                is UpdateLaunchRequest.GrantInstallPermission -> permissionLauncher.launch(request.intent)
            }
        } catch (e: ActivityNotFoundException) {
            onLaunchFailed("تعذر فتح أداة تثبيت الحزم على هذا الجهاز.")
        }
    }
}

@Composable
fun UpdateBanner(
    versionName: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = OneUiBlueContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, OneUiBlue.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onOpen)
            .testTag("update_banner")
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = OneUiBlueBright,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "يتوفر تحديث جديد ($versionName) — اضغط للتحديث",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "إخفاء",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onUpdateNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val release = state.availableRelease ?: return
    val downloading = state.downloadProgress != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OneUiCardDark,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = OneUiBlueBright
            )
        },
        title = {
            Text(
                text = "يتوفر تحديث جديد",
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "الإصدار الحالي: ${state.currentVersion}\nالإصدار الجديد: ${release.versionName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (release.notes.isNotBlank()) {
                    Text(
                        text = release.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier
                            .heightIn(max = 160.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
                if (downloading) {
                    val progress = state.downloadProgress ?: 0
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        color = OneUiBlue,
                        trackColor = OneUiCardElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_download_progress")
                    )
                    Text(
                        text = "جارٍ التنزيل... $progress%",
                        style = MaterialTheme.typography.labelMedium,
                        color = OneUiBlueBright
                    )
                }
                UpdateStatusText(state.status)
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                enabled = !downloading,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                modifier = Modifier.testTag("update_now_button")
            ) {
                Text(if (state.readyToInstall) "تثبيت الآن" else "تحديث الآن")
            }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) {
                    Text("لاحقاً", color = TextSecondary)
                }
            }
        }
    )
}

@Composable
fun UpdateSettingsCard(
    state: UpdateUiState,
    onCheck: () -> Unit,
    onSaveToken: (String) -> Unit,
    onClearToken: () -> Unit,
    onOpenDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var showTokenPlain by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = OneUiCardDark,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, OneUiBorderSubtle),
        modifier = modifier.fillMaxWidth()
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
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = OneUiBlueBright
                )
                Text(
                    text = "تحديثات التطبيق",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            Text(
                text = "الإصدار الحالي: ${state.currentVersion}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.testTag("current_version_text")
            )

            if (state.maskedToken != null) {
                Surface(
                    color = OneUiCardElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "رمز GitHub: ${state.maskedToken}",
                            style = MaterialTheme.typography.labelMedium,
                            color = AiEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearToken) {
                            Text("حذف", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("رمز GitHub للتحديثات (للمستودع الخاص)") },
                placeholder = { Text("github_pat_...", color = TextMuted) },
                singleLine = true,
                visualTransformation = if (showTokenPlain) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showTokenPlain = !showTokenPlain }) {
                        Icon(
                            imageVector = if (showTokenPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "إظهار أو إخفاء الرمز",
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
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = OneUiBlueBright,
                    unfocusedLabelColor = TextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("github_token_input")
            )

            if (tokenInput.isNotBlank()) {
                FilledTonalButton(
                    onClick = {
                        onSaveToken(tokenInput)
                        tokenInput = ""
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = OneUiBlueContainer,
                        contentColor = OneUiBlueBright
                    ),
                    modifier = Modifier.testTag("save_github_token_button")
                ) {
                    Text("حفظ الرمز")
                }
            }

            Button(
                onClick = onCheck,
                enabled = !state.isChecking && state.downloadProgress == null,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = OneUiBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("check_updates_button")
            ) {
                if (state.isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text("التحقق من وجود تحديثات")
                }
            }

            state.downloadProgress?.let { progress ->
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = OneUiBlue,
                    trackColor = OneUiCardElevated,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "جارٍ التنزيل... $progress%",
                    style = MaterialTheme.typography.labelMedium,
                    color = OneUiBlueBright
                )
            }

            if (state.availableRelease != null && !state.showUpdateDialog && state.downloadProgress == null) {
                TextButton(onClick = onOpenDialog) {
                    Text(
                        text = "تحديث إلى ${state.availableRelease.versionName}",
                        color = OneUiBlueBright
                    )
                }
            }

            UpdateStatusText(state.status)
        }
    }
}

@Composable
private fun UpdateStatusText(status: UpdateStatus) {
    when (status) {
        is UpdateStatus.Info -> Text(
            text = status.message,
            style = MaterialTheme.typography.bodySmall,
            color = AiEmerald
        )
        is UpdateStatus.Error -> Text(
            text = status.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
        UpdateStatus.Idle -> Unit
    }
}
