package com.spendsnap.app

import androidx.compose.ui.window.ComposeUIViewController
import com.spendsnap.app.backup.IosDriveBackupController
import com.spendsnap.app.data.DatabaseDriverFactory
import com.spendsnap.app.data.SqlDelightExpenseRepository
import com.spendsnap.app.presentation.SpendSnapStateHolder
import com.spendsnap.app.voice.IosVoiceInputController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val driver = DatabaseDriverFactory().createDriver()
    val repository = SqlDelightExpenseRepository(driver = driver)
    val voiceController = IosVoiceInputController()
    val driveBackupController = IosDriveBackupController()
    val stateHolder = SpendSnapStateHolder(
        repository = repository,
        voiceController = voiceController,
        driveBackupController = driveBackupController,
        scope = scope
    )

    return ComposeUIViewController {
        SpendSnapApp(stateHolder = stateHolder)
    }
}
