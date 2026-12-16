package com.local.cnapt9.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.local.cnapt9.data.CallLogRepository
import com.local.cnapt9.data.SchemaInspectorData
import com.local.cnapt9.data.UnsavedCallLogRow
import com.local.cnapt9.util.DiagnosticsFormatter
import com.local.cnapt9.util.PermissionAndServiceStatus
import com.local.cnapt9.util.PhoneNormalizer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SchemaInspectorScreen(
    status: PermissionAndServiceStatus,
    inspector: SchemaInspectorData,
    customColumn: String?,
    unmaskDiagnostics: Boolean,
    onBack: () -> Unit,
    onRescanCallLog: () -> Unit,
    onRequestReadCallLog: () -> Unit,
    onRequestReadContacts: () -> Unit,
    onRequestCallPhone: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSelectCustomColumn: (String?) -> Unit,
    onToggleUnmask: (Boolean) -> Unit,
    buildReport: () -> String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = "Schema Inspector & Setup",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    IconButton(onClick = onRescanCallLog) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Rescan call log"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Permission & Service Checklist
            item {
                SectionCard(title = "Permissions & Capture Sources") {
                    ChecklistRow(
                        title = "READ_CALL_LOG (Source A)",
                        subtitle = "Scans CallLog.Calls & vendor CNAP columns",
                        isReady = status.hasReadCallLog,
                        actionLabel = "Grant",
                        onAction = onRequestReadCallLog
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    ChecklistRow(
                        title = "READ_CONTACTS (Badge Check)",
                        subtitle = "Cross-checks Saved Contact vs Unsaved CNAP",
                        isReady = status.hasReadContacts,
                        actionLabel = "Grant",
                        onAction = onRequestReadContacts
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    ChecklistRow(
                        title = "CALL_PHONE (Direct Call)",
                        subtitle = "Optional; falls back to ACTION_DIAL if missing",
                        isReady = status.hasCallPhone,
                        actionLabel = "Grant",
                        onAction = onRequestCallPhone
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    ChecklistRow(
                        title = "Call Screening Role (Source B)",
                        subtitle = if (status.isCallScreeningRoleAvailable) {
                            "Captures live Telecom callerDisplayName (never blocks calls)"
                        } else {
                            "RoleManager unavailable on this ROM — use Notification fallback"
                        },
                        isReady = status.isCallScreeningRoleHeld,
                        actionLabel = if (status.isCallScreeningRoleAvailable) "Enable" else null,
                        onAction = onRequestCallScreeningRole
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    ChecklistRow(
                        title = "Call Notification Listener (Source C)",
                        subtitle = "Fallback for OEM dialer notifications when CNAP is hidden",
                        isReady = status.isNotificationListenerEnabled,
                        actionLabel = "Settings",
                        onAction = onOpenNotificationSettings
                    )
                }
            }

            // 2. Custom CNAP Column Picker & Provider Probe
            item {
                SectionCard(title = "CNAP Column Override & Probe") {
                    CustomColumnPicker(
                        detectedColumns = inspector.detectedColumns,
                        selectedColumn = customColumn,
                        onSelect = onSelectCustomColumn
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "content://logs/call Probe: ${inspector.logsProviderStatus}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (inspector.logsProviderColumns.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "logs/call cols: ${inspector.logsProviderColumns.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!inspector.syncError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sync notice: ${inspector.syncError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onRescanCallLog,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rescan Now")
                        }
                        Button(
                            onClick = {
                                val report = buildReport()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("CNAP Diagnostics Report", report))
                                scope.launch {
                                    snackbarHostState.showSnackbar("Diagnostics report copied to clipboard")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Report")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unmask numbers & names (Test Mode)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Masked by default in schema rows and copied diagnostics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = unmaskDiagnostics,
                            onCheckedChange = onToggleUnmask
                        )
                    }
                }
            }

            // 3. CallLog Schema Dump (All Columns)
            item {
                SectionCard(title = "CallLog.Calls Schema (${inspector.detectedColumns.size} columns)") {
                    if (inspector.detectedColumns.isEmpty()) {
                        Text(
                            text = if (status.hasReadCallLog) {
                                "No columns detected yet. Tap Rescan Now."
                            } else {
                                "Grant READ_CALL_LOG to inspect device CallLog columns."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            inspector.detectedColumns.forEach { col ->
                                val isRecognized = col.lowercase(Locale.ROOT) in CallLogRepository.RECOGNIZED_CNAP_COLUMNS ||
                                    (customColumn != null && col.equals(customColumn, ignoreCase = true))
                                AssistChip(
                                    onClick = { onSelectCustomColumn(col) },
                                    label = {
                                        Text(
                                            text = col,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    },
                                    colors = if (isRecognized) {
                                        AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    } else {
                                        AssistChipDefaults.assistChipColors()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 4. 5 Most Recent Unsaved Rows
            item {
                Text(
                    text = "Recent Unsaved CallLog Rows (${inspector.recentUnsavedRows.size}/5)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (inspector.recentUnsavedRows.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Text(
                            text = "No recent unsaved call rows available to inspect.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(inspector.recentUnsavedRows) { index, row ->
                    UnsavedRowCard(
                        index = index + 1,
                        row = row,
                        customColumn = customColumn,
                        unmask = unmaskDiagnostics
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String,
    isReady: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (isReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (isReady) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer
            ) {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else if (actionLabel != null) {
            OutlinedButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomColumnPicker(
    detectedColumns: List<String>,
    selectedColumn: String?,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayLabel = selectedColumn ?: "Auto (cnap_name > asserted > name > bname...)"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = displayLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text("Pick Custom CNAP Column") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Auto (Priority Order)") },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            detectedColumns.forEach { col ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = col,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    onClick = {
                        onSelect(col)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun UnsavedRowCard(
    index: Int,
    row: UnsavedCallLogRow,
    customColumn: String?,
    unmask: Boolean
) {
    val numberText = if (unmask) row.rawNumber else PhoneNormalizer.maskNumber(row.rawNumber)
    val timeText = if (row.timestamp > 0L) {
        SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date(row.timestamp))
    } else {
        "Unknown time"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Row #$index • $numberText • $timeText",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            for ((col, valStr) in row.nonNullColumns) {
                val displayVal = DiagnosticsFormatter.formatValueForDisplay(
                    columnName = col,
                    rawValue = valStr,
                    customColumn = customColumn,
                    unmask = unmask
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp)
                ) {
                    Text(
                        text = "$col: ",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = displayVal,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
