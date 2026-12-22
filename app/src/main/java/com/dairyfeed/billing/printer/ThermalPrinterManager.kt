package com.dairyfeed.billing.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

enum class PrinterPaperWidth(val widthPx: Int, val label: String) {
    MM_58(384, "58mm"),
    MM_80(576, "80mm")
}

class ThermalPrinterManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("printer_prefs", Context.MODE_PRIVATE)
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun getSavedPaperWidth(): PrinterPaperWidth {
        val name = prefs.getString("paper_width", PrinterPaperWidth.MM_58.name)
        return runCatching { PrinterPaperWidth.valueOf(name!!) }.getOrDefault(PrinterPaperWidth.MM_58)
    }

    fun savePaperWidth(width: PrinterPaperWidth) { prefs.edit().putString("paper_width", width.name).apply() }
    fun getSavedPrinterAddress(): String? = prefs.getString("printer_address", null)
    fun savePrinterDevice(device: BluetoothDevice) { prefs.edit().putString("printer_address", device.address).apply() }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(): List<BluetoothDevice> {
        if (!hasBluetoothPermission()) return emptyList()
        val adapter: BluetoothAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return adapter.bondedDevices?.toList().orEmpty()
    }

    fun renderReceiptBitmap(header: String, bodyLines: List<String>, footer: String, paperWidth: PrinterPaperWidth): Bitmap {
        val width = paperWidth.widthPx
        val pad = 12
        val contentWidth = width - pad * 2
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (paperWidth == PrinterPaperWidth.MM_58) 26f else 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (paperWidth == PrinterPaperWidth.MM_58) 22f else 26f
        }

        val headerLayout = StaticLayout.Builder.obtain(header, 0, header.length, headerPaint, contentWidth).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val bodyText = bodyLines.joinToString("\n")
        val bodyLayout = StaticLayout.Builder.obtain(bodyText, 0, bodyText.length, bodyPaint, contentWidth).setLineSpacing(6f, 1f).build()
        val footerLayout = StaticLayout.Builder.obtain(footer, 0, footer.length, bodyPaint, contentWidth).setAlignment(Layout.Alignment.ALIGN_CENTER).build()

        val totalHeight = pad + headerLayout.height + 16 + bodyLayout.height + 16 + footerLayout.height + 24
        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = pad.toFloat()
        canvas.save(); canvas.translate(pad.toFloat(), y); headerLayout.draw(canvas); canvas.restore()
        y += headerLayout.height + 8f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, bodyPaint)
        y += 8f
        canvas.save(); canvas.translate(pad.toFloat(), y); bodyLayout.draw(canvas); canvas.restore()
        y += bodyLayout.height + 8f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, bodyPaint)
        y += 8f
        canvas.save(); canvas.translate(pad.toFloat(), y); footerLayout.draw(canvas); canvas.restore()
        return bitmap
    }

    @SuppressLint("MissingPermission")
    suspend fun printReceiptBitmap(bitmap: Bitmap): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasBluetoothPermission()) return@withContext Result.failure(IllegalStateException("Bluetooth permission not granted"))
        val address = getSavedPrinterAddress() ?: return@withContext Result.failure(IllegalStateException("No printer selected in Settings"))
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return@withContext Result.failure(IllegalStateException("Bluetooth unavailable"))
        if (!adapter.isEnabled) return@withContext Result.failure(IllegalStateException("Please turn ON Bluetooth"))

        val device = adapter.getRemoteDevice(address)
        return@withContext try {
            adapter.cancelDiscovery()
            device.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
                socket.connect()
                val out = socket.outputStream
                out.write(byteArrayOf(0x1B, 0x40))
                out.write(bitmapToEscPosRaster(bitmap))
                out.write(byteArrayOf(0x1B, 0x64, 0x04))
                out.write(byteArrayOf(0x1D, 0x56, 0x01))
                out.flush()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Printer not connected: ${e.localizedMessage}"))
        }
    }

    private fun bitmapToEscPosRaster(bmp: Bitmap): ByteArray {
        val width = bmp.width
        val height = bmp.height
        val widthBytes = width / 8
        val out = ByteArrayOutputStream()
        out.write(0x1D); out.write(0x76); out.write(0x30); out.write(0x00)
        out.write(widthBytes % 256); out.write(widthBytes / 256)
        out.write(height % 256); out.write(height / 256)
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        for (y in 0 until height) {
            for (xByte in 0 until widthBytes) {
                var byteVal = 0
                for (bit in 0 until 8) {
                    val color = pixels[y * width + (xByte * 8 + bit)]
                    val lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
                    if (lum < 128) byteVal = byteVal or (0x80 shr bit)
                }
                out.write(byteVal)
            }
        }
        return out.toByteArray()
    }
}