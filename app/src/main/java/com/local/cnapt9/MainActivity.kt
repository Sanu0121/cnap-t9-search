package com.local.cnapt9

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.cnapt9.ui.HomeScreen
import com.local.cnapt9.ui.MainViewModel
import com.local.cnapt9.ui.SchemaInspectorScreen
import com.local.cnapt9.ui.theme.CnapT9Theme
import com.local.cnapt9.util.SystemStatusHelper

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as CnapT9App
        MainViewModel.Factory(applicationContext, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CnapT9Theme {
                var showInspector by rememberSaveable { mutableStateOf(false) }

                val homeState by viewModel.homeState.collectAsStateWithLifecycle()
                val inspectorData by viewModel.inspectorData.collectAsStateWithLifecycle()
                val customColumn by viewModel.customCnapColumn.collectAsStateWithLifecycle()
                val unmaskDiagnostics by viewModel.unmaskDiagnostics.collectAsStateWithLifecycle()
                val status by viewModel.status.collectAsStateWithLifecycle()

                // Refresh permissions & rescan when returning from Settings or system dialogs
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshStatusAndSync()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    viewModel.refreshStatusAndSync()
                }

                val roleLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    viewModel.refreshStatusAndSync()
                }

                val requestCallScreeningRole = {
                    val intent = SystemStatusHelper.createCallScreeningRoleIntent(this)
                    if (intent != null) {
                        roleLauncher.launch(intent)
                    }
                }

                BackHandler(enabled = showInspector) {
                    showInspector = false
                }

                if (showInspector) {
                    SchemaInspectorScreen(
                        status = status,
                        inspector = inspectorData,
                        customColumn = customColumn,
                        unmaskDiagnostics = unmaskDiagnostics,
                        onBack = { showInspector = false },
                        onRescanCallLog = { viewModel.rescanCallLog() },
                        onRequestReadCallLog = {
                            permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                        },
                        onRequestReadContacts = {
                            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        },
                        onRequestCallPhone = {
                            permissionLauncher.launch(Manifest.permission.CALL_PHONE)
                        },
                        onRequestCallScreeningRole = requestCallScreeningRole,
                        onOpenNotificationSettings = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        onSelectCustomColumn = { col -> viewModel.onSelectCustomColumn(col) },
                        onToggleUnmask = { unmask -> viewModel.onToggleUnmaskDiagnostics(unmask) },
                        buildReport = { viewModel.buildDiagnosticsReport() }
                    )
                } else {
                    HomeScreen(
                        state = homeState,
                        onQueryChange = viewModel::onQueryChange,
                        onAppendDialKey = viewModel::onAppendDialKey,
                        onBackspace = viewModel::onBackspace,
                        onClearQuery = viewModel::onClearQuery,
                        onToggleKeyboardMode = viewModel::onToggleKeyboardMode,
                        onToggleDialpad = viewModel::onToggleDialpad,
                        onSelectFilter = viewModel::onSelectFilter,
                        onRescanCallLog = viewModel::rescanCallLog,
                        onEditLocalName = viewModel::onEditLocalName,
                        onRequestCallLogPermission = {
                            permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                        },
                        onRequestCallScreeningRole = requestCallScreeningRole,
                        onOpenInspector = { showInspector = true }
                    )
                }
            }
        }
    }
}
