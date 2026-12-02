// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R

internal fun launchGnhFilePicker(
    context: Context,
    launcher: ActivityResultLauncher<Intent>,
    onGnhFilesMissing: () -> Unit,
) {
    val targetPackage = GnhFilesBridgeClient.findInstalledGnhFilesPackage(context)
    val pickIntent = GnhFilesBridgeClient.buildPickFileIntent(targetPackage)
    val canResolveTarget = targetPackage != null && pickIntent.resolveActivity(context.packageManager) != null
    if (!canResolveTarget) {
        onGnhFilesMissing()
        return
    }
    runCatching { launcher.launch(pickIntent) }
        .onFailure { onGnhFilesMissing() }
}

internal fun launchSystemDocumentPicker(
    context: Context,
    launcher: ActivityResultLauncher<Intent>,
) {
    val fallbackIntent = GnhFilesBridgeClient.buildPickFileIntent(null)
    runCatching { launcher.launch(fallbackIntent) }
        .onFailure { Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show() }
}

@Composable
internal fun GnhFilesInstallSuggestionBanner(
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    accentColor: Color,
    fontFamily: FontFamily? = null,
    onInstallClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.quick_search_gnh_files_install_banner),
                color = contentColor,
                fontSize = 12.sp,
                fontFamily = fontFamily,
                modifier = Modifier.weight(1f),
            )
            CompactActionPill(
                label = stringResource(R.string.quick_search_gnh_files_install_cta),
                containerColor = accentColor.copy(alpha = 0.16f),
                contentColor = contentColor,
                borderColor = accentColor.copy(alpha = 0.45f),
                fontFamily = fontFamily,
                onClick = onInstallClick,
            )
            Text(
                text = "×",
                color = contentColor.copy(alpha = 0.7f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun GnhFilesInstallPromptDialog(
    onInstallClick: () -> Unit,
    onUseSystemPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quick_search_gnh_files_install_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.quick_search_gnh_files_install_message))
            }
        },
        confirmButton = {
            Button(
                onClick = onInstallClick,
                colors = ButtonDefaults.buttonColors(),
            ) {
                Text(stringResource(R.string.quick_search_gnh_files_install_cta))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onUseSystemPicker) {
                    Text(stringResource(R.string.quick_search_gnh_files_use_system))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.quick_search_gnh_files_later))
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContactActionPills(
    uriOrPath: String?,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    fontFamily: FontFamily? = null,
    modifier: Modifier = Modifier,
) {
    val target = uriOrPath?.trim().orEmpty()
    val isMail = target.startsWith("mailto:", ignoreCase = true)
    val isTel = target.startsWith("tel:", ignoreCase = true)
    if (!isMail && !isTel) return

    val context = LocalContext.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isMail) {
            CompactActionPill(
                label = stringResource(R.string.quick_search_action_email),
                containerColor = containerColor,
                contentColor = contentColor,
                borderColor = borderColor,
                fontFamily = fontFamily,
                onClick = { StorageAccess.sendEmail(context, target) },
            )
        } else {
            CompactActionPill(
                label = stringResource(R.string.quick_search_action_call),
                containerColor = containerColor,
                contentColor = contentColor,
                borderColor = borderColor,
                fontFamily = fontFamily,
                onClick = { StorageAccess.dialPhone(context, target) },
            )
            CompactActionPill(
                label = stringResource(R.string.quick_search_action_sms),
                containerColor = containerColor,
                contentColor = contentColor,
                borderColor = borderColor,
                fontFamily = fontFamily,
                onClick = { StorageAccess.sendSms(context, target) },
            )
        }
    }
}

@Composable
internal fun CompactActionPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    fontFamily: FontFamily? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = fontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
