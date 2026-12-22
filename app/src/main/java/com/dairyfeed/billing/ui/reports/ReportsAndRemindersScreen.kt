package com.dairyfeed.billing.ui.reports

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.domain.ReceiptAndPdfHelper
import com.dairyfeed.billing.ui.theme.AppSection
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsAndRemindersScreen(
    uiState: ReportsUiState, shopName: String, isHi: Boolean,
    onToggleMonthly: (Boolean) -> Unit, onShiftPeriod: (Int) -> Unit,
    onLoadCustomerStatement: (CustomerEntity, Long, Long) -> Unit,
    onLoadDistributorStatement: (DistributorEntity, Long, Long) -> Unit
) {
    val context = LocalContext.current
    val inr = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }
    val dtFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    val dFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val isDistributor = uiState.section == AppSection.DISTRIBUTOR_STOCK
    val isFeed = uiState.section == AppSection.FEED_SALE
    val mode = if (isFeed) SaleMode.FEED else SaleMode.MILK
    val unit = if (isFeed) "kg" else "L"
    var selectedTab by remember(uiState.section) { mutableIntStateOf(0) }
    val defaultStart = remember { Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis }
    var startDateMillis by remember { mutableLongStateOf(defaultStart) }
    var endDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(4.dp))
        if (isDistributor) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Money To Pay") })
                FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Statement") })
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Totals") })
                FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Reminders (${uiState.pendingCustomers.size})") })
                FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Statement") })
            }
        }

        if (!isDistributor && selectedTab == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !uiState.isMonthly, onClick = { onToggleMonthly(false) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Daily") })
                FilterChip(selected = uiState.isMonthly, onClick = { onToggleMonthly(true) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Monthly") })
            }
            uiState.summary?.let { s ->
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onShiftPeriod(-1) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.ChevronLeft, null) }
                            Text(s.label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            IconButton(onClick = { onShiftPeriod(1) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.ChevronRight, null) }
                        }
                        HorizontalDivider()
                        ReportRow("Total Quantity", "${s.totalQty} $unit")
                        ReportRow("Total Sales", "₹ ${inr.format(s.totalSales)}")
                        ReportRow("Money Received", "₹ ${inr.format(s.totalReceived)} (Cash ₹${inr.format(s.cashReceived)} + UPI ₹${inr.format(s.upiReceived)})")
                        ReportRow("Expenses", "₹ ${inr.format(s.totalExpenses)}")
                        HorizontalDivider()
                        ReportRow("Profit / Loss", "₹ ${inr.format(s.netProfit)}", bold = true, isPositive = s.netProfit >= 0)
                    }
                }
            }
        } else if (!isDistributor && selectedTab == 1) {
            if (uiState.pendingCustomers.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No pending balances!", fontSize = 18.sp) }
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.pendingCustomers, key = { it.id }) { c ->
                    val pending = if (isFeed) c.feedBalance else c.milkBalance
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text("${c.village} • ${c.phone}", fontSize = 14.sp)
                                Text("Pending: ₹ ${inr.format(pending)}", color = StatusColors.PendingRed, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { ReceiptAndPdfHelper.openWhatsAppWithMessage(context, c.phone, ReceiptAndPdfHelper.buildReminderText(shopName, c.name, mode, pending, isHi)) },
                                modifier = Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PaidGreen)
                            ) { Icon(Icons.Rounded.Send, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("WhatsApp") }
                        }
                    }
                }
            }
        } else if (isDistributor && selectedTab == 0) {
            if (uiState.payableDistributors.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No distributor dues!", fontSize = 18.sp) }
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.payableDistributors, key = { it.id }) { d ->
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column { Text(d.name, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text("${d.address} • ${d.phone}", fontSize = 14.sp) }
                            Text("₹ ${inr.format(d.currentBalance)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StatusColors.PendingRed)
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickingStart = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("From: ${dFmt.format(Date(startDateMillis))}", fontSize = 13.sp) }
                        OutlinedButton(onClick = { pickingEnd = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("To: ${dFmt.format(Date(endDateMillis))}", fontSize = 13.sp) }
                    }
                }
                item {
                    Text(if (isDistributor) "Select Distributor:" else "Select Customer:", fontWeight = FontWeight.Bold)
                    if (isDistributor) uiState.distributors.forEach { d -> FilterChip(selected = false, onClick = { onLoadDistributorStatement(d, startDateMillis, endDateMillis) }, modifier = Modifier.fillMaxWidth(), label = { Text("${d.name} (Due: ₹${inr.format(d.currentBalance)})") }) }
                    else uiState.customers.take(15).forEach { c -> FilterChip(selected = false, onClick = { onLoadCustomerStatement(c, startDateMillis, endDateMillis) }, modifier = Modifier.fillMaxWidth(), label = { Text("${c.name} (${c.village})") }) }
                }
                uiState.activeStatement?.let { st ->
                    item {
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(st.partyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Period: ${st.startDateKey} to ${st.endDateKey}", fontSize = 14.sp)
                                ReportRow("Opening Balance", "₹ ${inr.format(st.openingBalance)}")
                                ReportRow(if (isDistributor) "Purchased" else "Billed", "₹ ${inr.format(st.totalBilledOrPurchased)}")
                                ReportRow("Paid", "₹ ${inr.format(st.totalPaid)}")
                                ReportRow("Closing Balance", "₹ ${inr.format(st.closingBalance)}", bold = true, isPositive = st.closingBalance <= 0)
                                Button(onClick = {
                                    val pdfLines = buildList {
                                        add("Party: ${st.partyName}"); add("Period: ${st.startDateKey} to ${st.endDateKey}"); add("Opening Balance: ₹${inr.format(st.openingBalance)}"); add("----------------------------------------")
                                        st.rows.forEach { r -> add("${dtFmt.format(Date(r.timestamp))} | ${r.title} | +₹${r.debitAmount} | -₹${r.creditAmount} | Bal: ₹${r.runningBalance}") }
                                        add("----------------------------------------"); add("Closing Balance: ₹${inr.format(st.closingBalance)}")
                                    }
                                    ReceiptAndPdfHelper.generateAndSharePdf(context, "Statement_${st.startDateKey}_${st.endDateKey}", "$shopName - Statement", pdfLines)
                                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Icon(Icons.Rounded.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Save / Share PDF")
                                }
                            }
                        }
                    }
                    items(st.rows) { r ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) { Text(r.title, fontWeight = FontWeight.Bold); Text(r.subtitle, fontSize = 13.sp); Text(dtFmt.format(Date(r.timestamp)), fontSize = 12.sp) }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (r.debitAmount > 0) Text("+₹${inr.format(r.debitAmount)}")
                                    if (r.creditAmount > 0) Text("-₹${inr.format(r.creditAmount)}", color = StatusColors.PaidGreen)
                                    Text("Bal: ₹${inr.format(r.runningBalance)}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (pickingStart || pickingEnd) {
        val state = rememberDatePickerState(initialSelectedDateMillis = if (pickingStart) startDateMillis else endDateMillis)
        DatePickerDialog(onDismissRequest = { pickingStart = false; pickingEnd = false }, confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { if (pickingStart) startDateMillis = it else endDateMillis = it }; pickingStart = false; pickingEnd = false }) { Text("OK") }
        }) { DatePicker(state = state) }
    }
}

@Composable
private fun ReportRow(label: String, value: String, bold: Boolean = false, isPositive: Boolean = true) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontWeight = FontWeight.Bold, color = if (!bold) MaterialTheme.colorScheme.onSurface else if (isPositive) StatusColors.PaidGreen else StatusColors.PendingRed)
    }
}