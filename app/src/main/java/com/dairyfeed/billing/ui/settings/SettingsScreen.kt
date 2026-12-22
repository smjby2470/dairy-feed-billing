package com.dairyfeed.billing.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.backup.*
import com.dairyfeed.billing.printer.PrinterPaperWidth
import com.dairyfeed.billing.printer.ThermalPrinterManager
import com.dairyfeed.billing.security.PinLockManager
import com.dairyfeed.billing.ui.i18n.AppLanguage
import com.dairyfeed.billing.ui.theme.StatusColors
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SettingsScreen(
    shopName: String, onShopNameChange: (String) -> Unit,
    language: AppLanguage, onLanguageChange: (AppLanguage) -> Unit,
    isDarkMode: Boolean, onDarkModeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupManager = remember { DriveBackupManager(context) }
    val printerManager = remember { ThermalPrinterManager(context) }
    val pinManager = remember { PinLockManager(context) }

    var statusInfo by remember { mutableStateOf(backupManager.getStatusInfo()) }
    var isBusy by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var driveBackups by remember { mutableStateOf<List<DriveBackupFile>>(emptyList()) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var confirmRestoreTarget by remember { mutableStateOf<DriveBackupFile?>(null) }
    var paperWidth by remember { mutableStateOf(printerManager.getSavedPaperWidth()) }
    var savedPrinterAddr by remember { mutableStateOf(printerManager.getSavedPrinterAddress()) }
    var pinEnabled by remember { mutableStateOf(pinManager.isPinEnabled()) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var shopInput by remember(shopName) { mutableStateOf(shopName) }
    val snackbar = remember { SnackbarHostState() }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }

    fun executeWithToken(action: String, token: String) {
        scope.launch {
            isBusy = true
            if (action == "BACKUP") {
                val res = backupManager.backupNow(token)
                statusInfo = backupManager.getStatusInfo()
                snackbar.showSnackbar(if (res.isSuccess) "Google Drive backup successful!" else "Backup failed: ${res.exceptionOrNull()?.localizedMessage}")
            } else if (action == "LIST_RESTORE") {
                backupManager.listDriveBackups(token).onSuccess { driveBackups = it; showRestoreDialog = true }.onFailure { snackbar.showSnackbar("Failed: ${it.localizedMessage}") }
            }
            isBusy = false
        }
    }

    val authConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data).accessToken
            if (!token.isNullOrBlank()) {
                backupManager.markGoogleLinked(true); statusInfo = backupManager.getStatusInfo()
                pendingAction?.let { executeWithToken(it, token) }
            }
        }
        pendingAction = null
    }

    fun startDriveAction(action: String) {
        scope.launch {
            isBusy = true
            when (val res = backupManager.authorizeDrive()) {
                is AuthCheckResult.Ready -> { isBusy = false; executeWithToken(action, res.accessToken) }
                is AuthCheckResult.NeedsConsent -> { isBusy = false; pendingAction = action; authConsentLauncher.launch(IntentSenderRequest.Builder(res.intentSender).build()) }
                is AuthCheckResult.Error -> { isBusy = false; backupManager.recordFailure(res.message); statusInfo = backupManager.getStatusInfo(); snackbar.showSnackbar(res.message) }
            }
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }) { innerPadding ->
        LazyColumn(modifier = Modifier.padding(innerPadding).fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Google Drive Backup (Auto Daily)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (statusInfo.lastBackupFailed) {
                            Card(colors = CardDefaults.cardColors(containerColor = StatusColors.PendingBg), border = BorderStroke(1.dp, StatusColors.PendingRed)) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Warning, null, tint = StatusColors.PendingRed); Spacer(Modifier.width(8.dp))
                                    Text("Last backup failed: ${statusInfo.lastErrorMessage ?: "Check internet"}", color = StatusColors.PendingRed, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                        Text(if (statusInfo.lastSuccessTimeMillis != null) "Last successful backup: ${dateFmt.format(Date(statusInfo.lastSuccessTimeMillis!!))}" else "No backup created yet", fontSize = 15.sp, color = if (statusInfo.lastSuccessTimeMillis != null) StatusColors.PaidGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text("Runs daily when online. Keeps last 30 backups.", fontSize = 13.sp)
                        if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !isBusy, onClick = { startDriveAction("BACKUP") }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text("Backup Now") }
                            OutlinedButton(enabled = !isBusy, onClick = { startDriveAction("LIST_RESTORE") }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text("Restore") }
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Shop, Language & Display", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = shopInput, onValueChange = { shopInput = it }, label = { Text("Business / Dairy Name") }, singleLine = true, modifier = Modifier.weight(1f))
                            Button(onClick = { onShopNameChange(shopInput.trim()); scope.launch { snackbar.showSnackbar("Saved") } }, modifier = Modifier.heightIn(min = 52.dp)) { Text("Save") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = language == AppLanguage.EN, onClick = { onLanguageChange(AppLanguage.EN) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("English") })
                            FilterChip(selected = language == AppLanguage.HI, onClick = { onLanguageChange(AppLanguage.HI) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("हिंदी (Hindi)") })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Dark Mode", fontSize = 16.sp); Switch(checked = isDarkMode, onCheckedChange = onDarkModeChange)
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text("App Lock with PIN", fontWeight = FontWeight.Bold); Text(if (pinEnabled) "4-digit PIN active" else "PIN disabled", fontSize = 14.sp) }
                        Button(onClick = { showPinSetupDialog = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (pinEnabled) "Change / Off" else "Set PIN") }
                    }
                }
            }
            item {
                val pairedDevices = remember { printerManager.getPairedPrinters() }
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Bluetooth Thermal Printer", fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = paperWidth == PrinterPaperWidth.MM_58, onClick = { paperWidth = PrinterPaperWidth.MM_58; printerManager.savePaperWidth(PrinterPaperWidth.MM_58) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("58mm") })
                            FilterChip(selected = paperWidth == PrinterPaperWidth.MM_80, onClick = { paperWidth = PrinterPaperWidth.MM_80; printerManager.savePaperWidth(PrinterPaperWidth.MM_80) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("80mm") })
                        }
                        if (pairedDevices.isEmpty()) Text("No paired printer found. App works normally without a printer.", fontSize = 14.sp)
                        else pairedDevices.forEach { dev -> FilterChip(selected = savedPrinterAddr == dev.address, onClick = { printerManager.savePrinterDevice(dev); savedPrinterAddr = dev.address }, modifier = Modifier.fillMaxWidth(), label = { Text("${dev.name ?: "Printer"} (${dev.address})") }) }
                    }
                }
            }
        }
    }

    if (showRestoreDialog) {
        AlertDialog(onDismissRequest = { showRestoreDialog = false }, title = { Text("Select Backup to Restore") }, text = {
            if (driveBackups.isEmpty()) Text("No backups found.") else LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(driveBackups.size) { idx ->
                    val file = driveBackups[idx]
                    TextButton(onClick = { showRestoreDialog = false; confirmRestoreTarget = file }, modifier = Modifier.fillMaxWidth()) { Text("${file.name} (${file.sizeBytes / 1024} KB)") }
                }
            }
        }, confirmButton = { TextButton(onClick = { showRestoreDialog = false }) { Text("Close") } })
    }

    confirmRestoreTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRestoreTarget = null }, title = { Text("Confirm Restore?") },
            text = { Text("Replaces current phone data with ${target.name} and restarts app.") },
            confirmButton = {
                Button(onClick = {
                    confirmRestoreTarget = null
                    scope.launch {
                        isBusy = true
                        val auth = backupManager.authorizeDrive()
                        if (auth is AuthCheckResult.Ready) {
                            backupManager.restoreFromDrive(auth.accessToken, target.id).onSuccess {
                                val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                context.startActivity(launch)
                            }.onFailure { snackbar.showSnackbar("Restore failed: ${it.localizedMessage}") }
                        }
                        isBusy = false
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestoreTarget = null }) { Text("Cancel") } }
        )
    }

    if (showPinSetupDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false }, title = { Text("Set 4-Digit PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newPin, onValueChange = { newPin = it.filter(Char::isDigit).take(4) }, label = { Text("4-Digit PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true)
                    if (pinEnabled) TextButton(onClick = { pinManager.clearPin(); pinEnabled = false; showPinSetupDialog = false }, colors = ButtonDefaults.textButtonColors(contentColor = StatusColors.PendingRed)) { Text("Turn Off PIN Lock") }
                }
            },
            confirmButton = { Button(enabled = newPin.length == 4, onClick = { pinManager.setPin(newPin); pinEnabled = true; showPinSetupDialog = false }) { Text("Save PIN") } },
            dismissButton = { TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel") } }
        )
    }
}