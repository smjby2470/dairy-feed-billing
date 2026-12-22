package com.dairyfeed.billing.ui.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyEntryScreen(
    uiState: BillingHubUiState, isHi: Boolean, onBack: () -> Unit,
    onDateChange: (String) -> Unit, onShiftChange: (ShiftType) -> Unit,
    onSaveRow: (CustomerEntity, Double, Double, Double, PaymentMethod, Long, ShiftType) -> Unit
) {
    val isFeed = uiState.mode == SaleMode.FEED
    val unit = if (isFeed) "kg" else "L"
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH) }
    val displayFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val qtyInputs = remember { mutableStateMapOf<Long, String>() }
    val paidInputs = remember { mutableStateMapOf<Long, String>() }
    var search by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var duplicateConfirmTarget by remember { mutableStateOf<Pair<DailyEntryRowItem, Double>?>(null) }

    val selectedDateMillis = remember(uiState.dailyDateKey) { dateFmt.parse(uiState.dailyDateKey)?.time ?: System.currentTimeMillis() }
    val visibleRows = remember(uiState.dailyRows, search) {
        if (search.isBlank()) uiState.dailyRows
        else uiState.dailyRows.filter { it.customer.name.contains(search, true) || it.customer.village.contains(search, true) || it.customer.phone.contains(search) }
    }
    val readyRowsCount = visibleRows.count { (qtyInputs[it.customer.id]?.toDoubleOrNull() ?: 0.0) > 0 }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                        Text(if (isFeed) (if (isHi) "दैनिक चारा सूची" else "Daily Feed List") else (if (isHi) "दैनिक दूध सूची" else "Daily Milk List"), style = MaterialTheme.typography.titleLarge)
                    }
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.CalendarToday, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                        Text(displayFmt.format(Date(selectedDateMillis)), fontSize = 14.sp)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = uiState.dailyShift == ShiftType.MORNING, onClick = { onShiftChange(ShiftType.MORNING) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), leadingIcon = { Icon(Icons.Rounded.WbSunny, null) }, label = { Text("Morning") })
                    FilterChip(selected = uiState.dailyShift == ShiftType.EVENING, onClick = { onShiftChange(ShiftType.EVENING) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), leadingIcon = { Icon(Icons.Rounded.NightsStay, null) }, label = { Text("Evening") })
                }
                OutlinedTextField(value = search, onValueChange = { search = it }, placeholder = { Text("Filter by name or village...") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp))
            }
        },
        bottomBar = {
            if (readyRowsCount > 0) {
                Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Button(
                        onClick = {
                            visibleRows.forEach { row ->
                                val q = qtyInputs[row.customer.id]?.toDoubleOrNull() ?: 0.0
                                val rate = row.effectiveRate ?: 0.0
                                if (q > 0 && rate > 0 && row.existingShiftBill == null) {
                                    onSaveRow(row.customer, q, rate, paidInputs[row.customer.id]?.toDoubleOrNull() ?: 0.0, PaymentMethod.CASH, selectedDateMillis, uiState.dailyShift)
                                    qtyInputs.remove(row.customer.id); paidInputs.remove(row.customer.id)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(12.dp).heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)
                    ) { Text("Save All New ($readyRowsCount)", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(modifier = Modifier.padding(innerPadding).fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(visibleRows, key = { it.customer.id }) { row ->
                val cid = row.customer.id
                val qtyStr = qtyInputs[cid] ?: ""
                val paidStr = paidInputs[cid] ?: ""
                val qtyVal = qtyStr.toDoubleOrNull() ?: 0.0
                val rate = row.effectiveRate ?: 0.0
                val existingBill = row.existingShiftBill
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = if (existingBill != null) BorderStroke(1.5.dp, StatusColors.PartPaidOrange) else null) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${row.customer.name} (${row.customer.village})", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text("Rate: ₹$rate/$unit", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            if (row.yesterdayQty != null) {
                                OutlinedButton(onClick = { qtyInputs[cid] = row.yesterdayQty.toString() }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Rounded.Replay, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("${row.yesterdayQty}$unit")
                                }
                            }
                        }
                        if (existingBill != null) {
                            Row(modifier = Modifier.fillMaxWidth().background(StatusColors.PartPaidBg, RoundedCornerShape(8.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Warning, null, tint = StatusColors.PartPaidOrange, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text("Duplicate warning: Already entered ${existingBill.quantity} $unit", color = StatusColors.PartPaidOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = qtyStr, onValueChange = { qtyInputs[cid] = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Qty ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = paidStr, onValueChange = { paidInputs[cid] = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Paid (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                            Button(
                                enabled = qtyVal > 0 && rate > 0,
                                onClick = {
                                    if (existingBill != null) duplicateConfirmTarget = row to qtyVal
                                    else {
                                        onSaveRow(row.customer, qtyVal, rate, paidStr.toDoubleOrNull() ?: 0.0, PaymentMethod.CASH, selectedDateMillis, uiState.dailyShift)
                                        qtyInputs.remove(cid); paidInputs.remove(cid)
                                    }
                                },
                                modifier = Modifier.heightIn(min = 52.dp)
                            ) { Text(if (qtyVal > 0) "₹${(qtyVal * rate).toInt()}" else "Save") }
                        }
                    }
                }
            }
        }
    }

    duplicateConfirmTarget?.let { (row, qtyVal) ->
        AlertDialog(
            onDismissRequest = { duplicateConfirmTarget = null },
            title = { Text("Duplicate Entry Warning") },
            text = { Text("${row.customer.name} already has a bill for this shift. Save another?") },
            confirmButton = {
                Button(onClick = {
                    onSaveRow(row.customer, qtyVal, row.effectiveRate ?: 0.0, paidInputs[row.customer.id]?.toDoubleOrNull() ?: 0.0, PaymentMethod.CASH, selectedDateMillis, uiState.dailyShift)
                    qtyInputs.remove(row.customer.id); paidInputs.remove(row.customer.id); duplicateConfirmTarget = null
                }) { Text("Yes, Save") }
            },
            dismissButton = { TextButton(onClick = { duplicateConfirmTarget = null }) { Text("Cancel") } }
        )
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(onDismissRequest = { showDatePicker = false }, confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onDateChange(dateFmt.format(Date(it))) }; showDatePicker = false }) { Text("OK") } }) { DatePicker(state = state) }
    }
}