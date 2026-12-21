package br.moncken.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ViewFlipper
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

private fun iniciarWork(ctx: Context) = runCatching {
    androidx.work.WorkManager.initialize(ctx, androidx.work.Configuration.Builder()
        .setExecutor(java.util.concurrent.Executors.newSingleThreadExecutor()).build())
}

private fun modoTocar(ctx: Context) =
    ctx.getSharedPreferences("estado", Context.MODE_PRIVATE).edit().putString("modo", Modo.TOCAR).commit()

internal fun noticiasExemplo(ctx: Context) {
    val arr = JSONArray()
    listOf(
        Triple("Programa de reflorestamento planta meio milhão de mudas nativas por ano em áreas impactadas pela Usina de Porto Primavera", "g1 Natureza", "Natureza"),
        Triple("Carros elétricos superam modelos a gasolina em 12 países da UE", "CicloVivo", "Meio ambiente"),
        Triple("Cientistas ajudam coalas a ter filhotes e repovoam parque", "Só Notícia Boa", "Boa notícia"),
    ).forEach { (t, f, m) ->
        arr.put(JSONObject().put("t", t).put("r", "Projeto recupera matas ciliares e já devolveu espécies de aves à região.")
            .put("l", "https://example.org/$f").put("f", f).put("m", m))
    }
    Prefs.salvarNoticias(ctx, arr.toString(), java.time.LocalDate.now().toString(), emptyList())
}

/** Desenha os widgets reais (montados como no aparelho) sobre um papel de parede e salva PNGs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class VisualTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val saida = File(System.getProperty("visual.out") ?: "build/visual").apply { mkdirs() }
    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    @Before fun antes() { iniciarWork(ctx); noticiasExemplo(ctx); modoTocar(ctx) }

    private fun salvar(nome: String, widgets: List<Pair<View, Int>>) {
        val tela = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(40))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#7A3F6B"), Color.parseColor("#2A2468"), Color.parseColor("#0F5C55")))
            widgets.forEach { (v, h) ->
                (v.parent as? android.view.ViewGroup)?.removeView(v)
                addView(v, LinearLayout.LayoutParams(dp(380), dp(h)).apply { bottomMargin = dp(24) })
            }
        }
        tela.measure(View.MeasureSpec.makeMeasureSpec(dp(412), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        tela.layout(0, 0, tela.measuredWidth, tela.measuredHeight)
        val bmp = Bitmap.createBitmap(tela.width, tela.height, Bitmap.Config.ARGB_8888)
        tela.draw(Canvas(bmp))
        FileOutputStream(File(saida, "$nome.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun widget(cls: Class<out android.appwidget.AppWidgetProvider>, layout: Int): View {
        val sombra = shadowOf(AppWidgetManager.getInstance(ctx))
        val id = sombra.createWidget(cls, layout)
        return sombra.getViewFor(id)
    }

    @Test
    fun desenhar() {
        val curio = widget(CurioWidget::class.java, R.layout.widget_curio)
        val news = widget(NewsWidget::class.java, R.layout.widget_news)
        salvar("tela", listOf(curio to 250, news to 330))

        // cartão virado (porquê) e a curiosidade mais longa
        val todas = Curiosidades.todas(ctx)
        val longa = todas.indices.maxBy { todas[it].fato.length }
        Prefs.setPosicao(ctx, CurioWidget.TIPO, (longa - Curiosidades.inicioDoDia(todas.size) + todas.size) % todas.size)
        val c1 = widget(CurioWidget::class.java, R.layout.widget_curio)
        val maisLongoPorque = todas.indices.maxBy { todas[it].porque.length }
        Prefs.setPosicao(ctx, CurioWidget.TIPO, (maisLongoPorque - Curiosidades.inicioDoDia(todas.size) + todas.size) % todas.size)
        Prefs.setVirada(ctx, maisLongoPorque)
        val c2 = widget(CurioWidget::class.java, R.layout.widget_curio)
        salvar("limites", listOf(c1 to 250, c2 to 250))
    }

    /** Cartões do modo deslizar no tamanho que o StackView dá ao filho (~90% da área). */
    @Test
    fun desenharPilha() {
        val todas = Curiosidades.todas(ctx)
        val longo = todas.indices.maxBy { todas[it].fato.length }
        val longoPq = todas.indices.maxBy { todas[it].porque.length }
        fun curio(idx: Int, porque: Boolean): View {
            val rv = android.widget.RemoteViews(ctx.packageName, R.layout.item_curio_swipe_0)
            rv.setInt(R.id.card, "setBackgroundResource", Paleta.cartao(idx))
            rv.setTextViewText(R.id.fact, todas[idx].fato); rv.setTextViewText(R.id.why, todas[idx].porque)
            rv.setViewVisibility(R.id.fact, if (porque) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.back, if (porque) View.VISIBLE else View.GONE)
            return rv.apply(ctx, android.widget.FrameLayout(ctx))
        }
        val n = Noticias.salvas(ctx)[0]
        val rv = android.widget.RemoteViews(ctx.packageName, R.layout.item_news_swipe_0)
        rv.setTextViewText(R.id.title, n.titulo); rv.setTextViewText(R.id.source, "${n.tema} · ${n.fonte}")
        val news = rv.apply(ctx, android.widget.FrameLayout(ctx))
        val tela = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(30), dp(30), dp(30), dp(30))
            setBackgroundColor(Color.parseColor("#2A2468"))
            listOf(curio(longo, false), curio(longoPq, true), news).forEach {
                addView(it, LinearLayout.LayoutParams(dp(335), dp(176)).apply { bottomMargin = dp(20) })
            }
        }
        tela.measure(View.MeasureSpec.makeMeasureSpec(dp(412), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        tela.layout(0, 0, tela.measuredWidth, tela.measuredHeight)
        val bmp = Bitmap.createBitmap(tela.width, tela.height, Bitmap.Config.ARGB_8888)
        tela.draw(Canvas(bmp))
        FileOutputStream(File(saida, "pilha.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BotaoTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    @Before fun antes() { iniciarWork(ctx); noticiasExemplo(ctx); modoTocar(ctx) }

    private fun frente(v: View, ids: IntArray): String {
        val f = v.findViewById<ViewFlipper>(R.id.flipper)
        return v.findViewById<TextView>(ids[f.displayedChild]).text.toString()
    }

    /**
     * O Robolectric ignora atualizações parciais, então aqui o widget é remontado depois do toque
     * para conferir que o estado (posição, espaço visível, texto) avança como deve.
     */
    @Test
    fun avancaCurioENoticia() {
        val sombra = shadowOf(AppWidgetManager.getInstance(ctx))
        val idC = sombra.createWidget(CurioWidget::class.java, R.layout.widget_curio)
        val idN = sombra.createWidget(NewsWidget::class.java, R.layout.widget_news)
        val c0 = frente(sombra.getViewFor(idC), Slots.FACT)
        val n0 = frente(sombra.getViewFor(idN), Slots.TITLE)
        CurioWidget().onReceive(ctx, Intent(ctx, CurioWidget::class.java).setAction(CurioWidget.ACAO_PROXIMA))
        NewsWidget().onReceive(ctx, Intent(ctx, NewsWidget::class.java).setAction(NewsWidget.ACAO_PROXIMA))
        CurioWidget.remontarTodos(ctx); NewsWidget.remontarTodos(ctx)
        val c1 = frente(sombra.getViewFor(idC), Slots.FACT)
        val n1 = frente(sombra.getViewFor(idN), Slots.TITLE)
        println("CURIO '$c0' -> '$c1'\nNOTICIA '$n0' -> '$n1'")
        assert(c0 != c1 && n0 != n1)
        // virar mostra o porquê do cartão da frente
        CurioWidget().onReceive(ctx, Intent(ctx, CurioWidget::class.java).setAction(CurioWidget.ACAO_VIRAR))
        CurioWidget.remontarTodos(ctx)
        val v = sombra.getViewFor(idC)
        val slot = v.findViewById<ViewFlipper>(R.id.flipper).displayedChild
        assert(v.findViewById<View>(Slots.BACK[slot]).visibility == View.VISIBLE)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoticiasTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun filtro() {
        assert(Noticias.pontuar("Programa de reflorestamento planta meio milhão de mudas nativas", "") > 0)
        assert(Noticias.pontuar("Mortes violentas intencionais caem 9,4% no ano", "") > 0)
        assert(Noticias.pontuar("Moraes reduz penas de mais 27 condenados", "") < 0)
        assert(Noticias.pontuar("Idosa de 103 anos costura 150 naninhas para doar", "") < 0)
        assert(Noticias.pontuar("Quem foi Lance Henriksen, ator de 'Aliens'", "") < 0)
        assert(Noticias.pontuar("Tiroteio deixa oito mortos em Salvador", "") < 0)
    }

    /** Busca de verdade nos feeds (só roda com -Dnoticias.live=true). */
    @Test
    fun buscaReal() {
        Assume.assumeTrue(System.getProperty("noticias.live") == "true")
        Noticias.atualizar(ctx, forcar = true)
        val lista = Noticias.salvas(ctx)
        lista.forEach { println("NOTICIA [${it.fonte}] ${it.titulo}") }
        assert(lista.size == 3 && lista.map { it.fonte }.toSet().size == 3)
    }
}
