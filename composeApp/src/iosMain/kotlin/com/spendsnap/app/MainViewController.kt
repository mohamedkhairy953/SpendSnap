package com.spendsnap.app

import androidx.compose.ui.window.ComposeUIViewController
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
    val stateHolder = SpendSnapStateHolder(
        repository = repository,
        voiceController = voiceController,
        scope = scope
    )

    return ComposeUIViewController {
        SpendSnapApp(stateHolder = stateHolder)
    }
}
