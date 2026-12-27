package mobi.pocketcad.starfish4a.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import mobi.pocketcad.starfish4a.R

object QrCodeHelper {
    fun buildHttpUrl(address: String, port: String): String {
        val host = if (address.contains(":") && !address.startsWith("[")) {
            "[$address]"
        } else {
            address
        }
        return if (port.isNotBlank()) "http://$host:$port" else "http://$host"
    }

    fun generateQrBitmap(content: String, sizePx: Int = 600): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    fun showUrlQrDialog(context: Context, url: String) {
        val density = context.resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val qrSizePx = (240 * density).toInt().coerceIn(480, 720)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, (12 * density).toInt(), pad, (8 * density).toInt())
        }

        val qrImage = ImageView(context).apply {
            setImageBitmap(generateQrBitmap(url, qrSizePx))
            adjustViewBounds = true
            layoutParams = LinearLayout.LayoutParams(qrSizePx, qrSizePx)
            contentDescription = url
        }

        val urlText = TextView(context).apply {
            text = url
            textSize = 15f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(0, (12 * density).toInt(), 0, (4 * density).toInt())
        }

        val hintText = TextView(context).apply {
            text = context.getString(R.string.qr_dialog_hint)
            textSize = 13f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
        }

        container.addView(qrImage)
        container.addView(urlText)
        container.addView(hintText)

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.qr_dialog_title)
            .setView(container)
            .setPositiveButton(R.string.action_ok, null)
            .show()
    }
}
