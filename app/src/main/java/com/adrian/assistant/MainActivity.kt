package com.adrian.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianRoutineStore
import com.adrian.assistant.core.AdrianVoice
import com.adrian.assistant.core.PendingStep
import com.adrian.assistant.core.RoutineRunner
import com.adrian.assistant.core.RoutineScheduler
import com.adrian.assistant.core.StepTracker
import com.adrian.assistant.core.WakeSettings
import com.adrian.assistant.core.configureAppCheck
import com.adrian.assistant.screen.ScreenCaptureService
import com.adrian.assistant.ui.AdrianAppearance
import com.adrian.assistant.ui.AdrianRoot
import com.adrian.assistant.ui.RootActions

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_PICK_FOLDER = "com.adrian.assistant.PICK_FOLDER"
        const val ACTION_RUN_ROUTINE = "com.adrian.assistant.RUN_ROUTINE"
    }

    private lateinit var brain: AdrianBrain
    private lateinit var folderPicker: ActivityResultLauncher<Uri?>
    private lateinit var permissionsLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var projectionLauncher: ActivityResultLauncher<Intent>


    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            AdrianVoice.isSpeaking()) {
            AdrianVoice.stopSpeaking()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before setContent, ViewModels, or any Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        AdrianAppearance.init(this)
        AdrianHub.assistantName = WakeSettings.wakeName(this)
        AdrianVoice.init(this)
        brain = AdrianBrain.get(this)
        StepTracker.get(this).start()

        folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                brain.addRoot(uri)
                val q = AdrianHub.folderQuery
                AdrianHub.folderQuery = null
                brain.reindexFiles(announce = true, thenSearch = q)
            }
        }
        permissionsLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
        projectionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                ContextCompat.startForegroundService(this, ScreenCaptureService.startIntent(this, result.resultCode, data))
            } else {
                Toast.makeText(this, "Screen sharing was not allowed.", Toast.LENGTH_SHORT).show()
            }
        }

        requestMissingPermissions(automatic = true)
        brain.reindexFiles(announce = false)
        handleIntent(intent)

        setContent {
            AdrianRoot(
                RootActions(
                    chooseFolder = { folderPicker.launch(null) },
                    requestPermissions = { requestMissingPermissions(automatic = false) },
                    startAssistant = { startAssistant() },
                    stopAssistant = { AdrianAssistantService.stop(this) },
                    startScreenShare = {
                        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        projectionLauncher.launch(mgr.createScreenCaptureIntent())
                    },
                    stopScreenShare = { ScreenCaptureService.stop(this) }
                )
            )
        }
        // Allowed because ADRIAN is on screen: the user opted in under Wake & Automation.
        if (WakeSettings.autoStart(this) && permissionGranted(Manifest.permission.RECORD_AUDIO)) AdrianAssistantService.start(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() { super.onStart(); AdrianHub.activityVisible = true }
    override fun onStop() { AdrianHub.activityVisible = false; super.onStop() }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_PICK_FOLDER) folderPicker.launch(null)
        if (intent?.action == ACTION_RUN_ROUTINE) {
            val name = intent.getStringExtra(RoutineScheduler.EXTRA_ROUTINE)
            val routine = AdrianRoutineStore.get(this).all().firstOrNull { it.name == name }
            AdrianHub.screen = "routines"
            if (routine != null) {
                AdrianHub.updatePending(PendingStep("Scheduled routine “${routine.name}” is ready. Run its ${routine.commands.size} step(s)?", "Run routine") { RoutineRunner.run(this, routine) })
            }
        }
    }

    private fun startAssistant() {
        if (!permissionGranted(Manifest.permission.RECORD_AUDIO)) {
            requestMissingPermissions(automatic = false)
            Toast.makeText(this, "Allow the microphone, then tap again.", Toast.LENGTH_LONG).show()
            return
        }
        if (!AdrianAssistantService.start(this)) {
            Toast.makeText(this, "Couldn't start ADRIAN. Check microphone permission.", Toast.LENGTH_LONG).show()
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "For the floating bubble, allow display over other apps in More → Voice & Language.", Toast.LENGTH_LONG).show()
        }
    }

    private fun permissionGranted(p: String) =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun requestMissingPermissions(automatic: Boolean) {
        val prefs = getSharedPreferences("adrian_preferences", MODE_PRIVATE)
        val asks = prefs.getInt("permission_asks", 0)
        if (automatic && asks >= 2) return
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        val missing = wanted.filter { !permissionGranted(it) }
        if (missing.isEmpty()) return
        if (automatic) prefs.edit().putInt("permission_asks", asks + 1).apply()
        permissionsLauncher.launch(missing.toTypedArray())
    }
}
