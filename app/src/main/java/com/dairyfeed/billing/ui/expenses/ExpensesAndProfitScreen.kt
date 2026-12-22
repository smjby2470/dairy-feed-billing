package com.dairyfeed.billing.ui.expenses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ExpensesAndProfitScreen(
    uiState: ExpensesProfitUiState, isHi: Boolean,
    onPeriodChange: (ProfitPeriod) -> Unit, onShiftPeriod: (Int) -> Unit,
    onAddExpense: (ExpenseCategory, Double, String, Long) -> Unit,
    onDeleteExpense: (Long) -> Unit, onUndoDelete: () -> Unit, onClearMessage: () -> Unit
) {
    val unit = if (uiState.mode == SaleMode.FEED) "kg" else "L"
    val inr = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH) }
    val snackbar = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteConfirmTarget by remember { mutableStateOf<ExpenseEntity?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { msg ->
            val res = snackbar.showSnackbar(msg, actionLabel = if (uiState.lastDeletedExpenseId != null) "Undo" else null)
            if (res == SnackbarResult.ActionPerformed) onUndoDelete()
            onClearMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showAddDialog = true }, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text(if (isHi) "खर्च जोड़ें" else "Add Expense", fontWeight = FontWeight.Bold) })
        }
    ) { innerPadding ->
        LazyColumn(modifier = Modifier.padding(innerPadding).fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp)) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = uiState.period == ProfitPeriod.DAILY, onClick = { onPeriodChange(ProfitPeriod.DAILY) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Daily") })
                            FilterChip(selected = uiState.period == ProfitPeriod.MONTHLY, onClick = { onPeriodChange(ProfitPeriod.MONTHLY) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Monthly") })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onShiftPeriod(-1) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.ChevronLeft, null) }
                            Text(uiState.periodLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { onShiftPeriod(1) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.ChevronRight, null) }
                        }
                    }
                }
            }
            item {
                val b = uiState.breakdown; val isProfit = b.netProfit >= 0
                val netColor = if (isProfit) StatusColors.PaidGreen else StatusColors.PendingRed
                val netBg = if (isProfit) StatusColors.PaidBg else StatusColors.PendingBg
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.5.dp, netColor)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(netBg).padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (isProfit) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown, null, tint = netColor, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isProfit) "Net Profit" else "Net Loss", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = netColor)
                            }
                            Text("${if (isProfit) "+" else "-"} ₹ ${inr.format(kotlin.math.abs(b.netProfit))}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = netColor)
                        }
                        BreakdownLine("Sales (${b.soldQty} $unit)", "+ ₹ ${inr.format(b.totalSales)}", StatusColors.PaidGreen)
                        BreakdownLine("Purchase Cost (FIFO)", "- ₹ ${inr.format(b.fifoCogs)}")
                        BreakdownLine("Wastage (${b.wastedQty} $unit)", "- ₹ ${inr.format(b.wastageCost)}")
                        BreakdownLine("Total Expenses", "- ₹ ${inr.format(b.totalExpenses)}")
                    }
                }
            }
            item { Text(if (isHi) "खर्च सूची" else "Expenses", style = MaterialTheme.typography.titleMedium) }
            if (uiState.expenses.isEmpty()) item { Text("No expenses recorded in this period.") }
            else items(uiState.expenses, key = { it.id }) { exp ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(exp.category.name, fontWeight = FontWeight.Bold); if (exp.note.isNotBlank()) Text(exp.note, fontSize = 14.sp); Text(timeFmt.format(Date(exp.expenseTimestamp)), fontSize = 13.sp) }
                        Text("₹ ${inr.format(exp.amount)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StatusColors.PendingRed)
                        IconButton(onClick = { deleteConfirmTarget = exp }, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.DeleteOutline, null) }
                    }
                }
            }
        }
    }

    if (showAddDialog) AddExpenseDialog({ showAddDialog = false }) { c, a, n, ts -> onAddExpense(c, a, n, ts); showAddDialog = false }
    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null }, title = { Text("Delete Expense?") },
            text = { Text("${target.category.name} - ₹${target.amount}") },
            confirmButton = { Button(onClick = { onDeleteExpense(target.id); deleteConfirmTarget = null }, colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PendingRed)) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteConfirmTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BreakdownLine(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 15.sp); Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExpenseDialog(onDismiss: () -> Unit, onSave: (ExpenseCategory, Double, String, Long) -> Unit) {
    var selectedCategory by remember { mutableStateOf(ExpenseCategory.TRANSPORT) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var timestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Add Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseCategory.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { cat -> FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text(cat.name) }) }
                    }
                }
                OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (Optional)") }, singleLine = true)
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(timestamp))) }
            }
        },
        confirmButton = { Button(enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0, onClick = { onSave(selectedCategory, amountText.toDoubleOrNull() ?: 0.0, note, timestamp) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = timestamp)
        DatePickerDialog(onDismissRequest = { showDatePicker = false }, confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { timestamp = it }; showDatePicker = false }) { Text("OK") } }) { DatePicker(state = state) }
    }
}