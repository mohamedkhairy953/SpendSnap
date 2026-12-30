package com.spendsnap.app.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidDriveBackupController(
    private val context: Context,
    private val launchCreateDocument: (suggestedName: String, onUri: (Uri?) -> Unit) -> Unit,
    private val launchOpenDocument: (onUri: (Uri?) -> Unit) -> Unit
) : DriveBackupController {

    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    override val state: StateFlow<BackupState> = _state.asStateFlow()

    override val platformHint: String =
        "Choose Google Drive in the system picker to save or restore your JSON backup."

    override fun exportBackupToDrive(suggestedFileName: String, jsonContent: String) {
        _state.value = BackupState.InProgress("Opening Google Drive picker...")
        launchCreateDocument(suggestedFileName) { uri ->
            if (uri == null) {
                _state.value = BackupState.Idle
                return@launchCreateDocument
            }
            try {
                context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                    stream.write(jsonContent.toByteArray(Charsets.UTF_8))
                    stream.flush()
                } ?: error("Unable to open destination file.")

                val name = resolveDisplayName(uri) ?: suggestedFileName
                _state.value = BackupState.BackupSaved(name)
            } catch (e: Exception) {
                _state.value = BackupState.Error("Backup failed: ${e.message ?: "could not write file"}")
            }
        }
    }

    override fun importBackupFromDrive() {
        _state.value = BackupState.InProgress("Opening Google Drive picker...")
        launchOpenDocument { uri ->
            if (uri == null) {
                _state.value = BackupState.Idle
                return@launchOpenDocument
            }
            try {
                val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Unable to read selected backup file.")

                val name = resolveDisplayName(uri) ?: "Drive backup"
                _state.value = BackupState.RestoreContentLoaded(content, name)
            } catch (e: Exception) {
                _state.value = BackupState.Error("Restore failed: ${e.message ?: "could not read file"}")
            }
        }
    }

    override fun clearState() {
        _state.value = BackupState.Idle
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
