package br.moncken.widgets

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class AtualizarWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val antes = Prefs.noticiasJson(applicationContext)
        val ok = runCatching { Noticias.atualizar(applicationContext, inputData.getBoolean("forcar", false)) }
            .getOrDefault(false)
        NewsWidget.atualizarDados(applicationContext, novas = Prefs.noticiasJson(applicationContext) != antes)
        CurioWidget.atualizarDados(applicationContext) // troca a curiosidade do topo quando vira o dia
        if (ok) Result.success() else Result.retry()
    }
}

object Agenda {
    private val rede = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun garantir(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(
            "diario", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AtualizarWorker>(4, TimeUnit.HOURS).setConstraints(rede).build(),
        )
        wm.enqueueUniqueWork(
            "agora", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<AtualizarWorker>().setConstraints(rede).build(),
        )
    }

    fun forcar(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "forcar", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AtualizarWorker>().setConstraints(rede)
                .setInputData(workDataOf("forcar" to true)).build(),
        )
    }
}
