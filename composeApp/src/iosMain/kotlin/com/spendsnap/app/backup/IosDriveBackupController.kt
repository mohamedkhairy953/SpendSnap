package com.spendsnap.app.backup

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
class IosDriveBackupController : DriveBackupController {

    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    override val state: StateFlow<BackupState> = _state.asStateFlow()

    override val platformHint: String =
        "Choose Google Drive or iCloud Drive in the Files picker to save or restore your JSON backup."

    private var activeDelegate: PickerDelegate? = null

    override fun exportBackupToDrive(suggestedFileName: String, jsonContent: String) {
        dispatch_async(dispatch_get_main_queue()) {
            try {
                val tempPath = "${NSTemporaryDirectory()}$suggestedFileName"
                val fileUrl = NSURL.fileURLWithPath(tempPath)
                @Suppress("CAST_NEVER_SUCCEEDS")
                val nsString = jsonContent as NSString
                val written = nsString.writeToURL(
                    url = fileUrl,
                    atomically = true,
                    encoding = NSUTF8StringEncoding,
                    error = null
                )
                if (!written) {
                    _state.value = BackupState.Error("Could not prepare backup file.")
                    return@dispatch_async
                }

                val presenter = topViewController()
                if (presenter == null) {
                    _state.value = BackupState.Error("No active screen available to open Drive picker.")
                    return@dispatch_async
                }

                val delegate = PickerDelegate(
                    onPicked = { urls ->
                        val pickedName = urls.firstOrNull()?.lastPathComponent ?: suggestedFileName
                        _state.value = BackupState.BackupSaved(pickedName)
                        activeDelegate = null
                    },
                    onCancelled = {
                        _state.value = BackupState.Idle
                        activeDelegate = null
                    }
                )
                activeDelegate = delegate

                val picker = UIDocumentPickerViewController(
                    forExportingURLs = listOf(fileUrl),
                    asCopy = true
                )
                picker.delegate = delegate
                _state.value = BackupState.InProgress("Opening Drive picker...")
                presenter.presentViewController(picker, animated = true, completion = null)
            } catch (e: Exception) {
                _state.value = BackupState.Error("Backup failed: ${e.message ?: "unknown error"}")
            }
        }
    }

    override fun importBackupFromDrive() {
        dispatch_async(dispatch_get_main_queue()) {
            try {
                val presenter = topViewController()
                if (presenter == null) {
                    _state.value = BackupState.Error("No active screen available to open Drive picker.")
                    return@dispatch_async
                }

                val delegate = PickerDelegate(
                    onPicked = { urls ->
                        val url = urls.firstOrNull()
                        if (url == null) {
                            _state.value = BackupState.Idle
                            activeDelegate = null
                            return@PickerDelegate
                        }
                        val accessed = url.startAccessingSecurityScopedResource()
                        try {
                            val text = NSString.stringWithContentsOfURL(
                                url = url,
                                encoding = NSUTF8StringEncoding,
                                error = null
                            )
                            if (text != null) {
                                val name = url.lastPathComponent ?: "Drive backup"
                                _state.value = BackupState.RestoreContentLoaded(text, name)
                            } else {
                                _state.value = BackupState.Error("Could not read selected backup file.")
                            }
                        } finally {
                            if (accessed) {
                                url.stopAccessingSecurityScopedResource()
                            }
                            activeDelegate = null
                        }
                    },
                    onCancelled = {
                        _state.value = BackupState.Idle
                        activeDelegate = null
                    }
                )
                activeDelegate = delegate

                val picker = UIDocumentPickerViewController(
                    forOpeningContentTypes = listOf(UTTypeJSON),
                    asCopy = true
                )
                picker.delegate = delegate
                _state.value = BackupState.InProgress("Opening Drive picker...")
                presenter.presentViewController(picker, animated = true, completion = null)
            } catch (e: Exception) {
                _state.value = BackupState.Error("Restore failed: ${e.message ?: "unknown error"}")
            }
        }
    }

    override fun clearState() {
        _state.value = BackupState.Idle
    }

    private fun topViewController(): UIViewController? {
        var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (controller?.presentedViewController != null) {
            controller = controller.presentedViewController
        }
        return controller
    }

    private class PickerDelegate(
        private val onPicked: (List<NSURL>) -> Unit,
        private val onCancelled: () -> Unit
    ) : NSObject(), UIDocumentPickerDelegateProtocol {

        override fun documentPicker(
            controller: UIDocumentPickerViewController,
            didPickDocumentsAtURLs: List<*>
        ) {
            val urls = didPickDocumentsAtURLs.filterIsInstance<NSURL>()
            onPicked(urls)
        }

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
            onCancelled()
        }
    }
}
