package br.moncken.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class CurioWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        Agenda.garantir(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        val mgr = AppWidgetManager.getInstance(ctx)
        when (intent.action) {
            ACAO_VIRAR -> {
                val item = intent.getIntExtra(EXTRA_ITEM, -1)
                val pos = intent.getIntExtra(EXTRA_POS, -1)
                Prefs.setVirada(ctx, if (Prefs.virada(ctx) == item) -1 else item)
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                if (id != -1 && pos >= 0) {
                    mgr.partiallyUpdateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_curio).apply {
                        setDisplayedChild(R.id.stack, pos)
                    })
                }
                atualizarDados(ctx)
            }
            ACAO_PROXIMA -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                if (id != -1) {
                    mgr.partiallyUpdateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_curio).apply {
                        showNext(R.id.stack)
                    })
                }
                if (Prefs.virada(ctx) != -1) {
                    Prefs.setVirada(ctx, -1)
                    atualizarDados(ctx)
                }
            }
        }
    }

    companion object {
        const val ACAO_VIRAR = "br.moncken.widgets.VIRAR"
        const val ACAO_PROXIMA = "br.moncken.widgets.PROXIMA_CURIO"
        const val EXTRA_ITEM = "item"
        const val EXTRA_POS = "pos"

        fun montar(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_curio).apply {
            val servico = Intent(ctx, CurioService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            servico.data = Uri.parse(servico.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION")
            setRemoteAdapter(R.id.stack, servico)
            setEmptyView(R.id.stack, R.id.empty)

            val virar = Intent(ctx, CurioWidget::class.java).setAction(ACAO_VIRAR)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            setPendingIntentTemplate(R.id.stack, PendingIntent.getBroadcast(
                ctx, id, virar, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))

            val proxima = Intent(ctx, CurioWidget::class.java).setAction(ACAO_PROXIMA)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            setOnClickPendingIntent(R.id.btn_next, PendingIntent.getBroadcast(
                ctx, 100_000 + id, proxima, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }

        fun ids(ctx: Context): IntArray = AppWidgetManager.getInstance(ctx)
            .getAppWidgetIds(ComponentName(ctx, CurioWidget::class.java))

        @Suppress("DEPRECATION")
        fun atualizarDados(ctx: Context) {
            val ids = ids(ctx)
            if (ids.isNotEmpty()) AppWidgetManager.getInstance(ctx).notifyAppWidgetViewDataChanged(ids, R.id.stack)
        }
    }
}

class CurioService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Fabrica(applicationContext)

    private class Fabrica(val ctx: Context) : RemoteViewsFactory {
        private var lista: List<Curio> = emptyList()
        private var inicio = 0
        private var virada = -1

        override fun onCreate() {}
        override fun onDataSetChanged() {
            lista = Curiosidades.todas(ctx)
            inicio = Curiosidades.inicioDoDia(lista.size)
            virada = Prefs.virada(ctx)
        }
        override fun onDestroy() {}
        override fun getCount() = lista.size
        override fun getViewTypeCount() = 3
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null

        override fun getViewAt(pos: Int): RemoteViews {
            val idx = (inicio + pos) % lista.size
            val c = lista[idx]
            return RemoteViews(ctx.packageName, LAYOUTS[pos % LAYOUTS.size]).apply {
                setInt(R.id.card, "setBackgroundResource", Paleta.cartao(idx))
                setTextViewText(R.id.num, "Nº ${idx + 1} de ${lista.size}")
                setTextViewText(R.id.fact, c.fato)
                setTextViewText(R.id.why, c.porque)
                val mostrarPorque = idx == virada
                setViewVisibility(R.id.front, if (mostrarPorque) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.back, if (mostrarPorque) View.VISIBLE else View.GONE)
                setOnClickFillInIntent(R.id.card, Intent()
                    .putExtra(CurioWidget.EXTRA_ITEM, idx)
                    .putExtra(CurioWidget.EXTRA_POS, pos))
            }
        }

        companion object {
            val LAYOUTS = intArrayOf(R.layout.item_curio_0, R.layout.item_curio_1, R.layout.item_curio_2)
        }
    }
}
