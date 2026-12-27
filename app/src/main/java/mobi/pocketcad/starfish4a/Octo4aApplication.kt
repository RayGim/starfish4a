package mobi.pocketcad.starfish4a

import androidx.multidex.MultiDexApplication
import mobi.pocketcad.starfish4a.utils.TLSSocketFactory
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import org.koin.android.ext.koin.androidLogger
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import javax.net.ssl.HttpsURLConnection

class Octo4aApplication : MultiDexApplication() {
    val preferences by lazy { MainPreferences(this) }

    override fun onCreate() {
        super.onCreate()
        initializeSSLContext()

        // Start Koin
        startKoin {
            androidLogger()
            androidContext(this@Octo4aApplication)
            modules(appModule)
        }
    }

    fun initializeSSLContext() {
        val noSSLv3Factory: TLSSocketFactory = TLSSocketFactory(applicationContext)

        HttpsURLConnection.setDefaultSSLSocketFactory(noSSLv3Factory)
    }
}
