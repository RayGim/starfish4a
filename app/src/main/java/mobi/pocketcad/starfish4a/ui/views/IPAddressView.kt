package mobi.pocketcad.starfish4a.ui.views

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.constraintlayout.widget.ConstraintLayout
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.utils.QrCodeHelper
import mobi.pocketcad.starfish4a.viewmodel.IPAddress
import mobi.pocketcad.starfish4a.viewmodel.IPAddressType

class IPAddressView @JvmOverloads
constructor(
    private val ctx: Context,
    private val attributeSet: AttributeSet? = null,
    private val defStyleAttr: Int = 0
) : ConstraintLayout(ctx, attributeSet, defStyleAttr) {
    private val ipAddressView: ConstraintLayout
    private val connectionTypeIcon: ImageView
    private val ipAddressTextView: TextView
    private val qrCodeButton: ImageButton
    private var currentIpAddress: IPAddress = IPAddress(IPAddressType.Wifi, "")

    init {
        val inflater = ctx.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        inflater.inflate(R.layout.view_ip_address, this)
        ipAddressView = findViewById(R.id.ipAddressView)
        connectionTypeIcon = findViewById(R.id.connectionTypeIcon)
        ipAddressTextView = findViewById(R.id.ipAddressTextView)
        qrCodeButton = findViewById(R.id.qrCodeButton)

        ipAddressView.setOnClickListener {
            // copy ipAddressTextView.text to clipboard
            val clipboard =
                ctx.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Starfish4a", ipAddressTextView.text))

            // Only show a toast for Android 12 and lower.
            if (Build.VERSION.SDK_INT <= 32) { // API 32 is Android 12
                Toast.makeText(
                    context,
                    ctx.getString(R.string.ip_address_copied_to_clipboard),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        qrCodeButton.setOnClickListener {
            if (currentIpAddress.address.isNotBlank()) {
                val url = QrCodeHelper.buildHttpUrl(currentIpAddress.address, currentIpAddress.port)
                QrCodeHelper.showUrlQrDialog(context, url)
            }
        }
    }

    var ipAddress: IPAddress
        get() = currentIpAddress
        set(value) {
            currentIpAddress = value
            connectionTypeIcon.setImageResource(
                when (value.type) {
                    IPAddressType.Wifi -> R.drawable.wifi
                    IPAddressType.Cellular -> R.drawable.cellular
                    IPAddressType.Ethernet -> R.drawable.ethernet
                    IPAddressType.VPN -> R.drawable.vpn
                }
            )
            connectionTypeIcon.imageAlpha = when (value.type) {
                IPAddressType.Cellular -> 100
                else -> 255
            }
            ipAddressTextView.setTypeface(
                null,
                when (value.type) {
                    IPAddressType.Cellular -> android.graphics.Typeface.NORMAL
                    else -> android.graphics.Typeface.BOLD
                }
            )
            ipAddressTextView.text = value.address + if (value.port != "") ":${value.port}" else ""
            qrCodeButton.visibility =
                if (value.type != IPAddressType.Cellular && value.address.isNotBlank()) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
        }
}
