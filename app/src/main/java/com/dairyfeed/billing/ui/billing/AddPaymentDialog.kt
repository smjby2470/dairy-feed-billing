package com.dairyfeed.billing.ui.billing

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPaymentDialog(
    mode: SaleMode, customers: List<CustomerEntity>, isHi: Boolean,
    onDismiss: () -> Unit, onSave: (CustomerEntity, Double, PaymentMethod, Long, String?) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf(customers.firstOrNull()) }
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    var timestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val filtered = remember(search, customers) {
        if (search.isBlank()) customers.take(5)
        else customers.filter { it.name.contains(search, true) || it.phone.contains(search) || it.village.contains(search, true) }.take(5)
    }
    val currentBal = selectedCustomer?.let { if (mode == SaleMode.FEED) it.feedBalance else it.milkBalance } ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHi) "पैसा जमा करें (बिना बिल)" else "Add Payment (No Purchase)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search customer") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true)
                filtered.forEach { c ->
                    val bal = if (mode == SaleMode.FEED) c.feedBalance else c.milkBalance
                    FilterChip(selected = selectedCustomer?.id == c.id, onClick = { selectedCustomer = c }, modifier = Modifier.fillMaxWidth(), label = { Text("${c.name} (${c.village}) • ₹$bal") })
                }
                selectedCustomer?.let {
                    Text(if (currentBal >= 0) "Pending Balance: ₹$currentBal" else "Advance: ₹${-currentBal}", fontWeight = FontWeight.Bold, color = if (currentBal > 0) StatusColors.PendingRed else StatusColors.PaidGreen)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    if (currentBal > 0) Button(onClick = { amountText = currentBal.toInt().toString() }, modifier = Modifier.heightIn(min = 54.dp), colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PaidGreen)) { Text("Full") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = method == PaymentMethod.CASH, onClick = { method = PaymentMethod.CASH }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Cash") })
                    FilterChip(selected = method == PaymentMethod.UPI, onClick = { method = PaymentMethod.UPI }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("UPI") })
                }
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.CalendarToday, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(timestamp)))
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (Optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(enabled = selectedCustomer != null && (amountText.toDoubleOrNull() ?: 0.0) > 0, onClick = {
                selectedCustomer?.let { onSave(it, amountText.toDoubleOrNull() ?: 0.0, method, timestamp, note); onDismiss() }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = timestamp)
        DatePickerDialog(onDismissRequest = { showDatePicker = false }, confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { timestamp = it }; showDatePicker = false }) { Text("OK") } }) { DatePicker(state = state) }
    }
}