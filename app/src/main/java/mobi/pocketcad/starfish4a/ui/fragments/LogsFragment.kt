package mobi.pocketcad.starfish4a.ui.fragments

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.LogEntry
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.getTypeEmoji
import mobi.pocketcad.starfish4a.utils.PublicExportManager
import org.koin.android.ext.android.inject

class LogsFragment : Fragment() {
    private val logger: LoggerRepository by inject()
    private val exportManager: PublicExportManager by inject()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_logs, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val terminalView = view.findViewById<TextView>(R.id.terminalView)
        val enableAutoScroll = view.findViewById<CheckBox>(R.id.enableAutoScroll)
        val scrollView = view.findViewById<NestedScrollView>(R.id.scrollView)
        val shareLogsButton = view.findViewById<View>(R.id.shareLogsButton)
        val saveLogsButton = view.findViewById<View>(R.id.saveLogsButton)

        val pendingEntries = mutableListOf<LogEntry>()
        val logBuffer = StringBuilder()

        viewLifecycleOwner.lifecycleScope.launch {
            logger.logHistoryFlow.collect { entry ->
                pendingEntries.add(entry)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                if (pendingEntries.isNotEmpty()) {
                    pendingEntries.forEach { entry ->
                        logBuffer.append(entry.type.getTypeEmoji())
                            .append(' ')
                            .append(entry.entry)
                            .append('\n')
                    }
                    pendingEntries.clear()
                    terminalView.text = logBuffer.toString()

                    if (enableAutoScroll.isChecked) {
                        scrollView.post {
                            scrollView.fullScroll(View.FOCUS_DOWN)
                        }
                    }
                }
                delay(250L)
            }
        }

        shareLogsButton.setOnClickListener {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, terminalView.text.toString())
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_logs)))
        }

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
}
