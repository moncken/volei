package br.moncken.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.StackView
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

/** Desenha um StackView real do Android com os cartões do modo deslizar, para ver o que aparece atrás. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class PilhaTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun desenhar(nome: String, alturaDp: Int, porque: Boolean, noticia: Boolean) {
        // Os mais longos primeiro: o pior caso para caber no cartão da frente.
        val todas = Curiosidades.todas(ctx).sortedByDescending { if (porque) it.porque.length else it.fato.length }
        noticiasExemplo(ctx); val noticias = Noticias.salvas(ctx)
        val stack = StackView(ctx)
        stack.adapter = object : BaseAdapter() {
            override fun getCount() = 20
            override fun getItem(p: Int) = p
            override fun getItemId(p: Int) = p.toLong()
            override fun getViewTypeCount() = 3
            override fun getItemViewType(p: Int) = p % 3
            override fun getView(p: Int, v: View?, parent: ViewGroup): View {
                val rv = if (noticia) RemoteViews(ctx.packageName, NewsPilhaService.LAYOUTS[p % 3]).apply {
                    val n = noticias[p % noticias.size]
                    setInt(R.id.card, "setBackgroundResource", Paleta.cartao(NewsWidget.CORES[p % 3]))
                    setTextViewText(R.id.title, n.titulo)
                    setTextViewText(R.id.source, "${n.tema} · ${n.fonte}")
                } else RemoteViews(ctx.packageName, CurioPilhaService.LAYOUTS[p % 3]).apply {
                    setInt(R.id.card, "setBackgroundResource", Paleta.cartao(p))
                    setTextViewText(R.id.fact, todas[p].fato)
                    setTextViewText(R.id.why, todas[p].porque)
                    setViewVisibility(R.id.fact, if (porque) View.GONE else View.VISIBLE)
                    setViewVisibility(R.id.back, if (porque) View.VISIBLE else View.GONE)
                }
                return rv.apply(ctx, parent)
            }
        }
        val tela = FrameLayout(ctx).apply {
            setBackgroundColor(Color.parseColor("#2A2468"))
            setPadding(dp(16), dp(20), dp(16), dp(20))
            addView(stack, FrameLayout.LayoutParams(dp(372), dp(alturaDp)))
        }
        repeat(3) {
            tela.measure(View.MeasureSpec.makeMeasureSpec(dp(404), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dp(alturaDp + 40), View.MeasureSpec.EXACTLY))
            tela.layout(0, 0, tela.measuredWidth, tela.measuredHeight)
            ShadowLooper.idleMainLooper()
        }
        val bmp = Bitmap.createBitmap(tela.width, tela.height, Bitmap.Config.ARGB_8888)
        tela.draw(Canvas(bmp))
        val out = File(System.getProperty("visual.out") ?: "build/visual").apply { mkdirs() }
        FileOutputStream(File(out, "$nome.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun curio3() = desenhar("pilha_curio_3", 236, false, false)
    @Test fun porque3() = desenhar("pilha_porque_3", 236, true, false)
    @Test fun curio4() = desenhar("pilha_curio_4", 340, false, false)
    @Test fun news3() = desenhar("pilha_news_3", 236, false, true)
}
