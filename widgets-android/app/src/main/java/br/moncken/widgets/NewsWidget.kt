package br.moncken.widgets

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/** Widget Boas notícias, com os mesmos dois espaços de cartão do widget Curiosidades. */
class NewsWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        Agenda.garantir(ctx)
    }

    /** Ao redimensionar, redesenha os cartões no tamanho novo. */
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, op: android.os.Bundle) {
        if (Modo.deslizar(ctx)) Deslizar.recarregar(ctx, intArrayOf(id))
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACAO_PROXIMA) {
            val lista = Noticias.salvas(ctx)
            if (lista.isEmpty()) return
            val pos = (Prefs.posicao(ctx, TIPO) + 1) % lista.size
            val slot = 1 - Prefs.slot(ctx, TIPO)
            Prefs.setPosicao(ctx, TIPO, pos)
            Prefs.setSlot(ctx, TIPO, slot)
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { id ->
                mgr.partiallyUpdateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_news).apply {
                    preencher(ctx, this, slot, pos, lista)
                    setDisplayedChild(R.id.flipper, slot)
                    enfeitar(this, pos, lista.size)
                })
            }
        }
    }

    companion object {
        const val ACAO_PROXIMA = "br.moncken.widgets.PROXIMA_NOTICIA"
        const val TIPO = "news"
        val CORES = intArrayOf(1, 0, 2) // menta, âmbar, lavanda

        fun ids(ctx: Context): IntArray = AppWidgetManager.getInstance(ctx)
            .getAppWidgetIds(ComponentName(ctx, NewsWidget::class.java))

        fun preencher(ctx: Context, rv: RemoteViews, slot: Int, pos: Int, lista: List<Noticia>) {
            val n = lista[pos]
            rv.setInt(Slots.CARD[slot], "setBackgroundResource", Paleta.cartao(CORES[pos % 3]))
            rv.setViewVisibility(Slots.TAG[slot], View.VISIBLE)
            rv.setTextViewText(Slots.TAG[slot], n.tema)
            rv.setTextViewText(Slots.TITLE[slot], n.titulo)
            rv.setTextViewText(Slots.SUMMARY[slot], n.resumo)
            rv.setTextViewText(Slots.SOURCE[slot], "Fonte: ${n.fonte} · toque no título para ler")
            // Modelo explícito (exigência do Android 14); o link vai nos dados da intenção.
            val abrir = PendingIntent.getActivity(ctx, 10 + slot,
                Intent(ctx, AbrirMateriaActivity::class.java).setData(Uri.parse(n.link)),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(Slots.TITLE[slot], abrir)
            rv.setOnClickPendingIntent(Slots.CARD[slot], abrir)
        }

        fun enfeitar(rv: RemoteViews, pos: Int, total: Int) {
            rv.setTextViewText(R.id.counter, if (total == 0) "" else "${pos + 1} de $total hoje")
            rv.setInt(R.id.pile1, "setBackgroundResource", Paleta.cartao(CORES[(pos + 1) % 3]))
            rv.setInt(R.id.pile2, "setBackgroundResource", Paleta.cartao(CORES[(pos + 2) % 3]))
        }

        fun montar(ctx: Context, id: Int): RemoteViews =
            if (Modo.deslizar(ctx)) Deslizar.montarNews(ctx, id) else montarTocar(ctx, id)

        fun montarTocar(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_news).apply {
            val lista = Noticias.salvas(ctx)
            val proxima = PendingIntent.getBroadcast(ctx, 2,
                Intent(ctx, NewsWidget::class.java).setAction(ACAO_PROXIMA),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            setOnClickPendingIntent(R.id.btn_next, proxima)
            setOnClickPendingIntent(R.id.pile1, proxima)
            setOnClickPendingIntent(R.id.pile2, proxima)
            if (lista.isEmpty()) {
                setViewVisibility(R.id.flipper, View.GONE)
                setViewVisibility(R.id.empty, View.VISIBLE)
                enfeitar(this, 0, 0)
                return@apply
            }
            setViewVisibility(R.id.flipper, View.VISIBLE)
            setViewVisibility(R.id.empty, View.GONE)
            val pos = Prefs.posicao(ctx, TIPO) % lista.size
            val slot = Prefs.slot(ctx, TIPO)
            preencher(ctx, this, slot, pos, lista)
            preencher(ctx, this, 1 - slot, (pos + lista.size - 1) % lista.size, lista)
            setDisplayedChild(R.id.flipper, slot)
            enfeitar(this, pos, lista.size)
        }

        /** Depois de buscar: se chegaram notícias novas, volta para a primeira e redesenha. */
        fun atualizarDados(ctx: Context, novas: Boolean = false) {
            if (!novas) return
            Prefs.setPosicao(ctx, TIPO, 0)
            remontarTodos(ctx)
            if (Modo.deslizar(ctx)) Deslizar.recarregar(ctx, ids(ctx))
        }

        fun remontarTodos(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        }
    }
}

/** Recebe o toque no título e abre a matéria no navegador. */
class AbrirMateriaActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent?.data
        if (link != null && (link.scheme == "https" || link.scheme == "http")) {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        finish()
    }
}
