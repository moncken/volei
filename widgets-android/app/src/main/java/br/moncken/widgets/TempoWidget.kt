package br.moncken.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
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
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

class TempoWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        thread { try { ids.forEach { atualizar(ctx, it) } } finally { r.finish() } }
        TempoAgenda.garantir(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, op: Bundle) {
        val r = goAsync()
        thread { try { atualizar(ctx, id) } finally { r.finish() } }
    }

    companion object {
        const val EXTRA_TIPO = "tipo"
        const val EXTRA_HORA = "hora"
        const val TIPO_FAIXA = 0
        const val TIPO_RESTO = 1
        const val TIPO_BARRA = 2

        private val FAIXAS = intArrayOf(
            R.id.h00, R.id.h01, R.id.h02, R.id.h03, R.id.h04, R.id.h05, R.id.h06, R.id.h07,
            R.id.h08, R.id.h09, R.id.h10, R.id.h11, R.id.h12, R.id.h13, R.id.h14, R.id.h15,
            R.id.h16, R.id.h17, R.id.h18, R.id.h19, R.id.h20, R.id.h21, R.id.h22, R.id.h23,
        )

        fun ids(ctx: Context): IntArray =
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, TempoWidget::class.java))

        fun atualizarTodos(ctx: Context) = ids(ctx).forEach { atualizar(ctx, it) }

        fun previsao(ctx: Context): Pair<Previsao, Boolean> {
            val salva = Tempo.salva(ctx)
            return if (salva != null) salva to false else Tempo.exemplo(Tempo.local(ctx).nome) to true
        }

        /** Redesenha o widget na hora mostrada (a escolhida na régua, ou a atual). */
        fun atualizar(ctx: Context, id: Int, hora: Int = Tempo.horaMostrada(ctx)) {
            val (p, carregando) = previsao(ctx)
            val (w, h, dp) = TempoArte.tamanho(ctx, id)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_tempo)
            rv.setImageViewBitmap(R.id.cena, TempoArte.imagem(ctx, w, h, p, hora, carregando, dp))
            rv.setContentDescription(R.id.cena, "${p.local}, ${TempoArte.rotulo(hora)}: ${Tempo.condicao(p, hora)}, ${p.horas[hora].temp} graus")
            for (i in 0 until 24) rv.setOnClickPendingIntent(FAIXAS[i], abrir(ctx, id, TIPO_FAIXA, i))
            rv.setOnClickPendingIntent(R.id.resto, abrir(ctx, id, TIPO_RESTO, 0))
            rv.setOnClickPendingIntent(R.id.barra, abrir(ctx, id, TIPO_BARRA, 0))
            AppWidgetManager.getInstance(ctx).updateAppWidget(id, rv)
        }

        private fun abrir(ctx: Context, id: Int, tipo: Int, hora: Int): PendingIntent {
            val i = Intent(ctx, ReguaActivity::class.java)
                .setData(Uri.parse("tempo://widget/$id/$tipo/$hora"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(EXTRA_TIPO, tipo).putExtra(EXTRA_HORA, hora)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            // MUTABLE de propósito: o launcher manda a posição do toque (getSourceBounds) no intent
            // de complemento, e um PendingIntent imutável descarta esse complemento inteiro.
            // O intent é explícito (aponta para ReguaActivity), como o Android 14 exige.
            return PendingIntent.getActivity(ctx, id * 100 + tipo * 30 + hora, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        }

        /**
         * O retângulo do widget na tela, a partir do retângulo da faixa tocada (ver widget_tempo.xml).
         * Faixa i: esquerda, direita e fundo exatos; a altura sai da proporção da faixa.
         */
        fun retanguloDoWidget(tipo: Int, hora: Int, b: Rect): Rect {
            return when (tipo) {
                TIPO_FAIXA -> {
                    val frac = 1f - TempoArte.REGUA_ALT * hora / 24f
                    val alt = (b.height() / frac).roundToInt()
                    Rect(b.left, b.bottom - alt, b.right, b.bottom)
                }
                TIPO_RESTO -> {
                    val larg = (b.width() / (1f - TempoArte.REGUA_LARG)).roundToInt()
                    Rect(b.right - larg, b.top, b.right, b.bottom)
                }
                else -> {
                    val alt = (b.height() / (1f - TempoArte.REGUA_ALT)).roundToInt()
                    Rect(b.left, b.bottom - alt, b.right, b.bottom)
                }
            }
        }
    }
}

/** A cada 15 minutos: acompanha a hora atual e busca a previsão quando ela tem mais de 2 horas. */
class TempoWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!inputData.getBoolean("so_desenhar", false)) {
            runCatching { Tempo.atualizar(applicationContext, inputData.getBoolean("forcar", false)) }
        }
        TempoWidget.atualizarTodos(applicationContext)
        Result.success()
    }
}

object TempoAgenda {
    fun garantir(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork("tempo", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TempoWorker>(15, TimeUnit.MINUTES).build())
        wm.enqueueUniqueWork("tempo_agora", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<TempoWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    fun forcar(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("tempo_forcar", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TempoWorker>().setInputData(workDataOf("forcar" to true))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    /** Depois de escolher uma hora na régua, volta para a hora atual sozinho. */
    fun voltarDepois(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("tempo_volta", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TempoWorker>().setInputData(workDataOf("so_desenhar" to true))
                .setInitialDelay(Tempo.VOLTA_MIN * 60 + 5, TimeUnit.SECONDS).build())
    }
}

/**
 * Uma leitura do retângulo que o launcher informa para a faixa tocada.
 * O Android calcula o canto (left/top) já na escala da tela, mas a largura e a altura sem a escala
 * que o launcher aplica ao widget (a Samsung encolhe o widget para caber na grade). Então guardamos
 * o canto, o deslocamento desse canto dentro do widget ([offX], [offY], em pixels sem escala) e o
 * tamanho sem escala ([wU], [hU]).
 */
data class Leitura(val left: Int, val top: Int, val offX: Float, val offY: Float, val wU: Int, val hU: Int) {
    fun texto() = "$left,$top,$offX,$offY,$wU,$hU"
    companion object {
        fun de(t: String?): Leitura? = t?.split(",")?.takeIf { it.size == 6 }?.let {
            runCatching { Leitura(it[0].toInt(), it[1].toInt(), it[2].toFloat(), it[3].toFloat(), it[4].toInt(), it[5].toInt()) }.getOrNull()
        }
    }
}

object Geometria {
    /** Escala usada até o app aprender a do launcher (o widget do Grajaú na Samsung saiu 0,72). */
    fun escalaInicial() = if (android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)) 0.72f else 1f

    fun leitura(tipo: Int, hora: Int, b: Rect): Leitura = when (tipo) {
        TempoWidget.TIPO_FAIXA -> {
            val a = TempoArte.REGUA_ALT * hora / 24f
            val hU = (b.height() / (1f - a)).roundToInt()
            Leitura(b.left, b.top, 0f, a * hU, b.width(), hU)
        }
        TempoWidget.TIPO_RESTO -> {
            val wU = (b.width() / (1f - TempoArte.REGUA_LARG)).roundToInt()
            Leitura(b.left, b.top, TempoArte.REGUA_LARG * wU, 0f, wU, b.height())
        }
        else -> {
            val hU = (b.height() / (1f - TempoArte.REGUA_ALT)).roundToInt()
            Leitura(b.left, b.top, 0f, TempoArte.REGUA_ALT * hU, b.width(), hU)
        }
    }

    /** Onde o widget aparece de verdade na tela, com a escala [s]. */
    fun naTela(l: Leitura, s: Float): Rect {
        val x = (l.left - s * l.offX).roundToInt(); val y = (l.top - s * l.offY).roundToInt()
        return Rect(x, y, x + (s * l.wU).roundToInt(), y + (s * l.hU).roundToInt())
    }

    /**
     * Duas leituras do mesmo widget, parado, em pontos diferentes (horas diferentes da régua, ou a régua
     * e o resto) dão a escala: o canto andou s × a diferença de deslocamento. Nula se não dá para saber.
     */
    fun calibrar(ant: Leitura?, nova: Leitura): Float? {
        if (ant == null || abs(ant.wU - nova.wU) > 2 || abs(ant.hU - nova.hU) > 3) return null
        val dX = nova.offX - ant.offX; val dY = nova.offY - ant.offY
        val mX = (nova.left - ant.left).toFloat(); val mY = (nova.top - ant.top).toFloat()
        // Mede pelo eixo com a maior diferença; o outro tem que bater com a mesma escala
        // (senão o widget mudou de lugar entre os toques).
        val s = if (abs(dY) >= abs(dX)) mY / dY else mX / dX
        if (maxOf(abs(dX), abs(dY)) < 40) return null
        if (abs(if (abs(dY) >= abs(dX)) mX - s * dX else mY - s * dY) > 3) return null
        return s.takeIf { it in 0.4f..1.05f }
    }
}
