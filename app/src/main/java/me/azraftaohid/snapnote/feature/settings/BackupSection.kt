package me.azraftaohid.snapnote.feature.settings

import android.content.res.Resources
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.data.backup.BackupOperation
import me.azraftaohid.snapnote.core.data.backup.BackupScope
import me.azraftaohid.snapnote.core.data.backup.ImportMode
import me.azraftaohid.snapnote.core.data.backup.ImportPreview
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber

@Composable
internal fun BackupSection(
    operation: BackupOperation,
    isBusy: Boolean,
    onExportSettings: () -> Unit,
    onExportAll: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val busyStatusText =
        when (operation) {
            BackupOperation.Exporting -> stringResource(R.string.backup_status_exporting)
            BackupOperation.Inspecting -> stringResource(R.string.backup_status_inspecting)
            BackupOperation.Importing -> stringResource(R.string.backup_status_importing)
            BackupOperation.Idle, is BackupOperation.AwaitingConfirm -> null
        }

    SettingsSectionCard(
        title = stringResource(R.string.settings_section_backup),
        modifier = Modifier.testTag("section_backup"),
    ) {
        if (busyStatusText != null) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .semantics(mergeDescendants = true) {
                            stateDescription = busyStatusText
                        },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = ShutterAmber,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = busyStatusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ShutterAmber,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BackupActionButton(
                icon = Icons.Default.CloudUpload,
                title = stringResource(R.string.backup_export_settings),
                subtitle = null,
                enabled = !isBusy,
                busyStateDescription = busyStatusText,
                testTag = "export_settings_button",
                onClick = onExportSettings,
            )

            BackupActionButton(
                icon = Icons.Default.FolderZip,
                title = stringResource(R.string.backup_export_all),
                subtitle = stringResource(R.string.backup_export_all_subtitle),
                enabled = !isBusy,
                busyStateDescription = busyStatusText,
                testTag = "export_all_button",
                onClick = onExportAll,
            )

            BackupActionButton(
                icon = Icons.Default.CloudDownload,
                title = stringResource(R.string.backup_import),
                subtitle = null,
                enabled = !isBusy,
                busyStateDescription = busyStatusText,
                testTag = "import_backup_button",
                onClick = onImportBackup,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.backup_unencrypted_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupActionButton(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    enabled: Boolean,
    busyStateDescription: String?,
    testTag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .semantics {
                    if (busyStateDescription != null) {
                        stateDescription = busyStateDescription
                    }
                }.testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = if (enabled) 0.14f else 0.06f)),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) ShutterAmber else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun BackupImportDialogs(
    operation: BackupOperation,
    importMode: ImportMode,
    restoreSettings: Boolean,
    showReplaceAllConfirm: Boolean,
    isSubmittingImport: Boolean,
    onImportModeSelected: (ImportMode) -> Unit,
    onRestoreSettingsToggled: (Boolean) -> Unit,
    onImportConfirmed: () -> Unit,
    onImportCancelled: () -> Unit,
    onReplaceAllConfirmed: () -> Unit,
    onReplaceAllCancelled: () -> Unit,
) {
    if (isSubmittingImport) return
    val pending = operation as? BackupOperation.AwaitingConfirm ?: return
    val preview = pending.preview

    if (showReplaceAllConfirm) {
        val message =
            if (preview.existingSnapCount > 0) {
                pluralStringResource(
                    R.plurals.backup_replace_all_dialog_message,
                    preview.existingSnapCount,
                    preview.existingSnapCount,
                )
            } else {
                stringResource(R.string.backup_replace_all_dialog_message_empty)
            }

        SettingsConfirmDialog(
            title = stringResource(R.string.backup_replace_all_dialog_title),
            message = message,
            cancelLabel = stringResource(R.string.cancel_action),
            confirmLabel = stringResource(R.string.backup_replace_all_confirm_action),
            confirmColor = CoralAlert,
            cancelTestTag = "cancel_replace_all_button",
            confirmTestTag = "confirm_replace_all_button",
            dialogTestTag = "replace_all_confirm_dialog",
            onDismiss = onReplaceAllCancelled,
            onConfirm = onReplaceAllConfirmed,
        )
        return
    }

    when (preview.scope) {
        BackupScope.CONFIG -> {
            SettingsConfirmDialog(
                title = stringResource(R.string.backup_import_config_dialog_title),
                message = stringResource(R.string.backup_import_config_dialog_message),
                cancelLabel = stringResource(R.string.cancel_action),
                confirmLabel = stringResource(R.string.backup_restore_confirm_action),
                confirmColor = ShutterAmber,
                cancelTestTag = "cancel_import_button",
                confirmTestTag = "confirm_import_button",
                dialogTestTag = "import_confirm_dialog",
                onDismiss = onImportCancelled,
                onConfirm = onImportConfirmed,
            )
        }

        BackupScope.FULL -> {
            FullImportConfirmDialog(
                preview = preview,
                importMode = importMode,
                restoreSettings = restoreSettings,
                onImportModeSelected = onImportModeSelected,
                onRestoreSettingsToggled = onRestoreSettingsToggled,
                onConfirm = onImportConfirmed,
                onDismiss = onImportCancelled,
            )
        }
    }
}

@Composable
private fun FullImportConfirmDialog(
    preview: ImportPreview,
    importMode: ImportMode,
    restoreSettings: Boolean,
    onImportModeSelected: (ImportMode) -> Unit,
    onRestoreSettingsToggled: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("import_confirm_dialog"),
        containerColor = ObsidianSurface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = stringResource(R.string.backup_import_full_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.backup_import_preview_snaps, preview.snapCount, preview.snapCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    if (preview.duplicateCount > 0) {
                        Text(
                            text =
                                pluralStringResource(
                                    R.plurals.backup_import_preview_duplicates,
                                    preview.duplicateCount,
                                    preview.duplicateCount,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ImportModeOptionRow(
                    title = stringResource(R.string.backup_import_mode_merge_title),
                    subtitle = stringResource(R.string.backup_import_mode_merge_subtitle),
                    selected = importMode == ImportMode.MERGE,
                    testTag = "import_mode_merge",
                    onClick = { onImportModeSelected(ImportMode.MERGE) },
                )

                ImportModeOptionRow(
                    title = stringResource(R.string.backup_import_mode_replace_title),
                    subtitle = stringResource(R.string.backup_import_mode_replace_subtitle),
                    selected = importMode == ImportMode.REPLACE_ALL,
                    testTag = "import_mode_replace",
                    onClick = { onImportModeSelected(ImportMode.REPLACE_ALL) },
                )

                SettingSwitchRow(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.backup_import_restore_settings_title),
                    subtitle = stringResource(R.string.backup_import_restore_settings_subtitle),
                    checked = restoreSettings,
                    testTag = "import_restore_settings_switch",
                    onCheckedChange = onRestoreSettingsToggled,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_import_button"),
            ) {
                Text(
                    text = stringResource(R.string.cancel_action),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_import_button"),
            ) {
                Text(
                    text = stringResource(R.string.backup_import_confirm_action),
                    color = if (importMode == ImportMode.REPLACE_ALL) CoralAlert else ShutterAmber,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

@Composable
private fun ImportModeOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) ShutterAmber else Color(0xFF2B3142)
    val bgColor = if (selected) Color(0xFF281D12) else ObsidianElevated

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bgColor)
                .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = onClick,
                ).padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = ShutterAmber),
        )
    }
}

internal fun formatBackupMessage(
    resources: Resources,
    message: BackupMessage,
): String =
    when (message) {
        BackupMessage.ExportedSettings ->
            resources.getString(R.string.backup_exported_settings_snackbar)

        is BackupMessage.ExportedFull ->
            resources.getQuantityString(R.plurals.backup_exported_full_snackbar, message.snapCount, message.snapCount)

        BackupMessage.ExportedFullEmpty ->
            resources.getString(R.string.backup_exported_full_empty_snackbar)

        is BackupMessage.ImportedSnaps ->
            if (message.skippedCount > 0) {
                val importedPart =
                    resources.getQuantityString(
                        R.plurals.backup_imported_count_part,
                        message.importedCount,
                        message.importedCount,
                    )
                val skippedPart =
                    resources.getQuantityString(
                        R.plurals.backup_skipped_count_part,
                        message.skippedCount,
                        message.skippedCount,
                    )
                resources.getString(R.string.backup_imported_with_skipped_format, importedPart, skippedPart)
            } else {
                resources.getQuantityString(
                    R.plurals.backup_imported_snaps_snackbar,
                    message.importedCount,
                    message.importedCount,
                )
            }

        is BackupMessage.AllSnapsAlreadyPresent ->
            resources.getQuantityString(
                R.plurals.backup_all_snaps_present_snackbar,
                message.skippedCount,
                message.skippedCount,
            )

        BackupMessage.SettingsRestored ->
            resources.getString(R.string.backup_settings_restored_snackbar)

        is BackupMessage.PartialSettingsFailed ->
            resources.getString(R.string.backup_partial_settings_failed_snackbar)

        is BackupMessage.Error ->
            when (message.kind) {
                BackupErrorKind.NOT_A_BACKUP -> resources.getString(R.string.backup_error_not_a_backup_snackbar)
                BackupErrorKind.UNSUPPORTED_VERSION -> resources.getString(R.string.backup_error_unsupported_version_snackbar)
                BackupErrorKind.INVALID_DATA -> resources.getString(R.string.backup_error_invalid_data_snackbar)
                BackupErrorKind.LIMIT_EXCEEDED -> resources.getString(R.string.backup_error_limit_exceeded_snackbar)
                BackupErrorKind.BUSY -> resources.getString(R.string.backup_error_busy_snackbar)
                BackupErrorKind.LAUNCH_FAILED -> resources.getString(R.string.backup_error_launch_failed_snackbar)
                BackupErrorKind.GENERIC -> resources.getString(R.string.backup_error_generic_snackbar)
            }
    }
