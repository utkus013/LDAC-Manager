package com.ldacmanager.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.ldacmanager.android.bluetooth.ChooserGate
import androidx.compose.runtime.*
import com.ldacmanager.android.ui.*
import com.ldacmanager.android.ui.theme.LDACManagerTheme
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants

class MainActivity : ComponentActivity() {

    private val chooser = ChooserGate()
    private lateinit var viewModel: MainViewModel

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            viewModel.permissionResult(granted)
        }

    private val associationLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            viewModel.associationResult(result.resultCode == RESULT_OK)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(this)[
            MainViewModel::class.java
        ]

        enableEdgeToEdge()

        setContent {
            val repository = remember { UiPreferencesRepository(applicationContext) }
            var preferences by remember { mutableStateOf<UiPreferences?>(null) }
            LaunchedEffect(repository) { preferences = repository.load() }
            val settings = preferences ?: return@setContent
            LDACManagerTheme(settings.dark(isSystemInDarkTheme()), settings.dynamicColors, settings.pureBlack) {
                Pages(settings) { updated ->
                    preferences = updated
                    repository.save(updated)
                }
            }
        }
    }

    @Composable
    private fun Pages(settings: UiPreferences, update: (UiPreferences) -> Unit) {
        val state by viewModel.state.collectAsState()
        var page by rememberSaveable { mutableStateOf(Page.MAIN) }
        val holder = rememberSaveableStateHolder()
        val view = LocalView.current
        val host = remember { SnackbarHostState() }
        val origin = page
        val back = { if (page == origin && origin != Page.MAIN) page = origin.parent }
        val progress = remember { mutableFloatStateOf(0f) }
        InternalBack(origin, progress, back)

        fun feedback(changed: Boolean) {
            if (feedbackEnabled(settings.haptics, changed)) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        val grant = { permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
        val appSettings = {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)))
        }
        val refresh = {
            if (viewModel.state.value.requestRefresh(viewModel::refresh)) feedback(true)
        }
        LaunchedEffect(page, state.message) {
            if (page == Page.SETTINGS || page == Page.PRIVACY) state.message?.let {
                host.showSnackbar(it, withDismissAction = true)
                viewModel.clearMessage()
            }
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalBackProgress provides progress) {
                holder.SaveableStateProvider(page.name) {
                    when (page) {
                        Page.MAIN -> ManagerScreen(
                            state = state,
                            onPermission = grant,
                            onSettings = appSettings,
                            onRefresh = refresh,
                            onAssociate = { address ->
                                val request = chooser.begin()
                                viewModel.associate(address, chooser, request) { sender ->
                                    if (lifecycle.currentState == Lifecycle.State.RESUMED &&
                                        !isFinishing && !isDestroyed
                                    ) {
                                        associationLauncher.launch(
                                            IntentSenderRequest.Builder(sender).build()
                                        )
                                    }
                                }
                            },
                            onQuality = { address, quality ->
                                val current = state.devices.firstOrNull { it.address == address }?.codec?.quality
                                viewModel.applyQuality(address, quality)
                                feedback(current != quality)
                            },
                            onAutomatic = { address, enabled ->
                                viewModel.setAutomatic(address, enabled)
                                feedback(true)
                            },
                            onOpenSettings = { page = Page.SETTINGS },
                            onDismissMessage = viewModel::clearMessage
                        )
                        Page.SETTINGS -> SettingsScreen(settings, state, {
                            update(it)
                            feedback(it.haptics && it != settings)
                        }, { page = it }, refresh, back, host)
                        Page.DIAGNOSTICS -> {
                            val logs by viewModel.logs.collectAsState()
                            DiagnosticsScreen(logs, back, viewModel::clearLogs)
                        }
                        Page.ABOUT -> AboutScreen(back, host)
                        Page.PRIVACY -> PrivacyScreen(state.hasBluetoothPermission, grant, appSettings, back, host)
                    }
                }
            }
        }
    }

    override fun onPause() {
        chooser.invalidate()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()

        if (::viewModel.isInitialized) {
            viewModel.refresh()
        }
    }
}

internal val LocalBackProgress = compositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

@Composable
internal fun InternalBack(page: Page, progress: MutableFloatState, back: () -> Unit) {
    if (page == Page.MAIN) return
    val owner = LocalLifecycleOwner.current
    val dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
    val commit by rememberUpdatedState(back)
    // Scope each callback to its source page. A button press after a gesture
    // must work independently of the previous gesture's progress stream.
    DisposableEffect(owner, dispatcher, page) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                progress.floatValue = backEvent.progress
            }

            override fun handleOnBackCancelled() {
                progress.floatValue = 0f
            }

            override fun handleOnBackPressed() {
                progress.floatValue = 0f
                commit()
            }
        }
        dispatcher.addCallback(owner, callback)
        onDispose {
            callback.remove()
            progress.floatValue = 0f
        }
    }
}
