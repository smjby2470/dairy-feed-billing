package com.dairyfeed.billing.ui.customers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.ui.i18n.AppLanguage
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CustomersAndRatesScreen(
    uiState: CustomersRatesUiState,
    language: AppLanguage,
    onSearchChange: (String) -> Unit,
    onToggleShowInactive: () -> Unit,
    onUpdateCentralRate: (Double) -> Unit,
    onSetPersonalRate: (Long, Double) -> Unit,
    onRemovePersonalRate: (Long) -> Unit,
    onSaveCustomer: (Long?, String, String, String, Double, Double, Double?, Double?) -> Unit,
    onSetCustomerActive: (Long, Boolean) -> Unit,
    onClearMessage: () -> Unit
) {
    val isHi = language == AppLanguage.HI
    val isFeed = uiState.mode == SaleMode.FEED
    val unit = if (isFeed) "kg" else "L"
    val inr = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }
    val snackbarHostState = remember { SnackbarHostState() }

    var showCentralRateDialog by remember { mutableStateOf(false) }
    var showRateHistoryDialog by remember { mutableStateOf(false) }
    var showAddEditCustomer by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var personalRateTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    var deactivateTarget by remember { mutableStateOf<CustomerEntity?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { snackbarHostState.showSnackbar(it); onClearMessage() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editingCustomer = null; showAddEditCustomer = true },
                icon = { Icon(Icons.Rounded.PersonAdd, null) },
                text = { Text(if (isHi) "नया ग्राहक" else "Add Customer", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.padding(innerPadding).fillMaxSize().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(
                            if (isFeed) (if (isHi) "चारा मुख्य दर (प्रति किग्रा)" else "Central Feed Rate (per kg)")
                            else (if (isHi) "दूध मुख्य दर (प्रति लीटर)" else "Central Milk Rate (per litre)"),
                            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Text(
                            if (uiState.centralRate != null) "₹ ${uiState.centralRate} / $unit" else (if (isHi) "दर सेट नहीं है" else "Not set yet"),
                            fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { showRateHistoryDialog = true }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Icon(Icons.Rounded.History, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                            Text(if (isHi) "इतिहास" else "History", fontSize = 14.sp)
                        }
                        Button(onClick = { showCentralRateDialog = true }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Text(if (isHi) "बदलें" else "Update", fontSize = 14.sp)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = uiState.searchQuery, onValueChange = onSearchChange,
                    placeholder = { Text(if (isHi) "नाम, नंबर या गाँव खोजें..." else "Search name, phone, village...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)
                )
                FilterChip(selected = uiState.showInactive, onClick = onToggleShowInactive, modifier = Modifier.heightIn(min = 48.dp), label = { Text(if (isHi) "बंद" else "Inactive") })
            }

            if (uiState.customers.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Groups, null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        Text(if (isHi) "अभी कोई ग्राहक नहीं है" else "No customers yet", style = MaterialTheme.typography.titleLarge)
                        Button(onClick = { editingCustomer = null; showAddEditCustomer = true }, modifier = Modifier.heightIn(min = 52.dp)) {
                            Icon(Icons.Rounded.PersonAdd, null); Spacer(Modifier.width(6.dp))
                            Text(if (isHi) "पहला ग्राहक जोड़ें" else "Add First Customer")
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(uiState.customers, key = { it.id }) { customer ->
                        val balance = if (isFeed) customer.feedBalance else customer.milkBalance
                        val personalRate = if (isFeed) customer.personalFeedRate else customer.personalMilkRate
                        val effectiveRate = personalRate ?: uiState.centralRate
                        CustomerCard(
                            customer, balance, personalRate, effectiveRate, unit, isHi, inr,
                            onEdit = { editingCustomer = customer; showAddEditCustomer = true },
                            onPersonalRateClick = { personalRateTarget = customer },
                            onToggleActiveClick = { if (customer.isActive) deactivateTarget = customer else onSetCustomerActive(customer.id, true) }
                        )
                    }
                }
            }
        }
    }

    if (showCentralRateDialog) {
        RateInputDialog(
            title = if (isFeed) "Update Central Feed Rate (₹/kg)" else "Update Central Milk Rate (₹/L)",
            helperNote = "Applies to regular customers from now on. Personal rates & old bills will NOT change.",
            initialRate = uiState.centralRate, showRemove = false,
            onDismiss = { showCentralRateDialog = false },
            onConfirm = { onUpdateCentralRate(it); showCentralRateDialog = false }, onRemove = {}
        )
    }

    personalRateTarget?.let { target ->
        val curPersonal = if (isFeed) target.personalFeedRate else target.personalMilkRate
        RateInputDialog(
            title = "${target.name} - Personal Rate (₹/$unit)",
            helperNote = "Central rate changes will NOT affect this customer.",
            initialRate = curPersonal ?: uiState.centralRate, showRemove = curPersonal != null,
            onDismiss = { personalRateTarget = null },
            onConfirm = { onSetPersonalRate(target.id, it); personalRateTarget = null },
            onRemove = { onRemovePersonalRate(target.id); personalRateTarget = null }
        )
    }

    if (showAddEditCustomer) {
        AddEditCustomerDialog(
            existing = editingCustomer, isHi = isHi, onDismiss = { showAddEditCustomer = false },
            onSave = { n, p, v, fb, mb, pf, pm -> onSaveCustomer(editingCustomer?.id, n, p, v, fb, mb, pf, pm); showAddEditCustomer = false }
        )
    }

    if (showRateHistoryDialog) RateHistoryDialog(uiState.mode, uiState.rateHistory, isHi) { showRateHistoryDialog = false }

    deactivateTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deactivateTarget = null },
            title = { Text(if (isHi) "ग्राहक बंद करें?" else "Deactivate Customer?") },
            text = { Text("Deactivate ${target.name}? Past bills remain safe.") },
            confirmButton = {
                Button(onClick = { onSetCustomerActive(target.id, false); deactivateTarget = null }, colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PendingRed)) {
                    Text(if (isHi) "हाँ, बंद करें" else "Deactivate")
                }
            },
            dismissButton = { TextButton(onClick = { deactivateTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CustomerCard(
    customer: CustomerEntity, balance: Double, personalRate: Double?, effectiveRate: Double?,
    unit: String, isHi: Boolean, inr: NumberFormat,
    onEdit: () -> Unit, onPersonalRateClick: () -> Unit, onToggleActiveClick: () -> Unit
) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (customer.isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(customer.name + if (!customer.isActive) " (Inactive)" else "", style = MaterialTheme.typography.titleMedium)
                    Text("${customer.village.ifBlank { "-" }} • ${customer.phone.ifBlank { "-" }}", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                }
                val (bg, fg, label) = when {
                    balance > 0 -> Triple(StatusColors.PendingBg, StatusColors.PendingRed, if (isHi) "बाकी" else "Pending")
                    balance < 0 -> Triple(StatusColors.PaidBg, StatusColors.PaidGreen, if (isHi) "अग्रिम" else "Advance")
                    else -> Triple(StatusColors.PaidBg, StatusColors.PaidGreen, if (isHi) "साफ" else "Paid")
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("₹ ${inr.format(kotlin.math.abs(balance))}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = fg)
                    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val rateLabel = when {
                    personalRate != null -> "Personal: ₹$personalRate/$unit"
                    effectiveRate != null -> "Central: ₹$effectiveRate/$unit"
                    else -> "Rate not set"
                }
                AssistChip(
                    onClick = onPersonalRateClick, modifier = Modifier.heightIn(min = 48.dp),
                    leadingIcon = { Icon(if (personalRate != null) Icons.Rounded.Star else Icons.Rounded.CurrencyRupee, null, modifier = Modifier.size(18.dp)) },
                    label = { Text(rateLabel, fontWeight = FontWeight.SemiBold) }
                )
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Edit, "Edit") }
                    IconButton(onClick = onToggleActiveClick, modifier = Modifier.size(48.dp)) { Icon(if (customer.isActive) Icons.Rounded.PersonOff else Icons.Rounded.PersonAddAlt1, "Toggle") }
                }
            }
        }
    }
}

@Composable
private fun RateInputDialog(title: String, helperNote: String, initialRate: Double?, showRemove: Boolean, onDismiss: () -> Unit, onConfirm: (Double) -> Unit, onRemove: () -> Unit) {
    var rateText by remember { mutableStateOf(initialRate?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(helperNote, fontSize = 14.sp)
                OutlinedTextField(value = rateText, onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Rate (₹)") }, prefix = { Text("₹ ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                if (showRemove) TextButton(onClick = onRemove, colors = ButtonDefaults.textButtonColors(contentColor = StatusColors.PendingRed)) { Text("Remove Personal Rate") }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(rateText.toDoubleOrNull() ?: 0.0) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddEditCustomerDialog(existing: CustomerEntity?, isHi: Boolean, onDismiss: () -> Unit, onSave: (String, String, String, Double, Double, Double?, Double?) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var village by remember { mutableStateOf(existing?.village ?: "") }
    var feedBal by remember { mutableStateOf(existing?.feedOpeningBalance?.takeIf { it != 0.0 }?.toString() ?: "") }
    var milkBal by remember { mutableStateOf(existing?.milkOpeningBalance?.takeIf { it != 0.0 }?.toString() ?: "") }
    var personalFeed by remember { mutableStateOf(existing?.personalFeedRate?.toString() ?: "") }
    var personalMilk by remember { mutableStateOf(existing?.personalMilkRate?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) (if (isHi) "नया ग्राहक जोड़ें" else "Add Customer") else "Edit Customer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it.filter(Char::isDigit).take(10) }, label = { Text("Phone Number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                OutlinedTextField(value = village, onValueChange = { village = it }, label = { Text("Village / Address") }, singleLine = true)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Old Pending Balance (Separate)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(value = feedBal, onValueChange = { feedBal = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Old Feed Pending (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = milkBal, onValueChange = { milkBal = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Old Milk Pending (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Personal Rate (Optional)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(value = personalFeed, onValueChange = { personalFeed = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Personal Feed Rate (₹/kg)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = personalMilk, onValueChange = { personalMilk = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Personal Milk Rate (₹/L)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, phone, village, feedBal.toDoubleOrNull() ?: 0.0, milkBal.toDoubleOrNull() ?: 0.0, personalFeed.toDoubleOrNull()?.takeIf { it > 0 }, personalMilk.toDoubleOrNull()?.takeIf { it > 0 }) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RateHistoryDialog(mode: SaleMode, history: List<RateHistoryEntity>, isHi: Boolean, onDismiss: () -> Unit) {
    val unit = if (mode == SaleMode.FEED) "kg" else "L"
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == SaleMode.FEED) "Feed Rate History" else "Milk Rate History") },
        text = {
            if (history.isEmpty()) Text("No rate changes yet.")
            else LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(history, key = { it.id }) { item ->
                    val title = when (item.actionType) {
                        RateActionType.CENTRAL_UPDATED -> "Central Rate: ₹${item.rate}/$unit"
                        RateActionType.PERSONAL_SET -> "${item.customerNameSnapshot}: ₹${item.rate}/$unit"
                        RateActionType.PERSONAL_REMOVED -> "${item.customerNameSnapshot}: Personal rate removed"
                    }
                    Column {
                        Text(title, fontWeight = FontWeight.Bold)
                        Text(fmt.format(Date(item.changedAt)), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                        HorizontalDivider(Modifier.padding(top = 6.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}