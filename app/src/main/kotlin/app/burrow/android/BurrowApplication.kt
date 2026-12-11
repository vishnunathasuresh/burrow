package app.burrow.android

import android.app.Application
import app.burrow.data.catalogue.*
import app.burrow.data.providers.AcquisitionEngine
import app.burrow.data.providers.AcquisitionProvider
import app.burrow.data.providers.LibriVoxProvider
import app.burrow.data.providers.ProjectGutenbergProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

class BurrowApplication : Application() {
    lateinit var repository: CatalogueRepository
        private set

    lateinit var preferences: ReadingPreferences
        private set

    lateinit var acquisitionProviders: List<AcquisitionProvider>
        private set

    lateinit var acquisitionEngine: AcquisitionEngine
        private set

    lateinit var publicationAcquirer: PublicationAcquirer
        private set

    override fun onCreate() {
        super.onCreate()
        val client =
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
        repository = CatalogueRepository(BurrowDatabase.open(this), OpenLibraryProvider(client))
        acquisitionProviders = listOf(ProjectGutenbergProvider(), LibriVoxProvider())
        acquisitionEngine = AcquisitionEngine(acquisitionProviders)
        publicationAcquirer = PublicationAcquirer(this)
        preferences = ReadingPreferences(this)
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
                .diskCache {
                    DiskCache.Builder()
                        .directory(cacheDir.resolve("covers").toOkioPath())
                        .maxSizeBytes(100L * 1024 * 1024)
                        .build()
                }
                .build()
        }
    }
}
