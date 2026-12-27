package mobi.pocketcad.starfish4a.ui.fragments

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Resources
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.LogEntry
import mobi.pocketcad.starfish4a.repository.LogType
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.getTypeEmoji
import mobi.pocketcad.starfish4a.utils.PublicExportManager
import kotlinx.coroutines.*
import org.koin.android.ext.android.inject


class TerminalSheetDialog: BottomSheetDialogFragment() {
    val logger: LoggerRepository by inject()
    private val exportManager: PublicExportManager by inject()
    var logCache = mutableListOf<LogEntry>()
    var shouldUpdateTermUi = true
    private val refreshRate = 500L

    @SuppressLint("SetTextI18n")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val terminalView = view.findViewById<TextView>(R.id.terminalView)
        val enableAutoScroll = view.findViewById<CheckBox>(R.id.enableAutoScroll)
        val scrollView = view.findViewById<NestedScrollView>(R.id.scrollView)
        val closeDialog = view.findViewById<ImageView>(R.id.closeDialog)
        val shareLogs = view.findViewById<ImageView>(R.id.shareLogs)

        logger.logHistoryFlow.asLiveData().observe(viewLifecycleOwner) {
            logCache.add(it)
        }

        // Update logs every 1/4 second, takes care of rapid logs
        CoroutineScope(Dispatchers.IO).launch {
            while(shouldUpdateTermUi) {
                if (logCache.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (!isAdded || getView() == null) return@withContext
                        var textToDisplay: CharSequence? = terminalView.text

                        logCache.forEach {
                            // Display logs
                            val prefix = it.type.getTypeEmoji()

                            textToDisplay = textToDisplay.toString() + "$prefix ${it.entry}\n"
                        }

                        terminalView.setText(textToDisplay, TextView.BufferType.SPANNABLE)

                        // Auto scroll if enabled
                        if (enableAutoScroll.isChecked) {
                            scrollView.post {
                                scrollView.fullScroll(View.FOCUS_DOWN)
                            }
                        }
                    }

                    logCache.clear()
                }
                delay(refreshRate)
            }
        }


        closeDialog.setOnClickListener {
            dismiss()
        }

        shareLogs.setOnClickListener {
            val shareIntent: Intent = Intent()
            shareIntent.action = Intent.ACTION_SEND
            shareIntent.type = "text/plain"
            shareIntent.putExtra(Intent.EXTRA_TEXT, terminalView.text.toString())
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_logs)))
        }

        val saveLogsButton = view.findViewById<View>(R.id.saveLogsButton)
        saveLogsButton.setOnClickListener {
            val content = terminalView.text.toString()
            saveLogsButton.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                val savedName = exportManager.exportLogText(content)
                withContext(Dispatchers.Main) {
                    if (!isAdded) return@withContext
                    saveLogsButton.isEnabled = true
                    if (savedName != null) {
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.logs_saved_to_downloads, savedName),
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.logs_save_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_terminal_sheet, container, false)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val bottomSheetDialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        bottomSheetDialog.setOnShowListener { dialog: DialogInterface ->
            val dialogc = dialog as BottomSheetDialog
            val bottomSheet =
                dialogc.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet) ?: return@setOnShowListener
            val bottomSheetBehavior: BottomSheetBehavior<*> = BottomSheetBehavior.from(bottomSheet)
            bottomSheetBehavior.peekHeight = Resources.getSystem().displayMetrics.heightPixels
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED)
        }
        return bottomSheetDialog
    }

    override fun onDestroy() {
        super.onDestroy()
        shouldUpdateTermUi = false
    }
}