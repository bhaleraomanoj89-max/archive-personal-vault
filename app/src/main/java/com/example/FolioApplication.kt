package com.example

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.backup.VaultBackupManager
import com.example.data.local.VaultDatabase
import com.example.data.repository.VaultRepository
import com.example.data.storage.MediaStorageManager
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class VaultToastEvent(
    val message: String,
    val isError: Boolean = false,
    val actionLabel: String? = null,
    val undoBatchId: Long? = null
)

class AppContainer(private val application: Application) {
    private val database: VaultDatabase by lazy {
        VaultDatabase.getInstance(application)
    }

    val mediaStorageManager: MediaStorageManager by lazy {
        MediaStorageManager(application)
    }

    val vaultBackupManager: VaultBackupManager by lazy {
        VaultBackupManager(
            context = application,
            database = database,
            mediaStorageManager = mediaStorageManager
        )
    }

    val vaultRepository: VaultRepository by lazy {
        VaultRepository(
            vaultItemDao = database.vaultItemDao(),
            collectionDao = database.collectionDao(),
            tagDao = database.tagDao(),
            mediaStorageManager = mediaStorageManager
        )
    }

    private val _toastEvents = Channel<VaultToastEvent>(capacity = Channel.BUFFERED)
    val toastEvents: Flow<VaultToastEvent> = _toastEvents.receiveAsFlow()

    fun emitToast(
        message: String,
        isError: Boolean = false,
        actionLabel: String? = null,
        undoBatchId: Long? = null
    ) {
        _toastEvents.trySend(
            VaultToastEvent(
                message = message,
                isError = isError,
                actionLabel = actionLabel,
                undoBatchId = undoBatchId
            )
        )
    }

    fun seedDefaultCollectionsOnce(scope: CoroutineScope) {
        val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SEEDED_DEFAULT_COLLECTIONS, false)) return

        scope.launch(Dispatchers.IO) {
            vaultRepository.seedDefaultCollectionsIfNeeded()
            prefs.edit { putBoolean(KEY_SEEDED_DEFAULT_COLLECTIONS, true) }
        }
    }

    companion object {
        private const val PREFS_NAME = "folio_vault_prefs"
        private const val KEY_SEEDED_DEFAULT_COLLECTIONS = "seeded_default_collections_v1"
    }
}

class FolioApplication : Application(), ImageLoaderFactory {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        appContainer.seedDefaultCollectionsOnce(applicationScope)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCachePolicy(CachePolicy.DISABLED)
            .networkCachePolicy(CachePolicy.DISABLED)
            .allowRgb565(true)
            .crossfade(180)
            .build()
    }
}
