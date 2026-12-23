package br.moncken.widgets

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import kotlin.math.roundToInt
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Desenha o widget do tempo nas 24 horas do dia de exemplo e com a régua aberta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class TempoTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val saida = File(System.getProperty("visual.out") ?: "build/visual").apply { mkdirs() }
    private fun salvar(nome: String, b: Bitmap) = FileOutputStream(File(saida, "$nome.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test
    fun horas() {
        val p = Tempo.exemplo()
        val (w, h) = TempoArte.pixels(ctx, 180f, 186f)
        for (hora in 0 until 24) salvar("tempo_%02d".format(hora), TempoArte.imagem(ctx, w, h, p, hora, false, w / 180f))
    }

    @Test
    fun reguaEFormatos() {
        val p = Tempo.exemplo()
        val (w, h) = TempoArte.pixels(ctx, 180f, 186f)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        TempoArte.compor(ctx, android.graphics.Canvas(b), w, h, p, 15.4f, TempoArte.Regua(15.4f))
        salvar("tempo_regua", b)
        for ((nome, wd, hd) in listOf(Triple("largo", 340f, 180f), Triple("alto", 170f, 260f), Triple("baixo", 250f, 110f), Triple("pequeno", 120f, 120f))) {
            val (ww, hh) = TempoArte.pixels(ctx, wd, hd)
            salvar("tempo_$nome", TempoArte.imagem(ctx, ww, hh, p, 18, false, ww / wd))
        }
    }
}

/** As faixas invisíveis: hora certa em cada uma e o retângulo do widget refeito a partir da faixa tocada. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xxhdpi")
class ReguaTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun faixasERetangulo() {
        for ((w, h) in listOf(498 to 516, 720 to 560, 340 to 700, 1000 to 330)) {
            val v = android.view.LayoutInflater.from(ctx).inflate(R.layout.widget_tempo, null)
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            v.layout(37, 211, 37 + w, 211 + h) // posição qualquer na tela
            val raiz = v as android.view.ViewGroup
            fun limites(id: Int): android.graphics.Rect {
                val f = v.findViewById<android.view.View>(id)
                var x = 0; var y = 0; var cur: android.view.View? = f
                while (cur != null) { x += cur.left; y += cur.top; cur = cur.parent as? android.view.View }
                return android.graphics.Rect(x, y, x + f.width, y + f.height)
            }
            val real = android.graphics.Rect(37, 211, 37 + w, 211 + h)
            val ids = (0 until 24).map { ctx.resources.getIdentifier("h%02d".format(it), "id", ctx.packageName) }
            for (i in 0 until 24) {
                val r = TempoWidget.retanguloDoWidget(TempoWidget.TIPO_FAIXA, i, limites(ids[i]))
                org.junit.Assert.assertTrue("faixa $i em ${w}x$h: $r != $real",
                    kotlin.math.abs(r.top - real.top) <= 3 && r.left == real.left && r.right == real.right && kotlin.math.abs(r.bottom - real.bottom) <= 1)
                // O centro da faixa da hora i, na borda esquerda, cai na própria faixa i (a de cima de todas que o contêm).
                val y = (TempoArte.yDaHora(i.toFloat()) * h).toInt()
                val topo = (0 until 24).filter { val b = limites(ids[it]); y + 211 >= b.top }.max()
                org.junit.Assert.assertEquals("hora no ponto da faixa $i", i, topo)
            }
            for ((tipo, id) in listOf(TempoWidget.TIPO_RESTO to R.id.resto, TempoWidget.TIPO_BARRA to R.id.barra)) {
                val r = TempoWidget.retanguloDoWidget(tipo, 0, limites(id))
                org.junit.Assert.assertTrue("tipo $tipo em ${w}x$h: $r != $real",
                    kotlin.math.abs(r.left - real.left) <= 2 && kotlin.math.abs(r.top - real.top) <= 3 && r.right == real.right && r.bottom == real.bottom)
            }
            raiz.childCount
        }
    }

    @Test
    fun arrastarEscolheAHora() {
        iniciarWork(ctx)
        val i = android.content.Intent(ctx, ReguaActivity::class.java)
            .putExtra(TempoWidget.EXTRA_TIPO, TempoWidget.TIPO_RESTO)
        i.sourceBounds = android.graphics.Rect(100 + (498 * 0.16f).toInt(), 300, 598, 816)
        val ctl = org.robolectric.Robolectric.buildActivity(ReguaActivity::class.java, i).setup()
        val act = ctl.get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val raiz = act.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup
        val vista = raiz.getChildAt(0) as ReguaView
        org.junit.Assert.assertTrue("largura ${vista.layoutParams.width}", kotlin.math.abs(vista.layoutParams.width - 498) <= 2)
        org.junit.Assert.assertEquals(516, vista.layoutParams.height)
        val t = android.os.SystemClock.uptimeMillis()
        fun ev(a: Int, fy: Float) = android.view.MotionEvent.obtain(t, t, a, 10f, fy * 516, 0)
        vista.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_DOWN, TempoArte.yDaHora(2f)))
        vista.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_MOVE, TempoArte.yDaHora(9.2f)))
        vista.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_MOVE, TempoArte.yDaHora(16.8f)))
        vista.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_UP, TempoArte.yDaHora(16.8f)))
        // O encaixe anima por 180ms; depois o widget é redesenhado numa thread e a camada fecha.
        repeat(40) {
            if (act.isFinishing) return@repeat
            org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS)
            Thread.sleep(50)
        }
        org.junit.Assert.assertEquals(17, Tempo.horaMostrada(ctx))
        org.junit.Assert.assertTrue("camada fechou", act.isFinishing)
    }

    /** Launcher que não informa a posição: a camada abre mesmo assim e o arrasto funciona na tela toda. */
    @Test
    fun semPosicaoDoLauncher() {
        iniciarWork(ctx)
        val i = android.content.Intent(ctx, ReguaActivity::class.java)
            .putExtra(TempoWidget.EXTRA_TIPO, TempoWidget.TIPO_FAIXA).putExtra(TempoWidget.EXTRA_HORA, 4)
        val act = org.robolectric.Robolectric.buildActivity(ReguaActivity::class.java, i).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.junit.Assert.assertFalse("camada continua aberta", act.isFinishing)
        val raiz = act.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup
        val vista = raiz.getChildAt(0) as ReguaView
        val lp = vista.layoutParams as android.widget.FrameLayout.LayoutParams
        val t = android.os.SystemClock.uptimeMillis()
        // Arrasta fora do cartão (x = 2px), só pela altura.
        fun ev(a: Int, fy: Float) = android.view.MotionEvent.obtain(t, t, a, 2f, lp.topMargin + fy * vista.layoutParams.height, 0)
        raiz.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_DOWN, TempoArte.yDaHora(4f)))
        raiz.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_MOVE, TempoArte.yDaHora(20.3f)))
        raiz.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_UP, TempoArte.yDaHora(20.3f)))
        repeat(40) {
            if (act.isFinishing) return@repeat
            org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS)
            Thread.sleep(50)
        }
        org.junit.Assert.assertEquals(20, Tempo.horaMostrada(ctx))
        org.junit.Assert.assertTrue("camada fechou", act.isFinishing)
        println("DIAG " + Prefs.diagnostico(ctx))
    }

    /** Launcher que encolhe o widget (como a Samsung): dois toques em horas diferentes ensinam a escala. */
    @Test
    fun escalaDoLauncher() {
        val s = 0.72f; val L = 56; val T = 1766; val wU = 820; val hU = 776
        fun faixa(i: Int): android.graphics.Rect {
            val a = TempoArte.REGUA_ALT * i / 24f
            val top = (T + s * a * hU).roundToInt()
            return android.graphics.Rect(L, top, L + wU, top + ((1 - a) * hU).roundToInt())
        }
        val l1 = Geometria.leitura(TempoWidget.TIPO_FAIXA, 14, faixa(14))
        org.junit.Assert.assertNull(Geometria.calibrar(null, l1))
        val l2 = Geometria.leitura(TempoWidget.TIPO_FAIXA, 3, faixa(3))
        val aprendida = Geometria.calibrar(l1, l2)!!
        org.junit.Assert.assertEquals(s, aprendida, 0.01f)
        val r = Geometria.naTela(l2, aprendida)
        org.junit.Assert.assertEquals(L, r.left)
        org.junit.Assert.assertEquals(T.toFloat(), r.top.toFloat(), 2f)
        org.junit.Assert.assertEquals(s * wU, r.width().toFloat(), 3f)
        org.junit.Assert.assertEquals(s * hU, r.height().toFloat(), 3f)
        // O resto do widget (sem deslocamento vertical) também ensina, pela esquerda.
        val resto = android.graphics.Rect((L + s * TempoArte.REGUA_LARG * wU).roundToInt(), T, 0, T + hU)
        resto.right = resto.left + ((1 - TempoArte.REGUA_LARG) * wU).roundToInt()
        org.junit.Assert.assertEquals(s, Geometria.calibrar(l1, Geometria.leitura(TempoWidget.TIPO_RESTO, 0, resto))!!, 0.01f)
        // Mesma hora duas vezes: não dá para saber.
        org.junit.Assert.assertNull(Geometria.calibrar(l1, Geometria.leitura(TempoWidget.TIPO_FAIXA, 14, faixa(14))))
    }

    @Test
    fun lerOpenMeteo() {
        val horas = org.json.JSONArray(); val t = org.json.JSONArray(); val c = org.json.JSONArray(); val d = org.json.JSONArray()
        for (dia in listOf("2026-12-23", "2026-12-24")) for (h in 0 until 24) {
            horas.put("%sT%02d:00".format(dia, h)); t.put(20.4 + h); c.put(if (h == 15) 63 else 1); d.put(if (h in 6..18) 1 else 0)
        }
        val o = org.json.JSONObject()
            .put("hourly", org.json.JSONObject().put("time", horas).put("temperature_2m", t).put("weather_code", c).put("is_day", d))
            .put("daily", org.json.JSONObject().put("sunrise", org.json.JSONArray().put("2026-12-23T05:07").put("2026-12-24T05:08"))
                .put("sunset", org.json.JSONArray().put("2026-12-23T18:39").put("2026-12-24T18:40")))
        val p = Tempo.ler(o, "Grajaú", java.time.LocalDate.parse("2026-12-24"))
        org.junit.Assert.assertEquals(20, p.horas[0].temp)
        org.junit.Assert.assertEquals(43, p.horas[23].temp)
        org.junit.Assert.assertEquals(5 * 60 + 8, p.nascer)
        org.junit.Assert.assertEquals(Clima.CHUVA, Tempo.clima(p, 15))
        org.junit.Assert.assertEquals(Clima.POR_DO_SOL, Tempo.clima(p, 18))
        org.junit.Assert.assertEquals("Chuva", Tempo.condicao(p, 15))
    }

    /** Busca de verdade no Open-Meteo: só com -Dtempo.live=true. */
    @Test
    fun buscaReal() {
        org.junit.Assume.assumeTrue(System.getProperty("tempo.live") == "true")
        org.junit.Assert.assertTrue(Tempo.atualizar(ctx, forcar = true))
        val p = Tempo.salva(ctx)!!
        println("TEMPO ${p.local} ${p.data} nascer=${p.nascer / 60}h${p.nascer % 60} por=${p.por / 60}h${p.por % 60}")
        for (h in 0 until 24) println("TEMPO %02dh %3d° cod=%2d chuva=%3d%% %s | %s".format(h, p.horas[h].temp, p.horas[h].codigo, p.horas[h].chuva, Tempo.clima(p, h), Tempo.condicao(p, h)))
    }
}
