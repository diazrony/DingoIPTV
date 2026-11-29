package com.dingoiptv.tv

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dingoiptv.tv.data.DingoRepository
import com.dingoiptv.tv.data.KeystoreVault
import com.dingoiptv.tv.data.XtreamClient
import com.dingoiptv.tv.data.catalog.CatalogRepository
import com.dingoiptv.tv.data.catalog.CatalogSyncer
import com.dingoiptv.tv.data.catalog.SyncStatus
import com.dingoiptv.tv.data.db.DingoDatabase
import java.util.concurrent.TimeUnit

/** Piezas compartidas de la app: todo vive en el dispositivo. */
class AppContainer(context: Context) {
    private val database = Room.databaseBuilder(context, DingoDatabase::class.java, "dingo.db")
        .addMigrations(com.dingoiptv.tv.data.db.MIGRATION_1_2)
        .build()
    val syncStatus = SyncStatus()
    val repository = DingoRepository(
        database, KeystoreVault(), context.getSharedPreferences("dingo", Context.MODE_PRIVATE),
    )
    val catalog = CatalogRepository(database, syncStatus)
    val syncer = CatalogSyncer(database.catalog(), syncStatus)
}

class DingoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/**
 * Descarga el Catálogo en segundo plano. Si la TV se apaga o se cae la señal, se reanuda desde la
 * última categoría completa y reintenta sola unas cuantas veces.
 */
class CatalogSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as DingoApp).container
        val account = container.repository.provider() ?: return Result.success()
        val run = container.syncer.begin(account.id, inputData.getBoolean(FORCE, false)) ?: return Result.success()
        val complete = container.syncer.sync(XtreamClient(account), run)
        return if (complete || runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
    }

    companion object {
        private const val FORCE = "force"
        private const val MAX_ATTEMPTS = 3
        private const val WORK_NAME = "catalog-sync"

        /** Detiene la descarga en curso (al cerrar sesión). */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        /** Pide una descarga. Si ya hay una corriendo no la duplica; [force] pide una actualización completa. */
        fun enqueue(context: Context, force: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
                .setInputData(workDataOf(FORCE to force))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
