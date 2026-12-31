package mobi.pocketcad.starfish4a

import com.google.gson.FieldNamingPolicy
import mobi.pocketcad.starfish4a.camera.CameraEnumerationRepository
import mobi.pocketcad.starfish4a.repository.*
import mobi.pocketcad.starfish4a.serial.VirtualSerialDriver
import mobi.pocketcad.starfish4a.utils.DeviceStatusServer
import mobi.pocketcad.starfish4a.utils.OctoPrintMdnsAdvertiser
import mobi.pocketcad.starfish4a.utils.PublicExportManager
import mobi.pocketcad.starfish4a.utils.TLSSocketFactory
import mobi.pocketcad.starfish4a.utils.TimelapseExportWatcher
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import mobi.pocketcad.starfish4a.viewmodel.InstallationViewModel
import mobi.pocketcad.starfish4a.viewmodel.NetworkStatusViewModel
import mobi.pocketcad.starfish4a.viewmodel.StatusViewModel
import io.ktor.client.*
import io.ktor.client.engine.android.*
import io.ktor.client.features.json.*
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single {
        HttpClient(Android) {
            install(JsonFeature) {
                serializer = GsonSerializer {
                    serializeNulls()
                    setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
                }
            }
            engine {
                sslManager = {
                    it.sslSocketFactory = TLSSocketFactory(androidContext())
                }
            }
        }
    }

    factory { MainPreferences(androidContext()) }
    factory<GithubRepository> { GithubRepositoryImpl(get()) }

    single<BootstrapRepository> { BootstrapRepositoryImpl(get(), get(), androidContext()) }
    single<FIFOEventRepository> { FIFOEventRepositoryImpl(androidContext(), get()) }
    single<VirtualSerialDriver> { VirtualSerialDriver(androidContext(), get(), get(), get()) }
    single<ExtensionsRepository> { ExtensionsRepositoryImpl(androidContext(), get(), get(), get()) }
    single<LoggerRepository> { LoggerRepositoryImpl() }
    single { PublicExportManager(androidContext()) }
    single { TimelapseExportWatcher(androidContext(), get(), get(), get()) }
    single { OctoPrintMdnsAdvertiser(androidContext(), get()) }
    single<OctoPrintHandlerRepository> { OctoPrintHandlerRepositoryImpl(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    single { DeviceStatusServer(androidContext(), get(), get()) }
    single { CameraEnumerationRepository(androidApplication()) }

    viewModel { InstallationViewModel(androidApplication(), get(), get(), get()) }
    viewModel { StatusViewModel(androidApplication(), get(), get()) }
    viewModel { NetworkStatusViewModel(androidApplication(), get()) }
}