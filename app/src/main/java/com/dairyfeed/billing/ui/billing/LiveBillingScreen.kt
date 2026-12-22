package com.dairyfeed.billing.ui.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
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
import com.dairyfeed.billing.printer.ThermalPrinterManager
import com.dairyfeed.billing.ui.distributor.FeedCalcUnit
import com.dairyfeed.billing.ui.i18n.AppStrings
import com.dairyfeed.billing.ui.theme.AppSection
import com.dairyfeed.billing.ui.theme.StatusColors
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveBillingScreen(
    section: AppSection, customers: List<CustomerEntity>, centralRate: Double?, shopName: String,
    strings: AppStrings, isHi: Boolean,
    onGetYesterdayQty: suspend (Long) -> Double?,
    onSaveBill: (CustomerEntity, Double, String?, Double, Double, PaymentMethod, Long, ShiftType, (Long) -> Unit) -> Unit,
    onUndoBill: () -> Unit, onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val printerManager = remember { ThermalPrinterManager(context) }
    val isFeed = section == AppSection.FEED_SALE
    val mode = if (isFeed) SaleMode.FEED else SaleMode.MILK

    var searchQuery by remember { mutableStateOf("") }
    var selectedCustomer by remember(customers) { mutableStateOf(customers.firstOrNull()) }
    val filteredCustomers = remember(searchQuery, customers) {
        if (searchQuery.isBlank()) customers.take(5)
        else customers.filter { it.name.contains(searchQuery, true) || it.phone.contains(searchQuery) || it.village.contains(searchQuery, true) }.take(6)
    }

    val ratePerUnit = selectedCustomer?.let { if (isFeed) it.personalFeedRate ?: centralRate else it.personalMilkRate ?: centralRate } ?: 0.0
    var feedUnit by remember(section) { mutableStateOf(FeedCalcUnit.KG) }
    var currentQtyText by remember(section) { mutableStateOf("0") }
    val addedBags = remember(section) { mutableStateListOf<Double>() }
    var paidText by remember { mutableStateOf("0") }
    var payByUpi by remember { mutableStateOf(false) }
    var billTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isMorning by remember { mutableStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var savedBillForShare by remember { mutableStateOf<BillEntity?>(null) }

    val currentTyped = currentQtyText.toDoubleOrNull() ?: 0.0
    val bagsInActiveUnit = if (isFeed) { if (currentTyped > 0) addedBags + currentTyped else addedBags.toList() } else { if (currentTyped > 0) listOf(currentTyped) else emptyList() }
    val qtyInActiveUnit = bagsInActiveUnit.sum()
    val totalKgOrLitres = if (isFeed && feedUnit == FeedCalcUnit.MAN) qtyInActiveUnit * 40.0 else qtyInActiveUnit
    val bagCsv = if (isFeed && bagsInActiveUnit.size > 1) bagsInActiveUnit.joinToString(",") { (if (feedUnit == FeedCalcUnit.MAN) it * 40.0 else it).toString() } else null

    val prevBal = selectedCustomer?.let { if (isFeed) it.feedBalance else it.milkBalance } ?: 0.0
    val todaysTotal = totalKgOrLitres * ratePerUnit
    val totalDue = prevBal + todaysTotal
    val paidAmt = paidText.toDoubleOrNull() ?: 0.0
    val remaining = totalDue - paidAmt

    val inr = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }
    val dFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val tFmt = remember { SimpleDateFormat("hh:mm a", Locale.ENGLISH) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                    Text(if (isFeed) strings.feedSale else strings.milkSale, style = MaterialTheme.typography.titleLarge)
                }
                FilterChip(selected = true, onClick = { isMorning = !isMorning }, modifier = Modifier.heightIn(min = 48.dp), label = { Text(if (isMorning) strings.morning else strings.evening) })
            }
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Button(
                    onClick = {
                        val cust = selectedCustomer
                        if (cust == null || totalKgOrLitres <= 0 || ratePerUnit <= 0) {
                            scope.launch { snackbar.showSnackbar("Select customer, set rate & enter quantity") }
                        } else {
                            val method = if (payByUpi) PaymentMethod.UPI else PaymentMethod.CASH
                            val shift = if (isMorning) ShiftType.MORNING else ShiftType.EVENING
                            onSaveBill(cust, totalKgOrLitres, bagCsv, ratePerUnit, paidAmt, method, billTimestamp, shift) { id ->
                                savedBillForShare = BillEntity(
                                    id = id, mode = mode, customerId = cust.id, customerNameSnapshot = cust.name,
                                    customerVillageSnapshot = cust.village, billTimestamp = billTimestamp,
                                    billDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date(billTimestamp)),
                                    shift = shift, quantity = totalKgOrLitres, bagWeightsCsv = bagCsv,
                                    rateApplied = ratePerUnit, totalAmount = todaysTotal, paidAmount = paidAmt,
                                    paymentMethod = method, previousBalanceSnapshot = prevBal
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(14.dp).heightIn(min = 58.dp), shape = RoundedCornerShape(14.dp)
                ) { Icon(Icons.Rounded.CheckCircle, null); Spacer(Modifier.width(8.dp)); Text(strings.saveBill, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, placeholder = { Text(strings.searchCustomerHint) }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                filteredCustomers.forEach { c -> FilterChip(selected = selectedCustomer?.id == c.id, onClick = { selectedCustomer = c }, label = { Text("${c.name} (${c.village})") }) }
            }
            selectedCustomer?.let { cust ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Rate: ₹$ratePerUnit/${if (isFeed) "kg" else "L"}", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = {
                        scope.launch {
                            val yQty = onGetYesterdayQty(cust.id)
                            if (yQty != null) { addedBags.clear(); feedUnit = FeedCalcUnit.KG; currentQtyText = yQty.toString().removeSuffix(".0") }
                            else snackbar.showSnackbar("No previous bill found")
                        }
                    }) { Text(strings.repeatYesterday) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.CalendarToday, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(dFmt.format(Date(billTimestamp)))
                }
                OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(tFmt.format(Date(billTimestamp)))
                }
            }
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isFeed && feedUnit == FeedCalcUnit.MAN) "$qtyInActiveUnit man ($totalKgOrLitres kg)" else "$totalKgOrLitres ${if (isFeed) "kg" else "L"}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("₹ ${inr.format(todaysTotal)}", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (isFeed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = feedUnit == FeedCalcUnit.KG, onClick = { feedUnit = FeedCalcUnit.KG }, modifier = Modifier.weight(1f), label = { Text("per kg") })
                    FilterChip(selected = feedUnit == FeedCalcUnit.MAN, onClick = { feedUnit = FeedCalcUnit.MAN }, modifier = Modifier.weight(1f), label = { Text("per man (40kg)") })
                }
                if (addedBags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        addedBags.forEachIndexed { i, w ->
                            InputChip(selected = true, onClick = { addedBags.removeAt(i) }, label = { Text("Bag ${i + 1}: $w ${if (feedUnit == FeedCalcUnit.MAN) "man" else "kg"}") }, trailingIcon = { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp)) })
                        }
                    }
                }
                Button(enabled = currentTyped > 0, onClick = { addedBags.add(currentTyped); currentQtyText = "0" }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("+ Add Bag ($currentQtyText ${if (feedUnit == FeedCalcUnit.MAN) "man" else "kg"})")
                }
            }
            val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(".", "0", "DEL"))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                keys.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { k ->
                            ElevatedButton(
                                onClick = {
                                    currentQtyText = when (k) {
                                        "DEL" -> if (currentQtyText.length <= 1) "0" else currentQtyText.dropLast(1)
                                        "." -> if (currentQtyText.contains(".")) currentQtyText else "$currentQtyText."
                                        else -> if (currentQtyText == "0") k else currentQtyText + k
                                    }
                                },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                if (k == "DEL") Icon(Icons.AutoMirrored.Rounded.Backspace, null)
                                else Text(k, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Prev Bal: ₹${inr.format(prevBal)} | Total Due: ₹${inr.format(totalDue)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = paidText, onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(strings.paidNow) }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { paidText = totalDue.coerceAtLeast(0.0).toInt().toString() }, colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PaidGreen)) { Text(strings.fullPayment) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !payByUpi, onClick = { payByUpi = false }, label = { Text(strings.cash) }, modifier = Modifier.weight(1f))
                        FilterChip(selected = payByUpi, onClick = { payByUpi = true }, label = { Text(strings.upi) }, modifier = Modifier.weight(1f))
                    }
                    Text("Remaining: ₹${inr.format(remaining)}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = billTimestamp)
        DatePickerDialog(onDismissRequest = { showDatePicker = false }, confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { billTimestamp = it }; showDatePicker = false }) { Text("OK") } }) { DatePicker(state = state) }
    }
    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = billTimestamp }
        val state = rememberTimePickerState(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false)
        AlertDialog(onDismissRequest = { showTimePicker = false }, confirmButton = {
            TextButton(onClick = { cal.set(Calendar.HOUR_OF_DAY, state.hour); cal.set(Calendar.MINUTE, state.minute); billTimestamp = cal.timeInMillis; isMorning = state.hour < 12; showTimePicker = false }) { Text("OK") }
        }, text = { TimePicker(state = state) })
    }
    savedBillForShare?.let { saved ->
        val msg = ReceiptAndPdfHelper.buildBillText(shopName, saved, remaining, isHi)
        AlertDialog(
            onDismissRequest = { savedBillForShare = null },
            title = { Text(strings.billSaved) },
            text = { Text("Total: ₹${inr.format(saved.totalAmount)}") },
            confirmButton = {
                Button(onClick = {
                    savedBillForShare = null; addedBags.clear(); currentQtyText = "0"; paidText = "0"
                    scope.launch { val r = snackbar.showSnackbar(strings.billSaved, actionLabel = strings.undo); if (r == SnackbarResult.ActionPerformed) onUndoBill() }
                }) { Text(strings.newBill) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { ReceiptAndPdfHelper.openWhatsAppWithMessage(context, selectedCustomer?.phone, msg) }) { Text("WhatsApp") }
                    TextButton(onClick = { ReceiptAndPdfHelper.generateAndSharePdf(context, "Bill_${saved.id}", shopName, msg.replace("*", "").lines()) }) { Text("PDF") }
                    TextButton(onClick = {
                        scope.launch {
                            val bmp = printerManager.renderReceiptBitmap(shopName, msg.replace("*", "").lines(), "Thank you!", printerManager.getSavedPaperWidth())
                            printerManager.printReceiptBitmap(bmp).onFailure { snackbar.showSnackbar(it.message ?: "No printer") }
                        }
                    }) { Text("Print") }
                }
            }
        )
    }
}