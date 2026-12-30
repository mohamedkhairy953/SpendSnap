package com.spendsnap.app

import android.Manifest
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.spendsnap.app.backup.AndroidDriveBackupController
import com.spendsnap.app.data.DatabaseDriverFactory
import com.spendsnap.app.data.SqlDelightExpenseRepository
import com.spendsnap.app.presentation.SpendSnapStateHolder
import com.spendsnap.app.voice.AndroidVoiceInputController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class MainActivity : ComponentActivity() {

    private var pendingPermissionCallback: ((Boolean) -> Unit)? = null
    private var pendingCreateDocCallback: ((Uri?) -> Unit)? = null
    private var pendingOpenDocCallback: ((Uri?) -> Unit)? = null

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingPermissionCallback?.invoke(granted)
        pendingPermissionCallback = null
    }

    private val createBackupDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        pendingCreateDocCallback?.invoke(uri)
        pendingCreateDocCallback = null
    }

    private val openBackupDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingOpenDocCallback?.invoke(uri)
        pendingOpenDocCallback = null
    }

    private lateinit var appScope: CoroutineScope
    private lateinit var voiceController: AndroidVoiceInputController
    private lateinit var stateHolder: SpendSnapStateHolder

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        val driver = DatabaseDriverFactory(applicationContext).createDriver()
        val repository = SqlDelightExpenseRepository(driver = driver)
        voiceController = AndroidVoiceInputController(
            context = applicationContext,
            requestAudioPermission = { onResult ->
                pendingPermissionCallback = onResult
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        )
        val driveBackupController = AndroidDriveBackupController(
            context = applicationContext,
            launchCreateDocument = { suggestedName, onUri ->
                pendingCreateDocCallback = onUri
                createBackupDocumentLauncher.launch(suggestedName)
            },
            launchOpenDocument = { onUri ->
                pendingOpenDocCallback = onUri
                openBackupDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        )
        stateHolder = SpendSnapStateHolder(
            repository = repository,
            voiceController = voiceController,
            driveBackupController = driveBackupController,
            scope = appScope
        )

        setContent {
            SpendSnapApp(stateHolder = stateHolder)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voiceController.release()
        appScope.cancel()
    }
}
