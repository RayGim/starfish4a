package mobi.pocketcad.starfish4a.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.utils.PrinterAliasHelper

fun showServerAliasDialog(
    context: Context,
    currentCustomAlias: String?,
    defaultDeviceName: String,
    suggestedUsbName: String?,
    onSave: (String) -> Unit
) {
    val contentView = LayoutInflater.from(context).inflate(R.layout.dialog_server_alias, null)
    val messageView = contentView.findViewById<TextView>(R.id.aliasDialogMessage)
    val editText = contentView.findViewById<TextInputEditText>(R.id.aliasEditText)
    val byteCounterText = contentView.findViewById<TextView>(R.id.aliasByteCounterText)
    val usbChip = contentView.findViewById<Chip>(R.id.aliasUsbSuggestionChip)

    messageView.text = context.getString(R.string.server_alias_dialog_message, defaultDeviceName)

    val initialValue = PrinterAliasHelper.sanitizeAlias(currentCustomAlias)
    editText.setText(initialValue)
    editText.setSelection(initialValue.length)

    fun updateByteCounter(text: String) {
        val bytes = PrinterAliasHelper.utf8ByteLength(text)
        byteCounterText.text = context.getString(
            R.string.server_alias_bytes_counter,
            bytes,
            PrinterAliasHelper.MAX_MDNS_NAME_BYTES
        )
    }
    updateByteCounter(initialValue)

    var isClamping = false
    editText.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            if (isClamping || s == null) return
            val current = s.toString()
            if (PrinterAliasHelper.utf8ByteLength(current) > PrinterAliasHelper.MAX_MDNS_NAME_BYTES) {
                isClamping = true
                val truncated = PrinterAliasHelper.truncateUtf8Bytes(
                    current,
                    PrinterAliasHelper.MAX_MDNS_NAME_BYTES
                )
                s.replace(0, s.length, truncated)
                isClamping = false
                updateByteCounter(truncated)
            } else {
                updateByteCounter(current)
            }
        }
    })

    if (!suggestedUsbName.isNullOrBlank()) {
        usbChip.visibility = View.VISIBLE
        usbChip.text = context.getString(R.string.server_alias_usb_suggestion, suggestedUsbName)
        usbChip.setOnClickListener {
            editText.setText(suggestedUsbName)
            editText.setSelection(suggestedUsbName.length)
        }
    }

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.server_alias_dialog_title)
        .setView(contentView)
        .setPositiveButton(R.string.server_alias_action_save) { _, _ ->
            onSave(editText.text?.toString().orEmpty())
        }
        .setNeutralButton(R.string.server_alias_action_reset) { _, _ ->
            onSave("")
        }
        .setNegativeButton(R.string.exit_action_cancel, null)
        .create()

    editText.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_DONE) {
            onSave(editText.text?.toString().orEmpty())
            dialog.dismiss()
            true
        } else {
            false
        }
    }

    dialog.show()
}
