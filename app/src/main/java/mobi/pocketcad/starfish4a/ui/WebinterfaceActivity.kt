package mobi.pocketcad.starfish4a.ui

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.utils.ScreenBrightnessHelper
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import org.koin.android.ext.android.inject

const val WEBINTERFACE_ADDRESS = "127.0.0.1:5000"

class WebinterfaceActivity : AppCompatActivity() {
    private val mainPreferences: MainPreferences by inject()
    private lateinit var webview: WebView
    private lateinit var loadingIndicator: ProgressBar

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenBrightnessHelper.applyToWindow(window, mainPreferences.screenBrightnessPercent)
        setContentView(R.layout.activity_webinterface)
        webview = findViewById(R.id.webview)
        loadingIndicator = findViewById(R.id.loadingIndicator)
        webview.webViewClient = WebinterfaceClient(this)
        webview.settings.loadsImagesAutomatically = true
        webview.settings.javaScriptEnabled = true
        webview.settings.domStorageEnabled = true
        webview.settings.userAgentString = "TouchUI"
        webview.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        webview.loadUrl("http://$WEBINTERFACE_ADDRESS")
    }

    override fun onResume() {
        ScreenBrightnessHelper.applyToWindow(window, mainPreferences.screenBrightnessPercent)
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && !isPinned()) {
            startLockTask()
        }
        super.onResume()
    }

    @Suppress("DEPRECATION")
    fun isPinned(): Boolean {
        val activityManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            (activityManager.lockTaskModeState
                    != ActivityManager.LOCK_TASK_MODE_NONE)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP){
            activityManager.isInLockTaskMode
        } else {
            false
        }
    }

    override fun onBackPressed() {
        if (!isPinned()){
            super.onBackPressed()
        } else if (webview.canGoBack()) {
            webview.goBack()
        }
    }

    private fun webViewLoadingFinished() {
        webview.visibility = View.VISIBLE
        loadingIndicator.visibility = View.GONE
    }

    private class WebinterfaceClient(val activity: WebinterfaceActivity): WebViewClient() {
        override fun onPageFinished(view: WebView?, url: String?) {
            activity.webViewLoadingFinished()
            super.onPageFinished(view, url)
        }

        @RequiresApi(Build.VERSION_CODES.LOLLIPOP)
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            return if (request?.url?.authority == WEBINTERFACE_ADDRESS) {
                false
            } else {
                activity.stopLockTask()
                val intent = Intent(Intent.ACTION_VIEW, request?.url)
                activity.startActivity(intent)
                true
            }
        }
    }
}
