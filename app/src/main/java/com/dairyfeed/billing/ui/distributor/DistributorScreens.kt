package com.dairyfeed.billing.ui.distributor

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.NumberFormat
import java.util.*

@Composable
fun LowStockWarningBanner(mode: SaleMode, remainingUnits: Double, thresholdUnits: Double, isHi: Boolean, onAddPurchaseClick: () -> Unit) {
    if (remainingUnits > thresholdUnits) return
    val isFeed = mode == SaleMode.FEED
    val msg = if (isFeed) {
        val man = remainingUnits / 40.0
        if (isHi) "कम चारा स्टॉक: केवल ${"%.1f".format(remainingUnits)} kg (${"%.2f".format(man)} मन) बचा!"
        else "Low Feed Stock: Only ${"%.1f".format(remainingUnits)} kg (${"%.2f".format(man)} man) left!"
    } else {
        if (isHi) "कम दूध स्टॉक: केवल ${"%.1f".format(remainingUnits)} L बचा!"
        else "Low Milk Stock: Only ${"%.1f".format(remainingUnits)} L left!"
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = StatusColors.PendingBg), border = BorderStroke(1.dp, StatusColors.PendingRed)) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, null, tint = StatusColors.PendingRed); Spacer(Modifier.width(8.dp))
                Text(msg, color = StatusColors.PendingRed, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            TextButton(onClick = onAddPurchaseClick) { Text(if (isHi) "+ खरीदें" else "+ Buy", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun DistributorHubScreen(
    uiState: DistributorStockUiState, isHi: Boolean,
    onSearchChange: (String) -> Unit,
    onSaveDistributor: (Long?, String, String, String, Double) -> Unit,
    onSaveFeedPurchase: (DistributorEntity, String, FeedCalcUnit, Double, Double, Double, PaymentMethod, Long) -> Unit,
    onSaveMilkPurchase: (DistributorEntity, Double, Double, Double, PaymentMethod, Long) -> Unit,
    onEditPurchase: (PurchaseEntity, String?, Double, Double, Double, PaymentMethod, Long) -> Unit,
    onCancelPurchase: (Long, String?) -> Unit,
    onPayDistributor: (DistributorEntity, Double, PaymentMethod, Long, String?) -> Unit,
    onRecordWastage: (SaleMode, Double, String, Long) -> Unit,
    onUpdateThreshold: (SaleMode, Double) -> Unit,
    onClearMessage: () -> Unit
) {
    val inr = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }
    val snackbar = remember { SnackbarHostState() }
    var showAddDist by remember { mutableStateOf(false) }
    var editingDist by remember { mutableStateOf<DistributorEntity?>(null) }
    var showNewPurchase by remember { mutableStateOf(false) }
    var showPayDist by remember { mutableStateOf(false) }
    var showWastageDialog by remember { mutableStateOf(false) }
    var editingPurchase by remember { mutableStateOf<PurchaseEntity?>(null) }
    var showPayableOnly by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message) { uiState.message?.let { snackbar.showSnackbar(it); onClearMessage() } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }) { innerPadding ->
        LazyColumn(modifier = Modifier.padding(innerPadding).fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            item { LowStockWarningBanner(SaleMode.FEED, uiState.feedStockKg, uiState.feedLowThreshold, isHi) { showNewPurchase = true } }
            item { LowStockWarningBanner(SaleMode.MILK, uiState.milkStockLitres, uiState.milkLowThreshold, isHi) { showNewPurchase = true } }
            item {
                val feedMan = uiState.feedStockKg / 40.0
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (isHi) "वर्तमान स्टॉक" else "Current Stock", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Cattle Feed", fontSize = 14.sp)
                                Text("${"%.1f".format(uiState.feedStockKg)} kg", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("${"%.2f".format(feedMan)} man", fontSize = 14.sp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Milk", fontSize = 14.sp)
                                Text("${"%.1f".format(uiState.milkStockLitres)} L", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("Alert < ${uiState.milkLowThreshold}L", fontSize = 14.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showWastageDialog = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(if (isHi) "खराब स्टॉक" else "Wastage") }
                            OutlinedButton(onClick = { onUpdateThreshold(SaleMode.FEED, if (uiState.feedLowThreshold == 100.0) 120.0 else 100.0) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Limit: ${uiState.feedLowThreshold.toInt()}kg") }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showNewPurchase = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.AddShoppingCart, null); Spacer(Modifier.width(8.dp))
                        Text(if (isHi) "नई खरीद (चारा / दूध)" else "New Purchase (Feed / Milk)", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { showPayDist = true }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) { Text(if (isHi) "विक्रेता को दें" else "Pay Distributor") }
                        OutlinedButton(onClick = { editingDist = null; showAddDist = true }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) { Text(if (isHi) "नया विक्रेता" else "Add Distributor") }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = StatusColors.PendingBg)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(if (isHi) "कुल देना बाकी है" else "Total Money I Owe", fontSize = 14.sp)
                            Text("₹ ${inr.format(uiState.totalPayable)}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = StatusColors.PendingRed)
                        }
                        FilterChip(selected = showPayableOnly, onClick = { showPayableOnly = !showPayableOnly }, modifier = Modifier.heightIn(min = 48.dp), label = { Text(if (isHi) "केवल बाकी" else "To Pay Only") })
                    }
                }
            }
            item { OutlinedTextField(value = uiState.searchQuery, onValueChange = onSearchChange, placeholder = { Text("Search distributor...") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }

            val listToShow = if (showPayableOnly) uiState.payableDistributors else uiState.distributors
            if (listToShow.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.LocalShipping, null, modifier = Modifier.size(48.dp))
                            Text("No distributors yet", fontWeight = FontWeight.Bold)
                            Button(onClick = { editingDist = null; showAddDist = true }) { Text("Add Distributor") }
                        }
                    }
                }
            } else {
                items(listToShow, key = { "dist_${it.id}" }) { dist ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(dist.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text("${dist.address.ifBlank { "-" }} • ${dist.phone.ifBlank { "-" }}", fontSize = 14.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("₹ ${inr.format(kotlin.math.abs(dist.currentBalance))}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (dist.currentBalance > 0) StatusColors.PendingRed else StatusColors.PaidGreen)
                                Text(if (dist.currentBalance > 0) "To Pay" else if (dist.currentBalance < 0) "Advance" else "Settled", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (dist.currentBalance > 0) StatusColors.PendingRed else StatusColors.PaidGreen)
                            }
                            IconButton(onClick = { editingDist = dist; showAddDist = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Edit, null) }
                        }
                    }
                }
            }

            item { Text(if (isHi) "हाल की खरीद" else "Recent Purchases", style = MaterialTheme.typography.titleMedium) }
            items(uiState.recentPurchases, key = { "pur_${it.id}" }) { p ->
                val desc = if (p.mode == SaleMode.FEED) "${p.feedType} • ${"%.2f".format(p.quantityMan ?: 0.0)} man (${p.quantityUnits} kg)" else "Milk • ${p.quantityUnits} L @ ₹${p.costPerUnit}/L"
                Card(onClick = { if (!p.isCancelled) editingPurchase = p }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (p.isCancelled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) { Text(p.distributorNameSnapshot + if (p.isCancelled) " (CANCELLED)" else "", fontWeight = FontWeight.Bold); Text(desc, fontSize = 14.sp) }
                        Column(horizontalAlignment = Alignment.End) { Text("₹ ${inr.format(p.totalAmount)}", fontWeight = FontWeight.Bold); Text("Paid: ₹${inr.format(p.paidAmount)}", fontSize = 13.sp) }
                    }
                }
            }
        }
    }

    if (showAddDist) AddEditDistributorDialog(editingDist, { showAddDist = false }) { n, p, a, bal -> onSaveDistributor(editingDist?.id, n, p, a, bal); showAddDist = false }
    if (showNewPurchase) NewPurchaseDialog(uiState.distributors, { showNewPurchase = false }, { d, t, u, q, pr, pd, m, ts -> onSaveFeedPurchase(d, t, u, q, pr, pd, m, ts); showNewPurchase = false }, { d, l, r, pd, m, ts -> onSaveMilkPurchase(d, l, r, pd, m, ts); showNewPurchase = false })
    if (showPayDist) PayDistributorDialog(uiState.distributors, { showPayDist = false }) { d, amt, m, ts, note -> onPayDistributor(d, amt, m, ts, note); showPayDist = false }
    if (showWastageDialog) RecordWastageDialog({ showWastageDialog = false }) { mode, qty, reason -> onRecordWastage(mode, qty, reason, System.currentTimeMillis()); showWastageDialog = false }
    editingPurchase?.let { pur -> EditCancelPurchaseDialog(pur, { editingPurchase = null }, { ft, q, pr, pd, m -> onEditPurchase(pur, ft, q, pr, pd, m, pur.purchaseTimestamp); editingPurchase = null }, { reason -> onCancelPurchase(pur.id, reason); editingPurchase = null }) }
}

@Composable
private fun AddEditDistributorDialog(existing: DistributorEntity?, onDismiss: () -> Unit, onSave: (String, String, String, Double) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var oldPending by remember { mutableStateOf(existing?.openingBalance?.takeIf { it != 0.0 }?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add Distributor" else "Edit Distributor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it.filter(Char::isDigit).take(10) }, label = { Text("Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address / Mandi") }, singleLine = true)
                OutlinedTextField(value = oldPending, onValueChange = { oldPending = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Old Pending I Owe (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(name, phone, address, oldPending.toDoubleOrNull() ?: 0.0) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun NewPurchaseDialog(
    distributors: List<DistributorEntity>, onDismiss: () -> Unit,
    onSaveFeed: (DistributorEntity, String, FeedCalcUnit, Double, Double, Double, PaymentMethod, Long) -> Unit,
    onSaveMilk: (DistributorEntity, Double, Double, Double, PaymentMethod, Long) -> Unit
) {
    var mode by remember { mutableStateOf(SaleMode.FEED) }
    var feedCalcUnit by remember { mutableStateOf(FeedCalcUnit.MAN) }
    var selectedDist by remember { mutableStateOf(distributors.firstOrNull()) }
    var feedType by remember { mutableStateOf("Khal") }
    var qtyText by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("0") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }

    val qty = qtyText.toDoubleOrNull() ?: 0.0
    val price = priceText.toDoubleOrNull() ?: 0.0
    val totalKg = if (mode == SaleMode.FEED) (if (feedCalcUnit == FeedCalcUnit.MAN) qty * 40.0 else qty) else qty
    val totalMan = if (feedCalcUnit == FeedCalcUnit.MAN) qty else qty / 40.0
    val pricePerKg = if (feedCalcUnit == FeedCalcUnit.MAN) price / 40.0 else price
    val pricePerMan = if (feedCalcUnit == FeedCalcUnit.MAN) price else price * 40.0
    val purchaseAmount = qty * price
    val prevBal = selectedDist?.currentBalance ?: 0.0
    val totalDue = prevBal + purchaseAmount
    val paid = paidText.toDoubleOrNull() ?: 0.0
    val remaining = totalDue - paid

    fun switchUnit(target: FeedCalcUnit) {
        if (feedCalcUnit == target) return
        val q = qtyText.toDoubleOrNull(); val p = priceText.toDoubleOrNull()
        if (target == FeedCalcUnit.KG) {
            if (q != null && q > 0) qtyText = (q * 40.0).toString().removeSuffix(".0")
            if (p != null && p > 0) priceText = (p / 40.0).toString().removeSuffix(".0")
        } else {
            if (q != null && q > 0) qtyText = (q / 40.0).toString().removeSuffix(".0")
            if (p != null && p > 0) priceText = (p * 40.0).toString().removeSuffix(".0")
        }
        feedCalcUnit = target
    }

    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("New Purchase / Stock In") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == SaleMode.FEED, onClick = { mode = SaleMode.FEED }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Feed") })
                    FilterChip(selected = mode == SaleMode.MILK, onClick = { mode = SaleMode.MILK }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("Milk (L)") })
                }
                if (mode == SaleMode.FEED) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = feedCalcUnit == FeedCalcUnit.MAN, onClick = { switchUnit(FeedCalcUnit.MAN) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("per man (40kg)") })
                        FilterChip(selected = feedCalcUnit == FeedCalcUnit.KG, onClick = { switchUnit(FeedCalcUnit.KG) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text("per kg") })
                    }
                }
                if (distributors.isEmpty()) Text("Please add a distributor first.", color = StatusColors.PendingRed)
                else distributors.take(5).forEach { d -> FilterChip(selected = selectedDist?.id == d.id, onClick = { selectedDist = d }, modifier = Modifier.fillMaxWidth(), label = { Text("${d.name} (Due: ₹${d.currentBalance.toInt()})") }) }
                if (mode == SaleMode.FEED) OutlinedTextField(value = feedType, onValueChange = { feedType = it }, label = { Text("Feed Type") }, singleLine = true)
                OutlinedTextField(value = qtyText, onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (mode == SaleMode.MILK) "Litres" else if (feedCalcUnit == FeedCalcUnit.MAN) "Quantity (man)" else "Quantity (kg)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (mode == SaleMode.MILK) "Rate/L (₹)" else if (feedCalcUnit == FeedCalcUnit.MAN) "Price/man (₹)" else "Price/kg (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                if (qty > 0 && price > 0) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            if (mode == SaleMode.FEED) { Text("${"%.1f".format(totalKg)} kg (${"%.2f".format(totalMan)} man)", fontWeight = FontWeight.Bold); Text("₹${"%.2f".format(pricePerKg)}/kg | ₹${"%.0f".format(pricePerMan)}/man", fontSize = 14.sp) }
                            Text("Amount: ₹${"%.2f".format(purchaseAmount)}", fontWeight = FontWeight.Bold)
                            Text("Prev: ₹$prevBal | Remaining: ₹${"%.2f".format(remaining)}")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = paidText, onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Paid Now (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { paidText = totalDue.coerceAtLeast(0.0).toInt().toString() }, modifier = Modifier.heightIn(min = 52.dp)) { Text("Full") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = method == PaymentMethod.CASH, onClick = { method = PaymentMethod.CASH }, label = { Text("Cash") }, modifier = Modifier.weight(1f))
                    FilterChip(selected = method == PaymentMethod.UPI, onClick = { method = PaymentMethod.UPI }, label = { Text("UPI") }, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(enabled = selectedDist != null && qty > 0 && price > 0, onClick = {
                val dist = selectedDist ?: return@Button
                if (mode == SaleMode.FEED) onSaveFeed(dist, feedType, feedCalcUnit, qty, price, paid, method, System.currentTimeMillis())
                else onSaveMilk(dist, qty, price, paid, method, System.currentTimeMillis())
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PayDistributorDialog(distributors: List<DistributorEntity>, onDismiss: () -> Unit, onSave: (DistributorEntity, Double, PaymentMethod, Long, String?) -> Unit) {
    var selected by remember { mutableStateOf(distributors.firstOrNull()) }
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Pay Distributor (No Purchase)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                distributors.take(5).forEach { d -> FilterChip(selected = selected?.id == d.id, onClick = { selected = d }, modifier = Modifier.fillMaxWidth(), label = { Text("${d.name} • Owe: ₹${d.currentBalance.toInt()}") }) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    val bal = selected?.currentBalance ?: 0.0
                    if (bal > 0) Button(onClick = { amountText = bal.toInt().toString() }) { Text("Full") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = method == PaymentMethod.CASH, onClick = { method = PaymentMethod.CASH }, label = { Text("Cash") }, modifier = Modifier.weight(1f))
                    FilterChip(selected = method == PaymentMethod.UPI, onClick = { method = PaymentMethod.UPI }, label = { Text("UPI") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
            }
        },
        confirmButton = { Button(enabled = selected != null && (amountText.toDoubleOrNull() ?: 0.0) > 0, onClick = { selected?.let { onSave(it, amountText.toDoubleOrNull() ?: 0.0, method, System.currentTimeMillis(), note) } }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordWastageDialog(onDismiss: () -> Unit, onSave: (SaleMode, Double, String) -> Unit) {
    var mode by remember { mutableStateOf(SaleMode.FEED) }
    var qtyText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Record Wasted / Spoiled Stock") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == SaleMode.FEED, onClick = { mode = SaleMode.FEED }, label = { Text("Feed (kg)") }, modifier = Modifier.weight(1f))
                    FilterChip(selected = mode == SaleMode.MILK, onClick = { mode = SaleMode.MILK }, label = { Text("Milk (L)") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = qtyText, onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (mode == SaleMode.FEED) "Wasted Feed (kg)" else "Spoiled Milk (L)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, singleLine = true)
            }
        },
        confirmButton = { Button(enabled = (qtyText.toDoubleOrNull() ?: 0.0) > 0, onClick = { onSave(mode, qtyText.toDoubleOrNull() ?: 0.0, reason) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditCancelPurchaseDialog(purchase: PurchaseEntity, onDismiss: () -> Unit, onEdit: (String?, Double, Double, Double, PaymentMethod) -> Unit, onCancel: (String?) -> Unit) {
    val isFeed = purchase.mode == SaleMode.FEED
    var feedType by remember { mutableStateOf(purchase.feedType ?: "") }
    var qtyText by remember { mutableStateOf((if (isFeed) purchase.quantityMan else purchase.quantityUnits).toString()) }
    var priceText by remember { mutableStateOf((if (isFeed) purchase.pricePerMan else purchase.costPerUnit).toString()) }
    var paidText by remember { mutableStateOf(purchase.paidAmount.toString()) }
    var method by remember { mutableStateOf(purchase.paymentMethod) }
    var confirmCancel by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false }, title = { Text("Confirm Cancel Purchase?") },
            text = { OutlinedTextField(value = cancelReason, onValueChange = { cancelReason = it }, label = { Text("Reason") }) },
            confirmButton = { Button(onClick = { onCancel(cancelReason) }, colors = ButtonDefaults.buttonColors(containerColor = StatusColors.PendingRed)) { Text("Cancel Purchase") } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Back") } }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss, title = { Text("Edit Purchase • ${purchase.distributorNameSnapshot}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isFeed) OutlinedTextField(value = feedType, onValueChange = { feedType = it }, label = { Text("Feed Type") })
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (isFeed) "Quantity (man)" else "Litres") })
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(if (isFeed) "Price/man (₹)" else "Rate/L (₹)") })
                    OutlinedTextField(value = paidText, onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Paid (₹)") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = method == PaymentMethod.CASH, onClick = { method = PaymentMethod.CASH }, label = { Text("Cash") }, modifier = Modifier.weight(1f))
                        FilterChip(selected = method == PaymentMethod.UPI, onClick = { method = PaymentMethod.UPI }, label = { Text("UPI") }, modifier = Modifier.weight(1f))
                    }
                    TextButton(onClick = { confirmCancel = true }, colors = ButtonDefaults.textButtonColors(contentColor = StatusColors.PendingRed)) { Text("Cancel This Purchase") }
                }
            },
            confirmButton = { Button(onClick = { onEdit(feedType, qtyText.toDoubleOrNull() ?: 0.0, priceText.toDoubleOrNull() ?: 0.0, paidText.toDoubleOrNull() ?: 0.0, method) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
        )
    }
}