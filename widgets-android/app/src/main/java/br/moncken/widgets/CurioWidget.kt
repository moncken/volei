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

/**
 * Widget Curiosidades. A pilha é montada à mão (dois cartões tortos de fundo + o cartão da frente
 * num AdapterViewFlipper com animação), porque o StackView do Android desenha os cartões em cascata.
 * Toda troca de cartão passa por aqui, então sabemos qual está na frente.
 */
class CurioWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        Agenda.garantir(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            ACAO_VIRAR -> {
                val item = intent.getIntExtra(EXTRA_ITEM, -1)
                Prefs.setVirada(ctx, if (Prefs.virada(ctx) == item) -1 else item)
                atualizarDados(ctx)
            }
            ACAO_PROXIMA -> {
                val total = Curiosidades.todas(ctx).size
                val pos = (Prefs.posicao(ctx, TIPO) + 1) % total
                Prefs.setPosicao(ctx, TIPO, pos)
                val mgr = AppWidgetManager.getInstance(ctx)
                ids(ctx).forEach { id ->
                    // Posição absoluta (não "showNext"): continua certa mesmo se o launcher reaplicar a atualização.
                    mgr.partiallyUpdateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_curio).apply {
                        setDisplayedChild(R.id.stack, pos)
                        enfeitar(ctx, this, pos)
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
        const val TIPO = "curio"
        const val ACAO_VIRAR = "br.moncken.widgets.VIRAR"
        const val ACAO_PROXIMA = "br.moncken.widgets.PROXIMA_CURIO"
        const val EXTRA_ITEM = "item"

        fun item(ctx: Context, pos: Int): Int {
            val total = Curiosidades.todas(ctx).size
            return (Curiosidades.inicioDoDia(total) + pos) % total
        }

        /** Contador e cores dos dois cartões de trás (as dos próximos da fila). */
        fun enfeitar(ctx: Context, rv: RemoteViews, pos: Int) {
            val total = Curiosidades.todas(ctx).size
            rv.setTextViewText(R.id.counter, "${item(ctx, pos) + 1} de $total")
            rv.setInt(R.id.pile1, "setBackgroundResource", Paleta.cartao(item(ctx, (pos + 1) % total)))
            rv.setInt(R.id.pile2, "setBackgroundResource", Paleta.cartao(item(ctx, (pos + 2) % total)))
        }

        fun montar(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_curio).apply {
            val servico = Intent(ctx, CurioService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            servico.data = Uri.parse(servico.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION")
            setRemoteAdapter(R.id.stack, servico)
            setEmptyView(R.id.stack, R.id.empty)
            // Ao remontar, a pilha recomeça do primeiro cartão do dia (o adaptador ainda não está
            // conectado aqui, então pedir outra posição seria ignorado e o contador ficaria errado).
            Prefs.setPosicao(ctx, TIPO, 0)
            enfeitar(ctx, this, 0)

            val virar = Intent(ctx, CurioWidget::class.java).setAction(ACAO_VIRAR)
            setPendingIntentTemplate(R.id.stack, PendingIntent.getBroadcast(
                ctx, id, virar, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))

            val proxima = PendingIntent.getBroadcast(
                ctx, 100_000 + id, Intent(ctx, CurioWidget::class.java).setAction(ACAO_PROXIMA),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            setOnClickPendingIntent(R.id.btn_next, proxima)
            setOnClickPendingIntent(R.id.pile1, proxima)
            setOnClickPendingIntent(R.id.pile2, proxima)
        }

        fun remontarTodos(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        }

        fun ids(ctx: Context): IntArray = AppWidgetManager.getInstance(ctx)
            .getAppWidgetIds(ComponentName(ctx, CurioWidget::class.java))

        /** Recarrega os cartões (virar, ou troca do dia) e reaplica contador e pilha. */
        @Suppress("DEPRECATION")
        fun atualizarDados(ctx: Context) {
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(ctx)
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.stack)
            val pos = Prefs.posicao(ctx, TIPO)
            ids.forEach { mgr.partiallyUpdateAppWidget(it, RemoteViews(ctx.packageName, R.layout.widget_curio).apply { enfeitar(ctx, this, pos) }) }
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
        override fun getViewTypeCount() = 1
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null

        override fun getViewAt(pos: Int): RemoteViews {
            val idx = (inicio + pos) % lista.size
            val c = lista[idx]
            return RemoteViews(ctx.packageName, R.layout.item_curio).apply {
                setInt(R.id.card, "setBackgroundResource", Paleta.cartao(idx))
                setTextViewText(R.id.num, "Nº ${idx + 1}")
                setTextViewText(R.id.fact, c.fato)
                setTextViewText(R.id.why, c.porque)
                val mostrarPorque = idx == virada
                setViewVisibility(R.id.front, if (mostrarPorque) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.back, if (mostrarPorque) View.VISIBLE else View.GONE)
                setOnClickFillInIntent(R.id.card, Intent().putExtra(CurioWidget.EXTRA_ITEM, idx))
            }
        }
    }
}
