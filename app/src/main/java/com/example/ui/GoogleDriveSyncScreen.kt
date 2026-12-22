package com.example.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DocumentEntity
import com.example.processor.PdfQuality
import com.example.sync.GoogleDriveSyncManager
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleDriveSyncScreen(
    viewModel: HomeViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val settings by viewModel.driveSettings.collectAsState()
    val syncUiState by viewModel.driveSyncState.collectAsState()
    val documents by viewModel.allDocumentsUnfiltered.collectAsState()

    var showDisconnectDialog by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }
    var pendingSyncAfterConnect by remember { mutableStateOf(false) }
    var pendingDocIdToSync by remember { mutableStateOf<Long?>(null) }
    var pendingAllowMobileDataOverride by remember { mutableStateOf(false) }
    var showMobileDataPromptForDocId by remember { mutableStateOf<Long?>(null) }
    var showMobileDataPromptForAll by remember { mutableStateOf(false) }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val data = activityResult.data
        if (activityResult.resultCode == Activity.RESULT_OK && data != null) {
            try {
                val result = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(data)
                val accessToken = result.accessToken
                if (!accessToken.isNullOrBlank()) {
                    val docToSync = pendingDocIdToSync
                    val syncAllAfter = pendingSyncAfterConnect
                    val allowMobileOverride = pendingAllowMobileDataOverride
                    pendingDocIdToSync = null
                    pendingSyncAfterConnect = false
                    pendingAllowMobileDataOverride = false
                    coroutineScope.launch {
                        isConnecting = true
                        viewModel.completeDriveConnection(accessToken)
                        isConnecting = false
                        when {
                            docToSync != null -> viewModel.syncSingleDocumentWithToken(
                                docToSync,
                                accessToken,
                                allowMobileDataOverride = allowMobileOverride
                            )
                            syncAllAfter -> viewModel.syncAllDocumentsWithToken(
                                accessToken,
                                allowMobileDataOverride = allowMobileOverride
                            )
                        }
                    }
                } else {
                    isConnecting = false
                    pendingSyncAfterConnect = false
                    pendingDocIdToSync = null
                    pendingAllowMobileDataOverride = false
                    Toast.makeText(context, "Authorization did not return an access token", Toast.LENGTH_SHORT).show()
                }
            } catch (e: ApiException) {
                isConnecting = false
                pendingSyncAfterConnect = false
                pendingDocIdToSync = null
                pendingAllowMobileDataOverride = false
                Toast.makeText(context, "Google authorization failed (${e.statusCode})", Toast.LENGTH_LONG).show()
            }
        } else {
            isConnecting = false
            pendingSyncAfterConnect = false
            pendingDocIdToSync = null
            pendingAllowMobileDataOverride = false
        }
    }

    fun startGoogleDriveAuthorization(
        syncImmediatelyAfter: Boolean = false,
        allowMobileDataOverride: Boolean = false
    ) {
        if (!GoogleDriveSyncManager.isNetworkAvailable(context)) {
            Toast.makeText(context, "No internet connection. Please connect and try again.", Toast.LENGTH_SHORT).show()
            return
        }
        if (syncImmediatelyAfter && settings.wifiOnly && !allowMobileDataOverride && !GoogleDriveSyncManager.isOnWifi(context)) {
            showMobileDataPromptForAll = true
            return
        }
        isConnecting = true
        pendingSyncAfterConnect = syncImmediatelyAfter
        pendingAllowMobileDataOverride = allowMobileDataOverride
        coroutineScope.launch {
            try {
                val authResult = GoogleDriveSyncManager.authorizeSilentlyOrPromptResult(context)
                if (authResult.hasResolution() && authResult.pendingIntent != null) {
                    val intentSenderRequest = IntentSenderRequest.Builder(
                        authResult.pendingIntent!!.intentSender
                    ).build()
                    authLauncher.launch(intentSenderRequest)
                } else {
                    val accessToken = authResult.accessToken
                    if (!accessToken.isNullOrBlank()) {
                        viewModel.completeDriveConnection(accessToken)
                        if (syncImmediatelyAfter) {
                            viewModel.syncAllDocumentsWithToken(
                                accessToken,
                                allowMobileDataOverride = allowMobileDataOverride
                            )
                        }
                    } else {
                        Toast.makeText(context, "Unable to authorize Google Drive", Toast.LENGTH_SHORT).show()
                    }
                    isConnecting = false
                    pendingSyncAfterConnect = false
                    pendingAllowMobileDataOverride = false
                }
            } catch (e: ApiException) {
                isConnecting = false
                pendingSyncAfterConnect = false
                pendingAllowMobileDataOverride = false
                val msg = if (e.statusCode == 10) {
                    "Google Drive authorization is not yet verified for this APK signature. Ensure this build is installed from a verified OAuth client."
                } else {
                    "Unable to connect Google Drive (code ${e.statusCode})"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                isConnecting = false
                pendingSyncAfterConnect = false
                pendingAllowMobileDataOverride = false
                Toast.makeText(context, "Unable to connect: ${e.message ?: "Unknown error"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun startSingleDocumentSync(docId: Long, allowMobileDataOverride: Boolean = false) {
        if (!GoogleDriveSyncManager.isNetworkAvailable(context)) {
            Toast.makeText(context, "No internet connection. Please connect and try again.", Toast.LENGTH_SHORT).show()
            return
        }
        if (settings.wifiOnly && !allowMobileDataOverride && !GoogleDriveSyncManager.isOnWifi(context)) {
            showMobileDataPromptForDocId = docId
            return
        }
        coroutineScope.launch {
            try {
                val authResult = GoogleDriveSyncManager.authorizeSilentlyOrPromptResult(context)
                if (authResult.hasResolution() && authResult.pendingIntent != null) {
                    pendingDocIdToSync = docId
                    pendingSyncAfterConnect = false
                    pendingAllowMobileDataOverride = allowMobileDataOverride
                    authLauncher.launch(
                        IntentSenderRequest.Builder(authResult.pendingIntent!!.intentSender).build()
                    )
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        viewModel.syncSingleDocumentWithToken(
                            docId,
                            token,
                            allowMobileDataOverride = allowMobileDataOverride
                        )
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Unable to sync: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val syncedCount = remember(documents) { documents.count { it.syncStatus == "SYNCED" } }
    val networkLabel = remember(syncUiState.isSyncing, settings.wifiOnly, settings.isConnected) {
        GoogleDriveSyncManager.getConnectionTypeLabel(context)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.drive_sync_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("drive_sync_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Account Connection Hero Card
            item {
                Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                    if (!settings.isConnected) {
                        ConnectDriveHeroCard(
                            isConnecting = isConnecting,
                            onConnectClick = { startGoogleDriveAuthorization(syncImmediatelyAfter = false) }
                        )
                    } else {
                        ConnectedAccountCard(
                            accountName = settings.accountName,
                            accountEmail = settings.accountEmail,
                            syncedCount = syncedCount,
                            totalCount = documents.size,
                            lastSyncTimeMillis = settings.lastSyncTimeMillis,
                            networkLabel = networkLabel,
                            onDisconnectClick = { showDisconnectDialog = true }
                        )
                    }
                }
            }

            // 2. Sync Status Banner / Progress (when syncing or error occurred)
            if (syncUiState.isSyncing || !syncUiState.errorMessage.isNullOrBlank()) {
                item {
                    Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (syncUiState.isSyncing) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                }
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                if (syncUiState.isSyncing) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = syncUiState.progressMessage ?: "Syncing documents to Google Drive…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (syncUiState.totalItems > 0) {
                                        LinearProgressIndicator(
                                            progress = { (syncUiState.completedItems.toFloat() / syncUiState.totalItems.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = syncUiState.errorMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (syncUiState.needsReauth) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = { startGoogleDriveAuthorization(syncImmediatelyAfter = true) },
                                            modifier = Modifier.testTag("reconnect_drive_button")
                                        ) {
                                            Text("Reconnect & Sync")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Sync Controls Card (visible once connected)
            if (settings.isConnected) {
                item {
                    Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.drive_sync_settings),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                // Auto-Sync Toggle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.CloudSync,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.auto_sync_label),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Automatically upload new and updated scans",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = settings.autoSyncEnabled,
                                        onCheckedChange = { enabled ->
                                            viewModel.setDriveAutoSync(enabled)
                                            if (enabled && documents.any { it.syncStatus != "SYNCED" }) {
                                                startGoogleDriveAuthorization(syncImmediatelyAfter = true)
                                            }
                                        },
                                        modifier = Modifier.testTag("auto_sync_switch")
                                    )
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                // Wi-Fi Only Toggle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.Wifi,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.wifi_only_label),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = if (settings.wifiOnly) {
                                                    "Wi-Fi only — mobile data paused"
                                                } else {
                                                    "Syncing over Wi-Fi and mobile data"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = settings.wifiOnly,
                                        onCheckedChange = { viewModel.setDriveWifiOnly(it) },
                                        modifier = Modifier.testTag("wifi_only_switch")
                                    )
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                Text(
                                    text = "Upload PDF Quality",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))

                                PdfQuality.entries.forEach { quality ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { viewModel.setDriveUploadQuality(quality) }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        RadioButton(
                                            selected = settings.uploadQualityName == quality.name,
                                            onClick = { viewModel.setDriveUploadQuality(quality) }
                                        )
                                        Text(
                                            text = quality.label,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = { startGoogleDriveAuthorization(syncImmediatelyAfter = true) },
                                    enabled = !syncUiState.isSyncing && documents.isNotEmpty(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("sync_now_button")
                                ) {
                                    if (syncUiState.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Syncing…", fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Default.Sync, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.sync_all_now), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Privacy Note Card
            item {
                Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Private & secure: PaperScan only accesses PDFs it creates inside your personal \"PaperScan\" Drive folder. No API keys or manual setup required.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // 5. Per-Document Sync Status List
            if (settings.isConnected && documents.isNotEmpty()) {
                item {
                    Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                        Text(
                            text = "Documents (${documents.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                items(documents, key = { it.id }) { doc ->
                    Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                        DocumentSyncRow(
                            document = doc,
                            isGlobalSyncing = syncUiState.isSyncing,
                            onSyncSingle = { startSingleDocumentSync(doc.id) }
                        )
                    }
                }
            }
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            title = { Text("Disconnect Google Drive?") },
            text = {
                Text("Your local scans and PDFs already backed up in Google Drive will remain safe. PaperScan will stop syncing until you reconnect.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectDialog = false
                        viewModel.disconnectGoogleDrive()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_disconnect_drive_button")
                ) {
                    Text("Disconnect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showMobileDataPromptForAll || showMobileDataPromptForDocId != null) {
        val targetDocId = showMobileDataPromptForDocId
        AlertDialog(
            onDismissRequest = {
                showMobileDataPromptForAll = false
                showMobileDataPromptForDocId = null
            },
            title = { Text("Sync over Mobile Data?") },
            text = {
                Text("Wi-Fi Only is turned on and you're currently on mobile data. Sync now using mobile data, or turn off Wi-Fi Only to always allow mobile data.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMobileDataPromptForAll = false
                        showMobileDataPromptForDocId = null
                        if (targetDocId != null) {
                            startSingleDocumentSync(targetDocId, allowMobileDataOverride = true)
                        } else {
                            startGoogleDriveAuthorization(syncImmediatelyAfter = true, allowMobileDataOverride = true)
                        }
                    },
                    modifier = Modifier.testTag("sync_mobile_data_once_button")
                ) {
                    Text("Sync Now")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showMobileDataPromptForAll = false
                        showMobileDataPromptForDocId = null
                        viewModel.setDriveWifiOnly(false)
                        if (targetDocId != null) {
                            startSingleDocumentSync(targetDocId, allowMobileDataOverride = true)
                        } else {
                            startGoogleDriveAuthorization(syncImmediatelyAfter = true, allowMobileDataOverride = true)
                        }
                    },
                    modifier = Modifier.testTag("always_allow_mobile_data_button")
                ) {
                    Text("Always Allow")
                }
            }
        )
    }
}

@Composable
private fun ConnectDriveHeroCard(
    isConnecting: Boolean,
    onConnectClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Back up scans to Google Drive",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Keep every scanned PDF safe in your personal Drive",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SetupStepRow(number = "1", title = "Connect your Google account", subtitle = "Choose your personal Google account")
                SetupStepRow(number = "2", title = "Grant Drive permission", subtitle = "Access limited to the PaperScan folder")
                SetupStepRow(number = "3", title = "Enable sync", subtitle = "Auto-backup or sync anytime in one tap")

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onConnectClick,
                    enabled = !isConnecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("connect_drive_button")
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Connecting…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.CloudQueue, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.connect_google_account), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupStepRow(number: String, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ConnectedAccountCard(
    accountName: String?,
    accountEmail: String?,
    syncedCount: Int,
    totalCount: Int,
    lastSyncTimeMillis: Long,
    networkLabel: String,
    onDisconnectClick: () -> Unit
) {
    val lastSyncText = remember(lastSyncTimeMillis) {
        if (lastSyncTimeMillis <= 0L) "Not synced yet"
        else SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(lastSyncTimeMillis))
    }
    val initial = (accountName?.firstOrNull() ?: accountEmail?.firstOrNull() ?: 'G').uppercaseChar().toString()

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = accountName ?: "Google Account",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = accountEmail ?: "Connected to Google Drive",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Connected",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "My Drive / ${GoogleDriveSyncManager.DRIVE_FOLDER_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "$syncedCount of $totalCount synced",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Last sync: $lastSyncText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Network: $networkLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onDisconnectClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("disconnect_drive_button")
                ) {
                    Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Disconnect", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun DocumentSyncRow(
    document: DocumentEntity,
    isGlobalSyncing: Boolean,
    onSyncSingle: () -> Unit
) {
    val (statusIcon, statusTint, statusLabel) = when (document.syncStatus) {
        "SYNCED" -> Triple(Icons.Default.CloudDone, MaterialTheme.colorScheme.primary, "Synced")
        "SYNCING" -> Triple(Icons.Default.CloudSync, MaterialTheme.colorScheme.tertiary, "Syncing…")
        "ERROR" -> Triple(Icons.Default.CloudOff, MaterialTheme.colorScheme.error, "Failed")
        else -> Triple(Icons.Default.CloudQueue, MaterialTheme.colorScheme.onSurfaceVariant, "Not synced")
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                statusIcon,
                contentDescription = statusLabel,
                tint = statusTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${document.pageCount} ${if (document.pageCount == 1) "page" else "pages"} • $statusLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onSyncSingle,
                enabled = !isGlobalSyncing && document.syncStatus != "SYNCING",
                modifier = Modifier.testTag("sync_doc_button_${document.id}")
            ) {
                Icon(
                    Icons.Default.CloudUpload,
                    contentDescription = "Sync ${document.title}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
