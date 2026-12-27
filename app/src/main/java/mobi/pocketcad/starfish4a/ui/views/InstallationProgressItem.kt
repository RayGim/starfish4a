package mobi.pocketcad.starfish4a.ui.views

import android.animation.LayoutTransition
import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.Log
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isGone
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.ServerStatus
import mobi.pocketcad.starfish4a.utils.animatedAlpha
import mobi.pocketcad.starfish4a.utils.getArchString

class InstallationProgressItem @JvmOverloads
constructor(private val ctx: Context, private val attributeSet: AttributeSet? = null, private val defStyleAttr: Int = 0)
    : ConstraintLayout(ctx, attributeSet, defStyleAttr) {

    private val contentTextView: TextView
    private val spinnerView: ProgressBar
    private val doneIconView: ImageView

    init {
        val inflater = ctx.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        inflater.inflate(R.layout.view_installation_item, this)
        contentTextView = findViewById(R.id.contentTextView)
        spinnerView = findViewById(R.id.spinnerView)
        doneIconView = findViewById(R.id.doneIconView)
        layoutTransition = LayoutTransition()
    }

    var status: ServerStatus
        get() = ServerStatus.Stopped
        set(value) {
            contentTextView.text = when (value) {
                ServerStatus.DownloadingBootstrap -> resources.getString(R.string.installation_step_downloading, getArchString())
                ServerStatus.ExtractingBootstrap -> resources.getString(R.string.installation_step_extracting, getArchString())
                ServerStatus.BootingUp -> resources.getString(R.string.installation_step_bootup)
                ServerStatus.Running -> resources.getString(R.string.installation_step_done)
                ServerStatus.InstallationError -> resources.getString(R.string.installation_error)
                else -> resources.getString(R.string.status_unknown)
            }
        }

    var statusText: String
        get() = contentTextView.text.toString()
        set(value) {
            contentTextView.text = value
        }
    var isLoading: Boolean
        get() = false
        set(value) {
            spinnerView.isGone = !value
            doneIconView.isGone = value
            if (!value) {
                contentTextView.animatedAlpha = 0.4F
                contentTextView.typeface = Typeface.DEFAULT
            } else {
                contentTextView.animatedAlpha = 1F
                contentTextView.typeface = Typeface.DEFAULT_BOLD
            }
        }

    fun setUpcoming() {
        spinnerView.isGone = true
        doneIconView.isGone = true
        contentTextView.animatedAlpha = 0.4F
        contentTextView.typeface = Typeface.DEFAULT
    }

}