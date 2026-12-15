package me.azraftaohid.snapnote.feature.settings

import android.content.res.Resources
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmberContainer
import me.azraftaohid.snapnote.core.designsystem.StudioHairlineDivider
import me.azraftaohid.snapnote.core.designsystem.StudioSectionGroup
import me.azraftaohid.snapnote.core.designsystem.TextMutedDark
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark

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

    StudioSectionGroup(
        eyebrow = stringResource(R.string.settings_section_backup),
        modifier =
            Modifier
                .widthIn(max = 640.dp)
                .testTag("section_backup"),
    ) {
        if (busyStatusText != null) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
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
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = busyStatusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ShutterAmber,
                )
            }
            StudioHairlineDivider()
        }

        SettingsActionRow(
            icon = Icons.Default.CloudUpload,
            title = stringResource(R.string.backup_export_settings),
            enabled = !isBusy,
            busyStateDescription = busyStatusText,
            testTag = "export_settings_button",
            onClick = onExportSettings,
        )
        StudioHairlineDivider()
        SettingsActionRow(
            icon = Icons.Default.FolderZip,
            title = stringResource(R.string.backup_export_all),
            subtitle = stringResource(R.string.backup_export_all_subtitle),
            enabled = !isBusy,
            busyStateDescription = busyStatusText,
            testTag = "export_all_button",
            onClick = onExportAll,
        )
        StudioHairlineDivider()
        SettingsActionRow(
            icon = Icons.Default.CloudDownload,
            title = stringResource(R.string.backup_import),
            enabled = !isBusy,
            busyStateDescription = busyStatusText,
            testTag = "import_backup_button",
            onClick = onImportBackup,
        )
        StudioHairlineDivider()
        Text(
            text = stringResource(R.string.backup_unencrypted_notice),
            style = MaterialTheme.typography.bodySmall,
            color = TextMutedDark,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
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
        modifier = SettingsDialogModifier.testTag("import_confirm_dialog"),
        containerColor = ObsidianElevated,
        titleContentColor = TextPrimaryDark,
        textContentColor = TextSecondaryDark,
        shape = SettingsDialogShape,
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
                        color = TextPrimaryDark,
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
                            color = TextSecondaryDark,
                        )
                    }
                }

                // One radio group so TalkBack announces "1 of 2" across the import modes.
                Column(
                    modifier = Modifier.selectableGroup().testTag("import_mode_group"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                }

                SettingSwitchRow(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.backup_import_restore_settings_title),
                    subtitle = stringResource(R.string.backup_import_restore_settings_subtitle),
                    checked = restoreSettings,
                    testTag = "import_restore_settings_switch",
                    onCheckedChange = onRestoreSettingsToggled,
                    horizontalPadding = 4.dp,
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
                    color = TextSecondaryDark,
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
    val borderColor = if (selected) ShutterAmber else HairlineBorder
    val bgColor = if (selected) ShutterAmberContainer else ObsidianSurfaceVariant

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
                color = TextPrimaryDark,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = TextSecondaryDark,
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
