package com.dairyfeed.billing.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppSection { FEED_SALE, MILK_SALE, DISTRIBUTOR_STOCK }
enum class PaymentStatus { PAID, PART_PAID, PENDING }

object StatusColors {
    val PaidGreen = Color(0xFF2E7D32)
    val PaidBg = Color(0xFFE8F5E9)
    val PendingRed = Color(0xFFC62828)
    val PendingBg = Color(0xFFFFEBEE)
    val PartPaidOrange = Color(0xFFE65100)
    val PartPaidBg = Color(0xFFFFF3E0)
}

@Composable
fun DairyBillingTheme(section: AppSection, darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val targetPrimary = when (section) {
        AppSection.FEED_SALE -> Color(0xFF2E7D32)
        AppSection.MILK_SALE -> Color(0xFF1565C0)
        AppSection.DISTRIBUTOR_STOCK -> Color(0xFF6D4C41)
    }
    val targetBackground = if (darkTheme) Color(0xFF121212) else when (section) {
        AppSection.FEED_SALE -> Color(0xFFF1F8E9)
        AppSection.MILK_SALE -> Color(0xFFE3F2FD)
        AppSection.DISTRIBUTOR_STOCK -> Color(0xFFFFF8E1)
    }
    val primary by animateColorAsState(targetPrimary, tween(300), label = "primary")
    val background by animateColorAsState(targetBackground, tween(300), label = "bg")

    val colorScheme = if (darkTheme) {
        darkColorScheme(primary = primary, onPrimary = Color.White, background = background, surface = Color(0xFF1E1E1E), onSurface = Color(0xFFF5F5F5), surfaceVariant = Color(0xFF2A2A2A))
    } else {
        lightColorScheme(primary = primary, onPrimary = Color.White, background = background, surface = Color.White, onSurface = Color(0xFF1A1C19), surfaceVariant = Color(0xFFF4F4F4))
    }

    val typography = Typography(
        headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal),
        bodyMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
        labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold)
    )
    MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}