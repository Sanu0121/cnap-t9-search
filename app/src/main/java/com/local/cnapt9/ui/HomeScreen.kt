package com.local.cnapt9.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.CallLog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.cnapt9.data.db.CapturedCallerEntity
import com.local.cnapt9.data.db.DisplayBadge
import com.local.cnapt9.search.T9Matcher
import com.local.cnapt9.util.SystemStatusHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onQueryChange: (String) -> Unit,
    onAppendDialKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearQuery: () -> Unit,
    onToggleKeyboardMode: (Boolean) -> Unit,
    onToggleDialpad: (Boolean) -> Unit,
    onSelectFilter: (CallerFilter) -> Unit,
    onRescanCallLog: () -> Unit,
    onEditLocalName: (String, String?) -> Unit,
    onRequestCallLogPermission: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onOpenInspector: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var expandedNumber by rememberSaveable { mutableStateOf<String?>(null) }
    var editTarget by remember { mutableStateOf<CapturedCallerEntity?>(null) }
    var liveTipDismissed by rememberSaveable { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.isQwertyMode) {
        if (state.isQwertyMode) {
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    val needsSetupBadge = !state.status.hasReadCallLog ||
        (!state.status.isCallScreeningRoleHeld && !state.status.isNotificationListenerEnabled)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "CNAP T9 Search",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        val subtitle = if (!state.status.hasReadCallLog) {
                            "Offline companion • Call log permission needed"
                        } else {
                            "${state.unsavedCnapCount} unsaved CNAP • ${state.allCount} callers"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(onClick = onRescanCallLog) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan call log"
                            )
                        }
                    }
                    IconButton(onClick = onOpenInspector) {
                        if (needsSetupBadge) {
                            BadgedBox(badge = { Badge() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Schema Inspector & Setup"
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Schema Inspector & Setup"
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!state.isQwertyMode && !state.isDialpadExpanded) {
                ExtendedFloatingActionButton(
                    onClick = { onToggleDialpad(true) },
                    icon = { Icon(Icons.Rounded.Dialpad, contentDescription = null) },
                    text = { Text("Dialpad") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(if (state.isQwertyMode) Modifier.imePadding() else Modifier)
        ) {
            // Top search bar with T9 / QWERTY toggle
            SearchHeaderBar(
                query = state.query,
                isQwertyMode = state.isQwertyMode,
                focusRequester = focusRequester,
                onQueryChange = onQueryChange,
                onClearQuery = onClearQuery,
                onToggleKeyboardMode = onToggleKeyboardMode,
                onSearchAction = {
                    val target = resolvePrimaryDialTarget(state)
                    if (target != null) {
                        SystemStatusHelper.placeCall(context, target.first)
                    }
                }
            )

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.filter == CallerFilter.ALL,
                    onClick = { onSelectFilter(CallerFilter.ALL) },
                    label = { Text("${CallerFilter.ALL.label} (${state.allCount})") }
                )
                FilterChip(
                    selected = state.filter == CallerFilter.UNSAVED_ONLY,
                    onClick = { onSelectFilter(CallerFilter.UNSAVED_ONLY) },
                    label = { Text("${CallerFilter.UNSAVED_ONLY.label} (${state.unsavedCount})") }
                )
                FilterChip(
                    selected = state.filter == CallerFilter.SAVED,
                    onClick = { onSelectFilter(CallerFilter.SAVED) },
                    label = { Text("${CallerFilter.SAVED.label} (${state.savedCount})") }
                )
            }

            // Optional non-blocking setup cards
            if (!state.status.hasReadCallLog) {
                SetupPromptBanner(
                    message = "Allow Call Log access so CNAP T9 Search can index unsaved caller names.",
                    actionLabel = "Grant Access",
                    onAction = onRequestCallLogPermission,
                    onDismiss = null
                )
            } else if (!state.status.isCallScreeningRoleHeld &&
                !state.status.isNotificationListenerEnabled &&
                !liveTipDismissed
            ) {
                SetupPromptBanner(
                    message = "Enable Call Screening to capture future CNAP caller names automatically.",
                    actionLabel = if (state.status.isCallScreeningRoleAvailable) "Enable" else "Setup",
                    onAction = {
                        if (state.status.isCallScreeningRoleAvailable) {
                            onRequestCallScreeningRole()
                        } else {
                            onOpenInspector()
                        }
                    },
                    onDismiss = { liveTipDismissed = true }
                )
            }

            // Live-filtered results list
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.results.isEmpty()) {
                    item(key = "empty_state") {
                        EmptySearchState(
                            query = state.query,
                            hasPermission = state.status.hasReadCallLog,
                            onDirectCall = { number ->
                                SystemStatusHelper.placeCall(context, number)
                            }
                        )
                    }
                } else {
                    items(
                        items = state.results,
                        key = { it.caller.normalizedNumber }
                    ) { item ->
                        val isExpanded = expandedNumber == item.caller.normalizedNumber
                        CallerResultRow(
                            result = item,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedNumber = if (isExpanded) null else item.caller.normalizedNumber
                            },
                            onCall = {
                                SystemStatusHelper.placeCall(context, item.caller.displayNumber)
                            },
                            onWhatsApp = {
                                if (!SystemStatusHelper.openWhatsApp(context, item.caller.displayNumber)) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("No app found to open WhatsApp link")
                                    }
                                }
                            },
                            onCopy = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Phone Number", item.caller.displayNumber))
                                scope.launch {
                                    snackbarHostState.showSnackbar("Copied ${item.caller.displayNumber}")
                                }
                            },
                            onEditName = {
                                editTarget = item.caller
                            },
                            onSaveToContacts = {
                                if (!SystemStatusHelper.openSaveToContacts(
                                        context,
                                        item.caller.displayNumber,
                                        item.caller.effectiveName
                                    )
                                ) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("No Contacts app found")
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Collapsible Bottom T9 Dialpad
            AnimatedVisibility(
                visible = !state.isQwertyMode && state.isDialpadExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val dialTarget = remember(state.query, state.results) {
                    resolvePrimaryDialTarget(state)
                }
                T9Dialpad(
                    query = state.query,
                    callTargetLabel = dialTarget?.second,
                    onKeyClick = onAppendDialKey,
                    onBackspace = onBackspace,
                    onClearAll = onClearQuery,
                    onCollapse = { onToggleDialpad(false) },
                    onCallClick = {
                        val numberToCall = dialTarget?.first
                        if (!numberToCall.isNullOrBlank()) {
                            SystemStatusHelper.placeCall(context, numberToCall)
                        } else if (state.results.isNotEmpty()) {
                            onQueryChange(state.results.first().caller.displayNumber)
                        }
                    }
                )
            }
        }
    }

    editTarget?.let { target ->
        EditLocalNameDialog(
            caller = target,
            onDismiss = { editTarget = null },
            onSave = { updatedName ->
                onEditLocalName(target.normalizedNumber, updatedName)
                editTarget = null
            }
        )
    }
}

@Composable
private fun SearchHeaderBar(
    query: String,
    isQwertyMode: Boolean,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onToggleKeyboardMode: (Boolean) -> Unit,
    onSearchAction: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isQwertyMode) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Type name or number...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                } else {
                    if (query.isEmpty()) {
                        Text(
                            text = "T9 search (e.g. 3232327)...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = query,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClearQuery,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            FilledTonalButton(
                onClick = { onToggleKeyboardMode(!isQwertyMode) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(
                    imageVector = if (isQwertyMode) Icons.Rounded.Dialpad else Icons.Rounded.Keyboard,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isQwertyMode) "T9" else "ABC",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SetupPromptBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallerResultRow(
    result: CallerSearchResult,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onCopy: () -> Unit,
    onEditName: () -> Unit,
    onSaveToContacts: () -> Unit
) {
    val caller = result.caller
    val effectiveName = caller.effectiveName
    val badge = caller.displayBadge
    val highlightBg = MaterialTheme.colorScheme.primaryContainer
    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onCall,
                onLongClick = onToggleExpand
            ),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = if (isExpanded) 2.dp else 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar
                CallerAvatar(name = effectiveName, badge = badge)
                Spacer(modifier = Modifier.width(12.dp))

                // Main info
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val titleText = if (!effectiveName.isNullOrBlank()) {
                            buildHighlightedText(
                                text = effectiveName,
                                indices = result.match?.nameHighlightIndices.orEmpty(),
                                highlightBg = highlightBg,
                                highlightFg = highlightFg
                            )
                        } else {
                            AnnotatedString(caller.displayNumber)
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        SourceChip(badge = badge)
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CallTypeIcon(callType = caller.lastCallType)

                        val subtitleText = if (!effectiveName.isNullOrBlank()) {
                            buildHighlightedText(
                                text = caller.displayNumber,
                                indices = result.match?.numberHighlightIndices.orEmpty(),
                                highlightBg = highlightBg,
                                highlightFg = highlightFg
                            )
                        } else {
                            AnnotatedString("No CNAP name")
                        }

                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (caller.callCount > 1) {
                            Text(
                                text = "(${caller.callCount})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val relTime = formatRelativeTime(caller.lastCallTimestamp)
                        if (relTime.isNotEmpty()) {
                            Text(
                                text = "• $relTime",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse actions" else "Expand actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RowActionButton(Icons.Rounded.Call, "Call", onCall)
                        RowActionButton(Icons.AutoMirrored.Rounded.Chat, "WhatsApp", onWhatsApp)
                        RowActionButton(Icons.Rounded.ContentCopy, "Copy", onCopy)
                        RowActionButton(Icons.Rounded.Edit, "Edit Name", onEditName)
                        RowActionButton(Icons.Rounded.PersonAdd, "Save Contact", onSaveToContacts)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun CallerAvatar(name: String?, badge: DisplayBadge) {
    val (bg, fg) = when (badge) {
        DisplayBadge.CNAP -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        DisplayBadge.CAPTURED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        DisplayBadge.CONTACT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        DisplayBadge.UNSAVED -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val initial = name?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
private fun SourceChip(badge: DisplayBadge) {
    val (bg, fg) = when (badge) {
        DisplayBadge.CNAP -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        DisplayBadge.CAPTURED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        DisplayBadge.CONTACT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        DisplayBadge.UNSAVED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = badge.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CallTypeIcon(callType: Int) {
    val (icon, tint, desc) = when (callType) {
        CallLog.Calls.OUTGOING_TYPE -> Triple(
            Icons.AutoMirrored.Rounded.CallMade,
            MaterialTheme.colorScheme.primary,
            "Outgoing"
        )
        CallLog.Calls.MISSED_TYPE -> Triple(
            Icons.AutoMirrored.Rounded.CallMissed,
            MaterialTheme.colorScheme.error,
            "Missed"
        )
        CallLog.Calls.REJECTED_TYPE,
        CallLog.Calls.BLOCKED_TYPE -> Triple(
            Icons.Rounded.PhoneDisabled,
            MaterialTheme.colorScheme.error,
            "Rejected"
        )
        else -> Triple(
            Icons.AutoMirrored.Rounded.CallReceived,
            MaterialTheme.colorScheme.tertiary,
            "Incoming"
        )
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = Modifier.size(14.dp)
    )
}

@Composable
private fun EmptySearchState(
    query: String,
    hasPermission: Boolean,
    onDirectCall: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                !hasPermission -> "Call Log permission is not granted yet."
                query.isBlank() -> "No callers indexed yet."
                else -> "No matching caller for \"$query\""
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                !hasPermission -> "Tap Grant Access above or open Settings to enable historical scanning and live capture."
                query.isBlank() -> "Sync your call log or wait for your next incoming CNAP call."
                else -> "Try another T9 sequence, switch to ABC mode, or dial directly."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val digitsCount = query.count { it in '0'..'9' }
        if (digitsCount >= 3) {
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(onClick = { onDirectCall(query) }) {
                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Call $query")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun T9Dialpad(
    query: String,
    callTargetLabel: String?,
    onKeyClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCollapse: () -> Unit,
    onCallClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            // Collapse handle bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCollapse)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "T9 Dialpad",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse dialpad",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            val rows = listOf(
                listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                listOf("*" to "", "0" to "+", "#" to "")
            )

            rows.forEach { rowKeys ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowKeys.forEach { (digit, letters) ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onKeyClick(digit)
                                    },
                                    onLongClick = {
                                        if (digit == "0") {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onKeyClick("+")
                                        }
                                    }
                                ),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = digit,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 22.sp
                                )
                                if (letters.isNotEmpty()) {
                                    Text(
                                        text = letters,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom action bar: Clear / Call / Backspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text("Clear")
                        }
                    }
                }

                Button(
                    onClick = onCallClick,
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = callTargetLabel ?: "Call",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            enabled = query.isNotEmpty(),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBackspace()
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClearAll()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Backspace (long press to clear)",
                        tint = if (query.isNotEmpty()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditLocalNameDialog(
    caller: CapturedCallerEntity,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit
) {
    var text by remember(caller.normalizedNumber) {
        mutableStateOf(caller.localOverrideName ?: caller.effectiveName ?: "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Local Name") },
        text = {
            Column {
                Text(
                    text = caller.displayNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Local display name") },
                    placeholder = { Text("Leave blank to revert to CNAP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (!caller.localOverrideName.isNullOrBlank()) {
                    TextButton(onClick = { onSave(null) }) {
                        Text("Reset")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

private fun resolvePrimaryDialTarget(state: HomeUiState): Pair<String, String>? {
    val q = state.query.trim()
    if (q.isEmpty()) {
        val top = state.results.firstOrNull()?.caller ?: return null
        val label = top.effectiveName ?: top.displayNumber
        return top.displayNumber to label
    }

    val topResult = state.results.firstOrNull()
    val looksLikeFullPhone = q.startsWith("+") || q.startsWith("*") || q.startsWith("#") ||
        (q.count { it in '0'..'9' } >= 10 && topResult?.match?.tier != T9Matcher.MatchTier.EXACT_PREFIX_NAME)

    if (looksLikeFullPhone) {
        return q to q
    }
    if (topResult != null) {
        val label = topResult.caller.effectiveName ?: topResult.caller.displayNumber
        return topResult.caller.displayNumber to label
    }
    return if (q.count { it in '0'..'9' } >= 3) q to q else null
}

private fun buildHighlightedText(
    text: String,
    indices: List<Int>,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString {
    if (indices.isEmpty()) return AnnotatedString(text)
    val indexSet = indices.toHashSet()
    return buildAnnotatedString {
        append(text)
        for (idx in text.indices) {
            if (idx in indexSet) {
                addStyle(
                    style = SpanStyle(
                        background = highlightBg,
                        color = highlightFg,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    start = idx,
                    end = idx + 1
                )
            }
        }
    }
}

private fun formatRelativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    if (diff < 0L) return "Just now"

    val minutes = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / 86_400_000L
    return when {
        minutes < 1L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L -> "${hours}h ago"
        days == 1L -> "Yesterday"
        days < 7L -> "${days}d ago"
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(timestamp))
    }
}
