package com.dairyfeed.billing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.ui.i18n.AppStrings
import com.dairyfeed.billing.ui.theme.AppSection
import com.dairyfeed.billing.ui.theme.PaymentStatus
import com.dairyfeed.billing.ui.theme.StatusColors

@Composable
fun TopSectionSwitch(currentSection: AppSection, onSectionChange: (AppSection) -> Unit, strings: AppStrings) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SwitchTab(currentSection == AppSection.FEED_SALE, Icons.Rounded.Inventory2, strings.feedSale, Color(0xFF2E7D32), Modifier.weight(1f)) { onSectionChange(AppSection.FEED_SALE) }
        SwitchTab(currentSection == AppSection.MILK_SALE, Icons.Rounded.WaterDrop, strings.milkSale, Color(0xFF1565C0), Modifier.weight(1f)) { onSectionChange(AppSection.MILK_SALE) }
        SwitchTab(currentSection == AppSection.DISTRIBUTOR_STOCK, Icons.Rounded.LocalShipping, strings.distributorStock, Color(0xFF6D4C41), Modifier.weight(1.25f)) { onSectionChange(AppSection.DISTRIBUTOR_STOCK) }
    }
}

@Composable
private fun SwitchTab(selected: Boolean, icon: ImageVector, label: String, selectedColor: Color, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (selected) selectedColor else Color.Transparent
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StatusBadge(status: PaymentStatus, strings: AppStrings) {
    val (bg, fg, icon, text) = when (status) {
        PaymentStatus.PAID -> listOf(StatusColors.PaidBg, StatusColors.PaidGreen, Icons.Rounded.CheckCircle, strings.paid)
        PaymentStatus.PENDING -> listOf(StatusColors.PendingBg, StatusColors.PendingRed, Icons.Rounded.Error, strings.pending)
        PaymentStatus.PART_PAID -> listOf(StatusColors.PartPaidBg, StatusColors.PartPaidOrange, Icons.Rounded.Timelapse, strings.partPaid)
    }
    Row(
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg as Color).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon as ImageVector, null, tint = fg as Color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text as String, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}