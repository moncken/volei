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

    private fun desenhar(nome: String, larguraDp: Int, alturaDp: Int, porque: Boolean, noticia: Boolean) {
        val tam = Arte.deDp(ctx, larguraDp * 0.9f, alturaDp * 0.9f)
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
                val rv = if (noticia) ItemPilha.noticia(ctx, tam, p % 3, 3, noticias[p % noticias.size])
                else ItemPilha.curio(ctx, tam, p, todas[p], porque)
                return rv.apply(ctx, parent)
            }
        }
        val tela = FrameLayout(ctx).apply {
            setBackgroundColor(Color.parseColor("#2A2468"))
            setPadding(dp(16), dp(20), dp(16), dp(20))
            addView(stack, FrameLayout.LayoutParams(dp(larguraDp), dp(alturaDp)))
        }
        repeat(3) {
            tela.measure(View.MeasureSpec.makeMeasureSpec(dp(larguraDp + 32), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dp(alturaDp + 40), View.MeasureSpec.EXACTLY))
            tela.layout(0, 0, tela.measuredWidth, tela.measuredHeight)
            ShadowLooper.idleMainLooper()
        }
        val bmp = Bitmap.createBitmap(tela.width, tela.height, Bitmap.Config.ARGB_8888)
        tela.draw(Canvas(bmp))
        val out = File(System.getProperty("visual.out") ?: "build/visual").apply { mkdirs() }
        FileOutputStream(File(out, "$nome.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // No S24+ o widget 4×3 da foto tem ~250×200dp.
    @Test fun curio() = desenhar("pilha_curio", 242, 192, false, false)
    @Test fun porque() = desenhar("pilha_porque", 242, 192, true, false)
    @Test fun news() = desenhar("pilha_news", 242, 192, false, true)
    @Test fun curioGrande() = desenhar("pilha_curio_grande", 372, 236, false, false)

    /** Tamanhos pequenos: área da pilha (widget menos 8dp). */
    @Test fun pequenos() {
        val tamanhos = listOf(158 to 158, 158 to 242, 242 to 110, 112 to 112, 112 to 82, 322 to 82)
        for ((w, h) in tamanhos) {
            desenhar("p_${w}x${h}_curio", w, h, false, false)
            desenhar("p_${w}x${h}_porque", w, h, true, false)
            desenhar("p_${w}x${h}_news", w, h, false, true)
        }
    }
}
