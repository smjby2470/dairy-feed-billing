package com.dairyfeed.billing.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.data.local.BillEntity
import com.dairyfeed.billing.data.local.SaleMode
import com.dairyfeed.billing.ui.billing.BillingHubUiState
import com.dairyfeed.billing.ui.distributor.DistributorStockUiState
import com.dairyfeed.billing.ui.distributor.LowStockWarningBanner
import com.dairyfeed.billing.ui.i18n.AppStrings
import com.dairyfeed.billing.ui.theme.AppSection
import com.dairyfeed.billing.ui.theme.PaymentStatus
import com.dairyfeed.billing.ui.theme.StatusColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SalesHomeDashboard(
    section: AppSection,
    billState: BillingHubUiState,
    distState: DistributorStockUiState,
    backupFailed: Boolean,
    strings: AppStrings,
    isHi: Boolean,
    onNewBill: () -> Unit,
    onDailyEntry: () -> Unit,
    onAddPayment: () -> Unit,
    onAddCustomer: () -> Unit,
    onExpensesProfit: () -> Unit,
    onGoToPurchase: () -> Unit,
    onGoToBackup: () -> Unit,
    onClickBill: (BillEntity) -> Unit
) {
    val isFeed = section == AppSection.FEED_SALE
    val mode = if (isFeed) SaleMode.FEED else SaleMode.MILK
    val stockLeft = if (isFeed) distState.feedStockKg else distState.milkStockLitres
    val threshold = if (isFeed) distState.feedLowThreshold else distState.milkLowThreshold
    val stockText = if (isFeed) "${"%.1f".format(stockLeft)} kg" else "${"%.1f".format(stockLeft)} L"
    val stockSub = if (isFeed) "${"%.2f".format(stockLeft / 40.0)} man" else (if (isHi) "उपलब्ध" else "Available")
    val inr = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        if (backupFailed) {
            item {
                Card(onClick = onGoToBackup, colors = CardDefaults.cardColors(containerColor = StatusColors.PendingBg), border = BorderStroke(1.dp, StatusColors.PendingRed)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudOff, null, tint = StatusColors.PendingRed)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isHi) "गूगल ड्राइव बैकअप विफल रहा — ठीक करने के लिए टैप करें" else "Google Drive backup failed — tap to fix", color = StatusColors.PendingRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item { LowStockWarningBanner(mode, stockLeft, threshold, isHi, onGoToPurchase) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeStatCard(strings.todaysSales, "₹ ${inr.format(billState.todaySales)}", "${billState.todayBillsCount} Bills", Modifier.weight(1f))
                    HomeStatCard(strings.moneyReceived, "₹ ${inr.format(billState.todayCashReceived + billState.todayUpiReceived)}", "Cash ₹${inr.format(billState.todayCashReceived)} | UPI ₹${inr.format(billState.todayUpiReceived)}", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeStatCard(strings.moneyPending, "₹ ${inr.format(billState.totalPending)}", if (isHi) "कुल बाकी" else "Total Due", Modifier.weight(1f), isPending = true)
                    HomeStatCard(strings.stockLeft, stockText, stockSub, Modifier.weight(1f))
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNewBill, modifier = Modifier.weight(1.2f).heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.AddCircleOutline, null); Spacer(Modifier.width(6.dp))
                        Text(strings.newBill, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(onClick = onDailyEntry, modifier = Modifier.weight(1f).heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.FormatListBulleted, null); Spacer(Modifier.width(4.dp))
                        Text(if (isHi) "दैनिक सूची" else "Daily List", maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAddPayment, modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(12.dp)) { Text(strings.addPayment, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(onClick = onAddCustomer, modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(12.dp)) { Text(strings.addCustomer, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(onClick = onExpensesProfit, modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(12.dp)) { Text(if (isHi) "खर्च/लाभ" else "Profit", maxLines = 1) }
                }
            }
        }
        item { Text(strings.recentEntries, style = MaterialTheme.typography.titleMedium) }
        items(billState.recentBills, key = { it.id }) { b ->
            val unit = if (b.mode == SaleMode.FEED) "kg" else "L"
            val status = when { b.paidAmount >= b.totalAmount -> PaymentStatus.PAID; b.paidAmount > 0 -> PaymentStatus.PART_PAID; else -> PaymentStatus.PENDING }
            Card(onClick = { onClickBill(b) }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (b.isCancelled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.customerNameSnapshot + if (b.isCancelled) " (CANCELLED)" else "", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("${b.quantity} $unit @ ₹${b.rateApplied} • ${timeFmt.format(Date(b.billTimestamp))}", fontSize = 14.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("₹ ${inr.format(b.totalAmount)}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        StatusBadge(status, strings)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatCard(title: String, value: String, sub: String, modifier: Modifier = Modifier, isPending: Boolean = false) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (isPending) StatusColors.PendingRed else MaterialTheme.colorScheme.primary)
            Text(sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}