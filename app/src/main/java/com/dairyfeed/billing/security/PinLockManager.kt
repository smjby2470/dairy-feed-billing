package com.dairyfeed.billing.security

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dairyfeed.billing.ui.theme.StatusColors
import java.security.MessageDigest

class PinLockManager(context: Context) {
    private val prefs = context.getSharedPreferences("pin_prefs", Context.MODE_PRIVATE)
    fun isPinEnabled(): Boolean = prefs.getString("pin_hash", null) != null
    fun setPin(pin: String) { prefs.edit().putString("pin_hash", sha256(pin)).apply() }
    fun clearPin() { prefs.edit().remove("pin_hash").apply() }
    fun verifyPin(pin: String): Boolean {
        val saved = prefs.getString("pin_hash", null) ?: return true
        return saved == sha256(pin)
    }
    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("dairy_salt_$input".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

@Composable
fun PinLockScreen(isHi: Boolean, onVerify: (String) -> Boolean, onUnlocked: () -> Unit) {
    var entered by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    fun onDigit(d: String) {
        if (entered.length >= 4) return
        showError = false
        val next = entered + d
        entered = next
        if (next.length == 4) {
            if (onVerify(next)) onUnlocked() else { showError = true; entered = "" }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(if (isHi) "ऐप अनलॉक करने के लिए पिन दर्ज करें" else "Enter 4-Digit PIN to Unlock", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { idx ->
                Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(if (idx < entered.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)))
            }
        }
        if (showError) {
            Spacer(Modifier.height(10.dp))
            Text(if (isHi) "गलत पिन, फिर से प्रयास करें" else "Wrong PIN, please try again", color = StatusColors.PendingRed, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(28.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "DEL"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { key ->
                        if (key.isEmpty()) Spacer(Modifier.weight(1f).height(58.dp))
                        else ElevatedButton(
                            onClick = { if (key == "DEL") { if (entered.isNotEmpty()) entered = entered.dropLast(1) } else onDigit(key) },
                            modifier = Modifier.weight(1f).height(58.dp), shape = RoundedCornerShape(14.dp)
                        ) {
                            if (key == "DEL") Icon(Icons.AutoMirrored.Rounded.Backspace, null)
                            else Text(key, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}