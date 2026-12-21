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
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class NewsWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        Agenda.garantir(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACAO_PROXIMA) {
            val total = Noticias.salvas(ctx).size
            if (total == 0) return
            val pos = (Prefs.posicao(ctx, TIPO) + 1) % total
            Prefs.setPosicao(ctx, TIPO, pos)
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { id ->
                mgr.partiallyUpdateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_news).apply {
                    setDisplayedChild(R.id.stack, pos)
                    enfeitar(ctx, this, pos)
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

        fun enfeitar(ctx: Context, rv: RemoteViews, pos: Int) {
            val total = Noticias.salvas(ctx).size
            rv.setTextViewText(R.id.counter, if (total == 0) "" else "${pos + 1} de $total hoje")
            rv.setInt(R.id.pile1, "setBackgroundResource", Paleta.cartao(CORES[(pos + 1) % 3]))
            rv.setInt(R.id.pile2, "setBackgroundResource", Paleta.cartao(CORES[(pos + 2) % 3]))
        }

        fun montar(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_news).apply {
            val servico = Intent(ctx, NewsService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            servico.data = Uri.parse(servico.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION")
            setRemoteAdapter(R.id.stack, servico)
            setEmptyView(R.id.stack, R.id.empty)
            Prefs.setPosicao(ctx, TIPO, 0)
            enfeitar(ctx, this, 0)

            // Modelo explícito (exigência do Android 14); cada cartão completa com o link.
            val abrir = Intent(ctx, AbrirMateriaActivity::class.java)
            setPendingIntentTemplate(R.id.stack, PendingIntent.getActivity(
                ctx, id, abrir, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))

            val proxima = PendingIntent.getBroadcast(
                ctx, 200_000 + id, Intent(ctx, NewsWidget::class.java).setAction(ACAO_PROXIMA),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            setOnClickPendingIntent(R.id.btn_next, proxima)
            setOnClickPendingIntent(R.id.pile1, proxima)
            setOnClickPendingIntent(R.id.pile2, proxima)
        }

        /** Chamado depois de buscar notícias: recarrega e, se mudou o dia, volta para a primeira. */
        @Suppress("DEPRECATION")
        fun atualizarDados(ctx: Context, novas: Boolean = false) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            if (novas) ids.forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.stack)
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

class NewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Fabrica(applicationContext)

    private class Fabrica(val ctx: Context) : RemoteViewsFactory {
        private var lista: List<Noticia> = emptyList()

        override fun onCreate() {}
        override fun onDataSetChanged() { lista = Noticias.salvas(ctx) }
        override fun onDestroy() {}
        override fun getCount() = lista.size
        override fun getViewTypeCount() = 1
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null

        override fun getViewAt(pos: Int): RemoteViews {
            val n = lista[pos]
            return RemoteViews(ctx.packageName, R.layout.item_news).apply {
                setInt(R.id.card, "setBackgroundResource", Paleta.cartao(NewsWidget.CORES[pos % 3]))
                setTextViewText(R.id.tag, n.tema)
                setTextViewText(R.id.title, n.titulo)
                setTextViewText(R.id.summary, n.resumo)
                setTextViewText(R.id.source, "Fonte: ${n.fonte} · toque no título para ler")
                val abrir = Intent().setData(Uri.parse(n.link))
                setOnClickFillInIntent(R.id.title, abrir)
                setOnClickFillInIntent(R.id.card, abrir)
            }
        }
    }
}
