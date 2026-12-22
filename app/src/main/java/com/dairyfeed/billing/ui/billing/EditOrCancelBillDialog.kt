package com.dairyfeed.billing.ui.billing

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.ui.theme.StatusColors

@Composable
fun EditOrCancelBillDialog(
    bill: BillEntity, isHi: Boolean, onDismiss: () -> Unit,
    onSaveEdit: (Double, String?, Double, PaymentMethod, Long, ShiftType) -> Unit,
    onCancelBill: (String?) -> Unit
) {
    var qtyText by remember { mutableStateOf(bill.quantity.toString()) }
    var paidText by remember { mutableStateOf(bill.paidAmount.toString()) }
    var method by remember { mutableStateOf(bill.paymentMethod) }
    var shift by remember { mutableStateOf(bill.shift) }
    var confirmCancelMode by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }

    if (confirmCancelMode) {
        AlertDialog(
            onDismissRequest = { confirmCancelMode = false },
            title = { Text("Confirm Cancel Bill?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cancelling adjusts ${bill.customerNameSnapshot}'s balance and keeps an audit record.")
                    OutlinedTextField(value = cancelReason, onValueChange = { cancelReason = it }, label = { Text("Reason (Optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onCancelBill(cancelReason); onDismiss() }, colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PendingRed)) { Text("Yes, Cancel Bill") }
            },
            dismissButton = { TextButton(onClick = { confirmCancelMode = false }) { Text("Back") } }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("${bill.customerNameSnapshot} • Edit Bill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Applied Rate: ₹${bill.rateApplied} (locked)", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (bill.mode == SaleMode.FEED) "Quantity (kg)" else "Quantity (L)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = paidText, onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Paid (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = method == PaymentMethod.CASH, onClick = { method = PaymentMethod.CASH }, modifier = Modifier.weight(1f), label = { Text("Cash") })
                        FilterChip(selected = method == PaymentMethod.UPI, onClick = { method = PaymentMethod.UPI }, modifier = Modifier.weight(1f), label = { Text("UPI") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = shift == ShiftType.MORNING, onClick = { shift = ShiftType.MORNING }, modifier = Modifier.weight(1f), label = { Text("Morning") })
                        FilterChip(selected = shift == ShiftType.EVENING, onClick = { shift = ShiftType.EVENING }, modifier = Modifier.weight(1f), label = { Text("Evening") })
                    }
                    if (!bill.isCancelled) {
                        TextButton(onClick = { confirmCancelMode = true }, colors = ButtonDefaults.textButtonColors(contentColor = StatusColors.PendingRed)) { Text("Cancel This Bill") }
                    }
                }
            },
            confirmButton = {
                Button(enabled = !bill.isCancelled && (qtyText.toDoubleOrNull() ?: 0.0) > 0, onClick = {
                    onSaveEdit(qtyText.toDoubleOrNull() ?: bill.quantity, null, paidText.toDoubleOrNull() ?: 0.0, method, bill.billTimestamp, shift); onDismiss()
                }) { Text("Save Changes") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
        )
    }
}