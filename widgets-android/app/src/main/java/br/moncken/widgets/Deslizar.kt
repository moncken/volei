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
 * (deslizar o cartão para cima ou para baixo). Os cartões são imagens desenhadas por Arte.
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

/** Monta o cartão da pilha: uma imagem desenhada por Arte, numa das três inclinações. */
object ItemPilha {
    val LAYOUTS = intArrayOf(R.layout.item_cartao_0, R.layout.item_cartao_1, R.layout.item_cartao_2)

    fun curio(ctx: Context, t: Arte.Tamanho, idx: Int, c: Curio, porque: Boolean) =
        RemoteViews(ctx.packageName, LAYOUTS[idx % 3]).apply {
            val img = if (porque) Arte.cartao(ctx, t, Arte.cor(idx), "Por quê?", null, c.porque, Arte.Texto.CORPO, null, "Voltar")
            else Arte.cartao(ctx, t, Arte.cor(idx), c.categoria.ifBlank { "Curiosidade" }, null, c.fato, Arte.Texto.TITULO, null, "Por quê")
            setImageViewBitmap(R.id.card, img)
            setContentDescription(R.id.card, if (porque) c.porque else c.fato)
        }

    fun noticia(ctx: Context, t: Arte.Tamanho, pos: Int, total: Int, n: Noticia) =
        RemoteViews(ctx.packageName, LAYOUTS[pos % 3]).apply {
            setImageViewBitmap(R.id.card, Arte.cartao(ctx, t, Arte.cor(NewsWidget.CORES[pos % 3]),
                n.tema, "${pos + 1} / $total", n.titulo, Arte.Texto.TITULO, n.fonte, "Ler"))
            setContentDescription(R.id.card, n.titulo)
        }
}

class CurioPilhaService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        val ctx: Context = applicationContext
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        var lista: List<Curio> = emptyList(); var inicio = 0; var virada = -1
        var tam = Arte.deDp(ctx, 300f, 200f)
        override fun onCreate() {}
        override fun onDataSetChanged() {
            lista = Curiosidades.todas(ctx); inicio = Curiosidades.inicioDoDia(lista.size); virada = Prefs.virada(ctx)
            tam = Arte.tamanho(ctx, id)
        }
        override fun onDestroy() {}
        override fun getCount() = lista.size
        override fun getViewTypeCount() = 3
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewAt(pos: Int): RemoteViews {
            val idx = (inicio + pos) % lista.size
            return ItemPilha.curio(ctx, tam, idx, lista[idx], idx == virada).apply {
                setOnClickFillInIntent(R.id.card, Intent().putExtra(Deslizar.EXTRA_ITEM, idx))
            }
        }
    }
}

class NewsPilhaService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        val ctx: Context = applicationContext
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        var lista: List<Noticia> = emptyList()
        var tam = Arte.deDp(ctx, 300f, 200f)
        override fun onCreate() {}
        override fun onDataSetChanged() { lista = Noticias.salvas(ctx); tam = Arte.tamanho(ctx, id) }
        override fun onDestroy() {}
        override fun getCount() = lista.size
        override fun getViewTypeCount() = 3
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewAt(pos: Int): RemoteViews =
            ItemPilha.noticia(ctx, tam, pos, lista.size, lista[pos]).apply {
                setOnClickFillInIntent(R.id.card, Intent().setData(Uri.parse(lista[pos].link)))
            }
    }
}
