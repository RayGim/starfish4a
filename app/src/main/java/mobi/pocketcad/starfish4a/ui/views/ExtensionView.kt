package mobi.pocketcad.starfish4a.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater

import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.constraintlayout.widget.ConstraintLayout
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.ExtensionStatus
import mobi.pocketcad.starfish4a.repository.ExtensionsRepository
import mobi.pocketcad.starfish4a.repository.RegisteredExtension

class ExtensionView @JvmOverloads
constructor(private val ctx: Context, private val extensionsRepository: ExtensionsRepository, private val attributeSet: AttributeSet? = null, private val defStyleAttr: Int = 0)
    : ConstraintLayout(ctx, attributeSet, defStyleAttr) {

    var onActionClicked: () -> Unit = {}
    private val titleText: TextView
    private val subtitleText: TextView
    private val extensionEnabled: SwitchCompat

    init {
        val inflater = ctx.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        inflater.inflate(R.layout.extension_view, this)
        titleText = findViewById(R.id.titleText)
        subtitleText = findViewById(R.id.subtitleText)
        extensionEnabled = findViewById(R.id.extensionEnabled)
    }

    fun setExtensionDescription(extensionInfo: RegisteredExtension) {
        titleText.text = extensionInfo.title

        subtitleText.text = when (extensionInfo.status) {
            ExtensionStatus.Stopped -> context.getString(R.string.extension_status_stopped, extensionInfo.description)
            ExtensionStatus.Running -> context.getString(R.string.extension_status_running, extensionInfo.description)
            else -> context.getString(R.string.extension_status_crashed, extensionInfo.description)
        }


        extensionEnabled.isChecked = extensionsRepository.getExtensionSettings(extensionInfo.name)?.enabled ?: false
        extensionEnabled.setOnCheckedChangeListener { _, checked ->
            extensionsRepository.modifyExtensionSetting(extensionInfo.name, checked)
        }
    }
}