package mobi.pocketcad.starfish4a.ui.views

import android.content.Context
import android.graphics.PorterDuff
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.view.setPadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.ServerStatus
import mobi.pocketcad.starfish4a.viewmodel.IPAddress

class IPAddressListAdapter(private val dataSet: Array<IPAddress>) :
    RecyclerView.Adapter<IPAddressListAdapter.ViewHolder>() {
    class ViewHolder(val ipAddressView: IPAddressView) : RecyclerView.ViewHolder(ipAddressView) {}

    override fun onCreateViewHolder(viewGroup: ViewGroup, viewType: Int): ViewHolder {
        val view = IPAddressView(viewGroup.context)
        return ViewHolder(view)
    }

    override fun getItemCount(): Int {
        return dataSet.size
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.ipAddressView.ipAddress = dataSet[position]
    }
}

class StatusView @JvmOverloads
constructor(
    private val ctx: Context,
    private val attributeSet: AttributeSet? = null,
    private val defStyleAttr: Int = 0
) : ConstraintLayout(ctx, attributeSet, defStyleAttr) {

    var onActionClicked: () -> Unit = {}
    private val iconCircle: FrameLayout
    private val iconView: ImageView
    private val titleText: TextView
    private val subtitleText: TextView
    private val ipAddressList: RecyclerView
    private val actionButton: ImageButton
    private val warningText: TextView

    init {
        val inflater = ctx.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        inflater.inflate(R.layout.view_status_card, this)
        iconCircle = findViewById(R.id.iconCircle)
        iconView = findViewById(R.id.iconView)
        titleText = findViewById(R.id.titleText)
        subtitleText = findViewById(R.id.subtitleText)
        ipAddressList = findViewById(R.id.ipAddressList)
        actionButton = findViewById(R.id.actionButton)
        warningText = findViewById(R.id.warningText)
        setPadding(12)
        attributeSet?.apply {
            val styledAttributes =
                context.obtainStyledAttributes(this, R.styleable.StatusView, 0, 0)
            val titleValue = styledAttributes.getString(R.styleable.StatusView_title)
            val subtitleValue = styledAttributes.getString(R.styleable.StatusView_subtitle)
            val icon = styledAttributes.getDrawable(R.styleable.StatusView_icon)
            val iconColor = styledAttributes.getColor(R.styleable.StatusView_iconColor, 0)

            val backgroundDrawable = ContextCompat.getDrawable(context, R.drawable.circle_drawable)?.mutate()
            backgroundDrawable!!.setColorFilter(iconColor, PorterDuff.Mode.SRC_ATOP)
            iconCircle.background = backgroundDrawable

            iconView.setImageDrawable(icon)
            titleText.text = titleValue
            subtitleText.text = subtitleValue
            styledAttributes.recycle()
            ipAddressList.adapter = IPAddressListAdapter(arrayOf())
            ipAddressList.layoutManager = LinearLayoutManager(context)
        }

        actionButton.setOnClickListener {
            onActionClicked()
        }
    }

    fun setIconCircleColor(@ColorRes colorRes: Int) {
        val backgroundDrawable = ContextCompat.getDrawable(context, R.drawable.circle_drawable)?.mutate()
        val color = ContextCompat.getColor(context, colorRes)
        backgroundDrawable!!.setColorFilter(color, PorterDuff.Mode.SRC_ATOP)
        iconCircle.background = backgroundDrawable
    }

    fun setTextColors(@ColorRes titleColorRes: Int, @ColorRes subtitleColorRes: Int) {
        titleText.setTextColor(ContextCompat.getColor(context, titleColorRes))
        subtitleText.setTextColor(ContextCompat.getColor(context, subtitleColorRes))
    }

    fun setDrawableAndColor(@DrawableRes resource: Int, @ColorRes colorRes: Int) {
        val backgroundDrawable = ContextCompat.getDrawable(context, resource)?.mutate()
        val color = ContextCompat.getColor(context, colorRes)
        backgroundDrawable!!.setColorFilter(color, PorterDuff.Mode.SRC_ATOP)
        actionButton.background = backgroundDrawable
    }

    var title: String
        get() = ""
        set(value) {
            titleText.text = value
        }

    var subtitle: String
        get() = ""
        set(value) {
            subtitleText.text = value
        }
    var showIpAddresses: Boolean
        get() = false
        set(value) {
            if (value) {
                ipAddressList.visibility = VISIBLE
                subtitleText.visibility = GONE
                warningText.visibility = if (warningText.text.isEmpty()) GONE else VISIBLE
            } else {
                ipAddressList.visibility = GONE
                subtitleText.visibility = VISIBLE
                warningText.visibility = GONE
            }
        }

    var ipAddresses: Array<IPAddress>
        get() = arrayOf()
        set(value) {
            ipAddressList.adapter = IPAddressListAdapter(value)
        }
    var warning: String
        get() = ""
        set(value) {
            warningText.text = value
            warningText.visibility = if (value.isEmpty() || ipAddressList.visibility != VISIBLE) GONE else VISIBLE
        }
}


