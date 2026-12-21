package br.moncken.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Desenha os cartões como apareceriam no widget, sobre um papel de parede, e salva PNGs.
 * Não substitui o teste no aparelho, mas mostra cortes de texto, cores e fontes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class VisualTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val saida = File(System.getProperty("visual.out") ?: "build/visual").apply { mkdirs() }

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun cartaoCurio(idx: Int, pos: Int, porque: Boolean): View {
        val c = Curiosidades.todas(ctx)[idx]
        val rv = RemoteViews(ctx.packageName, R.layout.item_curio)
        rv.setInt(R.id.card, "setBackgroundResource", Paleta.cartao(idx))
        rv.setTextViewText(R.id.num, "Nº ${idx + 1}")
        rv.setTextViewText(R.id.fact, c.fato)
        rv.setTextViewText(R.id.why, c.porque)
        rv.setViewVisibility(R.id.front, if (porque) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.back, if (porque) View.VISIBLE else View.GONE)
        return rv.apply(ctx, FrameLayout(ctx))
    }

    private fun cartaoNoticia(n: Noticia, pos: Int): View {
        val rv = RemoteViews(ctx.packageName, R.layout.item_news)
        rv.setInt(R.id.card, "setBackgroundResource", Paleta.cartao(intArrayOf(1, 0, 2)[pos % 3]))
        rv.setTextViewText(R.id.tag, n.tema)
        rv.setTextViewText(R.id.title, n.titulo)
        rv.setTextViewText(R.id.summary, n.resumo)
        rv.setTextViewText(R.id.source, "Fonte: ${n.fonte} · toque no título para ler")
        return rv.apply(ctx, FrameLayout(ctx))
    }

    /** O widget real, com o cartão da frente no lugar do AdapterViewFlipper (que precisa do launcher). */
    private fun widget(layout: Int, cartoes: List<View>, alturaDp: Int, contador: String = "12 de 150", pilha: IntArray = intArrayOf(1, 2)): View {
        val rv = RemoteViews(ctx.packageName, layout)
        rv.setTextViewText(R.id.counter, contador)
        rv.setInt(R.id.pile1, "setBackgroundResource", Paleta.cartao(pilha[0]))
        rv.setInt(R.id.pile2, "setBackgroundResource", Paleta.cartao(pilha[1]))
        val w = rv.apply(ctx, FrameLayout(ctx)) as LinearLayout
        val area = w.getChildAt(1) as FrameLayout
        val flipper = area.findViewById<View>(R.id.stack)
        val i = area.indexOfChild(flipper)
        area.removeView(flipper)
        area.findViewById<View>(R.id.empty).visibility = View.GONE
        area.addView(cartoes.first(), i, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        w.layoutParams = ViewGroup.LayoutParams(dp(380), dp(alturaDp))
        return w
    }

    private fun salvar(nome: String, conteudo: List<View>) {
        val tela = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(40))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#7A3F6B"), Color.parseColor("#2A2468"), Color.parseColor("#0F5C55")))
            conteudo.forEach { v ->
                addView(v, LinearLayout.LayoutParams(v.layoutParams.width, v.layoutParams.height).apply { bottomMargin = dp(24) })
            }
        }
        val wSpec = View.MeasureSpec.makeMeasureSpec(dp(412), View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        tela.measure(wSpec, hSpec)
        tela.layout(0, 0, tela.measuredWidth, tela.measuredHeight)
        val bmp = Bitmap.createBitmap(tela.width, tela.height, Bitmap.Config.ARGB_8888)
        tela.draw(Canvas(bmp))
        FileOutputStream(File(saida, "$nome.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun desenhar() {
        val todas = Curiosidades.todas(ctx)
        // os fatos mais longos, para ver se cabem
        val longos = todas.indices.sortedByDescending { todas[it].fato.length }.take(2)
        val longosPorque = todas.indices.sortedByDescending { todas[it].porque.length }.take(1)
        val exemplo = listOf(
            Noticia("Programa de reflorestamento planta meio milhão de mudas nativas anualmente em áreas impactadas pela Usina de Porto Primavera",
                "Projeto recupera matas ciliares e já devolveu espécies de aves à região.", "https://g1.globo.com", "g1 Natureza", "Natureza"),
            Noticia("Implante para tratamento da toxoplasmose ocular conquista prêmio", "", "https://jornal.usp.br", "Jornal da USP", "Ciência"),
            Noticia("x", "", "https://a", "a", "a"),
        )
        salvar("tela", listOf(
            widget(R.layout.widget_curio, listOf(cartaoCurio(0, 0, false), cartaoCurio(1, 1, false), cartaoCurio(2, 2, false)), 250),
            widget(R.layout.widget_news, exemplo.mapIndexed { i, n -> cartaoNoticia(n, i) }, 330, "1 de 3 hoje", intArrayOf(0, 2)),
        ))
        salvar("limites", listOf(
            widget(R.layout.widget_curio, listOf(cartaoCurio(longos[0], 0, false)), 250),
            widget(R.layout.widget_curio, listOf(cartaoCurio(longos[1], 1, false)), 250),
            widget(R.layout.widget_curio, listOf(cartaoCurio(longosPorque[0], 2, true)), 250),
            widget(R.layout.widget_curio, listOf(cartaoCurio(0, 0, true)), 250),
        ))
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
        val ok = Noticias.atualizar(ctx, forcar = true)
        val lista = Noticias.salvas(ctx)
        println("RESULTADO ok=$ok")
        lista.forEach { println("NOTICIA [${it.fonte} | ${it.tema}] ${it.titulo}\n   ${it.resumo}\n   ${it.link}") }
        assert(lista.size == 3)
        assert(lista.map { it.fonte }.toSet().size == 3)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "xxhdpi")
class AnimacaoTest {
    @Test
    fun animacoesCarregam() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val w = RemoteViews(ctx.packageName, R.layout.widget_curio).apply(ctx, FrameLayout(ctx))
        val f = w.findViewById<android.widget.AdapterViewFlipper>(R.id.stack)
        val saida = f.outAnimation.values.joinToString { it.toString() }
        val entrada = f.inAnimation.values.joinToString { it.toString() }
        println("SAIDA $saida\nENTRADA $entrada")
        assert("translationX" in saida && "alpha" in entrada)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BotaoTest {
    @Test
    fun botaoAvancaCurio() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        androidx.work.WorkManager.initialize(ctx, androidx.work.Configuration.Builder()
            .setExecutor(java.util.concurrent.Executors.newSingleThreadExecutor()).build())
        val sombra = org.robolectric.Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(ctx))
        val id = sombra.createWidget(CurioWidget::class.java, R.layout.widget_curio)
        val antes = sombra.getViewFor(id).findViewById<android.widget.TextView>(R.id.counter).text.toString()
        val clique = Intent(ctx, CurioWidget::class.java).setAction(CurioWidget.ACAO_PROXIMA)
        CurioWidget().onReceive(ctx, clique)
        CurioWidget().onReceive(ctx, clique)
        val depois = sombra.getViewFor(id).findViewById<android.widget.TextView>(R.id.counter).text.toString()
        println("IDS criados=$id encontrados=${CurioWidget.ids(ctx).toList()}")
        println("CONTADOR antes=$antes depois=$depois pos=${Prefs.posicao(ctx, CurioWidget.TIPO)}")
        // O Robolectric ignora partiallyUpdateAppWidget, então aqui só dá para checar que o toque
        // chega ao app e avança a posição; a troca visual precisa ser vista no aparelho.
        assert(Prefs.posicao(ctx, CurioWidget.TIPO) == 2)
    }
}
