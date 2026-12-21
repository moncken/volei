package br.moncken.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/**
 * Modo "deslizar": usa o StackView do Android, o único componente de widget que aceita gesto
 * (deslizar o cartão para cima ou para baixo). O desenho da pilha em cascata é do sistema.
 * O modo "tocar" (Curio/NewsWidget.montarTocar) tem o visual do protótipo, mas só passa por toque.
 */
object Modo {
    const val DESLIZAR = "deslizar"
    const val TOCAR = "tocar"
    private fun p(ctx: Context) = ctx.getSharedPreferences("estado", Context.MODE_PRIVATE)
    fun atual(ctx: Context): String = p(ctx).getString("modo", DESLIZAR)!!
    fun definir(ctx: Context, modo: String) {
        p(ctx).edit().putString("modo", modo).apply()
        CurioWidget.remontarTodos(ctx)
        NewsWidget.remontarTodos(ctx)
    }
    fun deslizar(ctx: Context) = atual(ctx) == DESLIZAR
}

object Deslizar {
    const val ACAO_VIRAR = "br.moncken.widgets.VIRAR_PILHA"
    const val EXTRA_ITEM = "item"

    fun montarCurio(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_curio_swipe).apply {
        val servico = Intent(ctx, CurioPilhaService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        servico.data = Uri.parse(servico.toUri(Intent.URI_INTENT_SCHEME))
        @Suppress("DEPRECATION")
        setRemoteAdapter(R.id.stack, servico)
        setEmptyView(R.id.stack, R.id.empty)
        val virar = Intent(ctx, CurioWidget::class.java).setAction(ACAO_VIRAR)
        setPendingIntentTemplate(R.id.stack, PendingIntent.getBroadcast(
            ctx, 50, virar, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
    }

    fun montarNews(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_news_swipe).apply {
        val servico = Intent(ctx, NewsPilhaService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        servico.data = Uri.parse(servico.toUri(Intent.URI_INTENT_SCHEME))
        @Suppress("DEPRECATION")
        setRemoteAdapter(R.id.stack, servico)
        setEmptyView(R.id.stack, R.id.empty)
        // Modelo explícito (exigência do Android 14); cada cartão completa com o link.
        setPendingIntentTemplate(R.id.stack, PendingIntent.getActivity(
            ctx, 51, Intent(ctx, AbrirMateriaActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
    }

    @Suppress("DEPRECATION")
    fun recarregar(ctx: Context, ids: IntArray) {
        if (ids.isNotEmpty()) AppWidgetManager.getInstance(ctx).notifyAppWidgetViewDataChanged(ids, R.id.stack)
    }
}

class CurioPilhaService : RemoteViewsService() {
    companion object { val LAYOUTS = intArrayOf(R.layout.item_curio_swipe_0, R.layout.item_curio_swipe_1, R.layout.item_curio_swipe_2) }
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        val ctx: Context = applicationContext
        var lista: List<Curio> = emptyList(); var inicio = 0; var virada = -1
        override fun onCreate() {}
        override fun onDataSetChanged() {
            lista = Curiosidades.todas(ctx); inicio = Curiosidades.inicioDoDia(lista.size); virada = Prefs.virada(ctx)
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
            val porque = idx == virada
            return RemoteViews(ctx.packageName, LAYOUTS[idx % 3]).apply {
                setInt(R.id.card, "setBackgroundResource", Paleta.cartao(idx))
                setTextViewText(R.id.fact, c.fato)
                setTextViewText(R.id.why, c.porque)
                setViewVisibility(R.id.fact, if (porque) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.back, if (porque) View.VISIBLE else View.GONE)
                setOnClickFillInIntent(R.id.card, Intent().putExtra(Deslizar.EXTRA_ITEM, idx))
            }
        }
    }
}

class NewsPilhaService : RemoteViewsService() {
    companion object { val LAYOUTS = intArrayOf(R.layout.item_news_swipe_0, R.layout.item_news_swipe_1, R.layout.item_news_swipe_2) }
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        val ctx: Context = applicationContext
        var lista: List<Noticia> = emptyList()
        override fun onCreate() {}
        override fun onDataSetChanged() { lista = Noticias.salvas(ctx) }
        override fun onDestroy() {}
        override fun getCount() = lista.size
        override fun getViewTypeCount() = 3
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewAt(pos: Int): RemoteViews {
            val n = lista[pos]
            return RemoteViews(ctx.packageName, LAYOUTS[pos % 3]).apply {
                setInt(R.id.card, "setBackgroundResource", Paleta.cartao(NewsWidget.CORES[pos % 3]))
                setTextViewText(R.id.title, n.titulo)
                setTextViewText(R.id.source, "${n.tema} · ${n.fonte}")
                val abrir = Intent().setData(Uri.parse(n.link))
                setOnClickFillInIntent(R.id.card, abrir)
                setOnClickFillInIntent(R.id.title, abrir)
            }
        }
    }
}
