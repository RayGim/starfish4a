package mobi.pocketcad.starfish4a.ui.views

import android.animation.LayoutTransition
import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.constraintlayout.widget.ConstraintLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.serial.ConnectedUsbDevice
import mobi.pocketcad.starfish4a.serial.SerialDriverClass
import mobi.pocketcad.starfish4a.serial.VirtualSerialDriver
import mobi.pocketcad.starfish4a.serial.getCustomPrinterProber

class UsbDeviceView @JvmOverloads
constructor(private val ctx: Context, private val vsp: VirtualSerialDriver, private val attributeSet: AttributeSet? = null, private val defStyleAttr: Int = 0)
    : ConstraintLayout(ctx, attributeSet, defStyleAttr) {

    private val prober by lazy { getCustomPrinterProber() }
    private val titleText: TextView
    private val vidPidText: TextView
    private val serialDriverText: TextView
    private val selectCheckbox: CheckBox

    init {
        val inflater = ctx.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        inflater.inflate(R.layout.view_usb_devices_item, this)
        titleText = findViewById(R.id.titleText)
        vidPidText = findViewById(R.id.vidPidText)
        serialDriverText = findViewById(R.id.serialDriverText)
        selectCheckbox = findViewById(R.id.selectCheckbox)
        layoutTransition = LayoutTransition()
    }

    fun drawDriverInfo(usbDevice: ConnectedUsbDevice) {
        val driverText = when (usbDevice.driverClass) {
            SerialDriverClass.CDC -> "CDC"
            SerialDriverClass.CH341 -> "CH341"
            SerialDriverClass.PROLIFIC -> "Prolific"
            SerialDriverClass.FTDI -> "FTDI"
            SerialDriverClass.CP21XX -> "CP21xx"
            SerialDriverClass.UNKNOWN -> context.getString(R.string.serial_driver_unknown)
        }

        val baseText = context.getString(R.string.serial_driver_format, driverText)
        serialDriverText.text = if (!usbDevice.autoDetect) {
            context.getString(R.string.serial_driver_tap_to_select, baseText)
        } else {
            baseText
        }
    }

    fun setUsbDevice(usbDevice: ConnectedUsbDevice) {
        vidPidText.text = "VID " + usbDevice.vendorId.toString(16) + " / PID " + usbDevice.productId.toString(16)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            titleText.text = usbDevice.device.productName
        }

        drawDriverInfo(usbDevice)
        selectCheckbox.isChecked = usbDevice.isSelected
        selectCheckbox.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                if (usbDevice.driverClass != SerialDriverClass.UNKNOWN) {
                    vsp.tryToSelectDevice(usbDevice, userInitiated = true)
                } else {
                    selectCheckbox.isChecked = false
                    Toast.makeText(context, context.getString(R.string.no_driver_selected), Toast.LENGTH_LONG).show()
                }
            } else {
                selectCheckbox.isChecked = true
            }
        }


        setOnClickListener {
            openBottomSheet(usbDevice)
        }
    }

    fun openBottomSheet(usbDevice: ConnectedUsbDevice) {
        if (usbDevice.autoDetect) {
            return
        }
        val bottomSheetDialog = BottomSheetDialog(context)
        bottomSheetDialog.setContentView(R.layout.select_driver_bottom_sheet)


        bottomSheetDialog.apply {
            findViewById<View>(R.id.ftdi)?.setOnClickListener {
                usbDevice.driverClass = SerialDriverClass.FTDI
                drawDriverInfo(usbDevice)
                vsp.tryToSelectDevice(usbDevice, userInitiated = true)
                dismiss()
            }

            findViewById<View>(R.id.cp21xx)?.setOnClickListener {
                usbDevice.driverClass = SerialDriverClass.CP21XX
                drawDriverInfo(usbDevice)
                vsp.tryToSelectDevice(usbDevice, userInitiated = true)
                dismiss()
            }

            findViewById<View>(R.id.prolific)?.setOnClickListener {
                usbDevice.driverClass = SerialDriverClass.PROLIFIC
                drawDriverInfo(usbDevice)
                vsp.tryToSelectDevice(usbDevice, userInitiated = true)
                dismiss()
            }

            findViewById<View>(R.id.cdcAcm)?.setOnClickListener {
                usbDevice.driverClass = SerialDriverClass.CDC
                drawDriverInfo(usbDevice)
                vsp.tryToSelectDevice(usbDevice, userInitiated = true)
                dismiss()
            }

            findViewById<View>(R.id.ch341)?.setOnClickListener {
                usbDevice.driverClass = SerialDriverClass.CH341
                drawDriverInfo(usbDevice)
                vsp.tryToSelectDevice(usbDevice, userInitiated = true)
                dismiss()
            }
        }
        bottomSheetDialog.show()
    }
}