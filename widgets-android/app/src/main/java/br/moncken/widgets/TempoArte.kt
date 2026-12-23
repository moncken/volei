package br.moncken.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Compõe o widget do tempo: a cena em pixel art ampliada e, por cima, nome, condição,
 * temperatura em fonte pixelada e a barra das 24 horas. O widget e a camada de arrastar usam o mesmo desenho.
 */
object TempoArte {
    /** A régua ocupa a faixa esquerda (16% da largura) do topo até 76% da altura: 24 faixas, uma por hora. */
    const val REGUA_LARG = 0.16f
    const val REGUA_ALT = 0.76f

    /** Centro da faixa da hora [u] (pode ser fracionária), como fração da altura do widget. */
    fun yDaHora(u: Float) = (u + 0.5f) / 24f * REGUA_ALT
    fun horaDoY(fy: Float) = (fy / REGUA_ALT * 24f - 0.5f).coerceIn(0f, 23f)

    /** Tamanho da cena em pixels lógicos: 180 de largura; num widget largo, 186 de altura e mais largura. */
    fun tamanhoLogico(w: Int, h: Int): Pair<Int, Int> =
        if (w.toFloat() / h <= Cena.LARGURA / 186f) Cena.LARGURA to (Cena.LARGURA * h.toFloat() / w).roundToInt().coerceIn(186, 340)
        else (186f * w / h).roundToInt().coerceIn(Cena.LARGURA, 480) to 186

    private class Fontes(ctx: Context) {
        val medio: Typeface = ctx.resources.getFont(R.font.manrope_medium)
        val negrito: Typeface = ctx.resources.getFont(R.font.manrope_bold)
    }
    @Volatile private var f: Fontes? = null
    private fun fontes(ctx: Context) = f ?: Fontes(ctx.applicationContext).also { f = it }

    /** Cenas já desenhadas (pequenas), por clima/hora/formato. */
    private val cache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > 40
    }

    fun cena(p: Previsao, hora: Int, tam: Pair<Int, Int>): Bitmap {
        val clima = Tempo.clima(p, hora)
        val cod = p.horas[hora].codigo
        val chave = "$clima/$hora/$cod/${p.nascer}/${p.por}/${tam.first}x${tam.second}"
        synchronized(cache) { cache[chave]?.let { return it } }
        val b = Cena.desenhar(clima, hora, p.nascer, p.por, cod, tam.second, tam.first)
        synchronized(cache) { cache[chave] = b }
        return b
    }

    /** Estado da régua enquanto o dedo arrasta (só na camada). */
    class Regua(val u: Float)

    /**
     * [dp]: pixels por dp nesta imagem (para os tamanhos mínimos de texto).
     * As medidas seguem o lado menor ([m]), como no protótipo de 180×186, para não estourar em widgets largos.
     */
    fun compor(ctx: Context, c: Canvas, w: Int, h: Int, p: Previsao, u: Float, regua: Regua?, carregando: Boolean = false, dp: Float = ctx.resources.displayMetrics.density) {
        val fs = fontes(ctx)
        val alt = tamanhoLogico(w, h)
        val m = min(w.toFloat(), h * 180f / 186f)
        val a = u.toInt().coerceIn(0, 23)
        val b = min(23, a + 1)
        val frac = u - a
        val hora = u.roundToInt().coerceIn(0, 23)
        val pal = Cena.PALETAS.getValue(Tempo.clima(p, hora))

        // Cartão arredondado com a cena ampliada sem suavizar; troca suave entre duas horas.
        val raio = m * 0.07f
        val forma = Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), raio, raio, Path.Direction.CW) }
        c.save()
        c.clipPath(forma)
        val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
        val dst = Rect(0, 0, w, h)
        c.drawBitmap(cena(p, a, alt), null, dst, pixel)
        val mistura = suave((frac - 0.25f) / 0.5f)
        if (mistura > 0f && b != a) {
            pixel.alpha = (255 * mistura).roundToInt()
            c.drawBitmap(cena(p, b, alt), null, dst, pixel)
            pixel.alpha = 255
        }

        val sombra = 0x73000000
        val apagar = regua != null
        // Temperatura grande em fonte pixelada, à direita.
        val txtTemp = "${p.horas[hora].temp}°"
        val cel = maxOf(m * 0.36f / 15f, 2.2f * dp)
        val dirTemp = w - m * 0.05f
        desenharTemp(c, txtTemp, dirTemp, m * 0.062f, cel, pal.tinta)
        // Nome e condição no canto de cima, no espaço que sobra à esquerda da temperatura.
        val xTexto = m * 0.062f
        val livre = dirTemp - larguraTemp(txtTemp) * cel - m * 0.04f - xTexto
        val nome = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fs.medio; color = pal.tinta
            setShadowLayer(m * 0.008f, 0f, m * 0.003f, sombra)
            if (apagar) alpha = 90
        }
        val txtNome = caber(p.local, nome, livre, maxOf(m * 0.054f, 12.5f * dp), 10 * dp)
        c.drawText(txtNome, xTexto, m * 0.046f - nome.ascent(), nome)
        val cond = Paint(nome)
        val textoCond = caber(if (carregando) "Buscando a previsão…" else Tempo.condicao(p, hora), cond, livre, maxOf(m * 0.039f, 10.5f * dp), 8.5f * dp)
        c.drawText(textoCond, xTexto, m * 0.046f - nome.ascent() + nome.descent() + m * 0.01f - cond.ascent(), cond)

        // Barra das 24 horas, de baixo para cima: marcas, colunas, bolinha e hora.
        val esq = m * 0.066f; val dir = w - m * 0.066f; val larg = dir - esq
        val rot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fs.medio; textSize = maxOf(m * 0.034f, 10 * dp); color = pal.tinta; textAlign = Paint.Align.CENTER
            setShadowLayer(m * 0.006f, 0f, m * 0.002f, sombra)
        }
        val tick = Paint(rot).apply { textSize = maxOf(m * 0.03f, 9 * dp); alpha = 184 }
        val baseTicks = h - m * 0.032f - tick.descent()
        val fundoCols = baseTicks + tick.ascent() - maxOf(m * 0.012f, 2 * dp)
        val altCols = m * 0.095f
        val gap = m * 0.01f
        val colW = (larg - gap * 23) / 24
        val temps = p.horas.map { it.temp }
        val mn = temps.min(); val mx = temps.max()
        val col = Paint()
        for (i in 0 until 24) {
            if (i == hora) continue
            val alto = altCols * (0.18f + 0.82f * if (mx == mn) 0.5f else (temps[i] - mn).toFloat() / (mx - mn))
            col.color = if (i < hora) pal.destaque else pal.apagado
            val x = esq + i * (colW + gap)
            c.drawRect(x, fundoCols - alto, x + colW, fundoCols, col)
        }
        // Marcador: bolinha com a hora em cima, deslizando junto com o dedo.
        val xk = esq + larg * (u + 0.5f) / 24f
        val diam = maxOf(m * 0.038f, 6 * dp)
        val bola = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.tinta; setShadowLayer(m * 0.008f, 0f, m * 0.003f, 0x66000000) }
        val cyBola = fundoCols - diam / 2
        c.drawCircle(xk, cyBola, diam / 2, bola)
        c.drawText(rotulo(hora), xk, cyBola - diam / 2 - maxOf(m * 0.012f, 2 * dp) - rot.descent(), rot)
        // Marcas embaixo; num widget estreito, "Meio-dia" vira "12h".
        val meio = if (larg / dp < 160) "12h" else "Meio-dia"
        for ((pos, t) in listOf(0.02f to "0h", 0.27f to "6h", 0.52f to meio, 0.77f to "18h")) {
            c.drawText(t, maxOf(esq + larg * pos, esq + tick.measureText(t) / 2), baseTicks, tick)
        }

        // Régua visível só enquanto arrasta: pontinhos em pixel, quadradinho e etiqueta da hora.
        if (regua != null) {
            val q = m * 0.011f
            val ponto = Paint().apply { color = pal.tinta; alpha = 140 }
            val xr = m * 0.034f
            for (i in 0 until 24) {
                val y = h * yDaHora(i.toFloat())
                c.drawRect(xr, y - q / 2, xr + q, y + q / 2, ponto)
            }
            val y = h * yDaHora(regua.u)
            val lado = m * 0.022f
            val cheio = Paint().apply { color = pal.tinta }
            val sombraPx = Paint().apply { color = 0x44000000 }
            c.drawRect(xr + q / 2 - lado / 2, y - lado / 2 + q, xr + q / 2 + lado / 2, y + lado / 2 + q, sombraPx)
            c.drawRect(xr + q / 2 - lado / 2, y - lado / 2, xr + q / 2 + lado / 2, y + lado / 2, cheio)
            val et = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fs.negrito; textSize = maxOf(m * 0.036f, 11 * dp); color = pal.fundoEtiqueta }
            val texto = rotulo(regua.u.roundToInt())
            val px = m * 0.066f; val padX = m * 0.018f; val padY = m * 0.011f
            val tw = et.measureText(texto)
            val altEt = et.textSize + padY * 2
            val r = RectF(px, y - altEt / 2, px + tw + padX * 2, y + altEt / 2)
            // Cantos "em degrau", como pixel art.
            c.drawRect(r.left + q, r.top + q, r.right + q, r.bottom + q, sombraPx)
            c.drawRect(r.left + q, r.top, r.right - q, r.bottom, cheio)
            c.drawRect(r.left, r.top + q, r.right, r.bottom - q, cheio)
            c.drawText(texto, r.left + padX, y - (et.ascent() + et.descent()) / 2, et)
        }
        c.restore()
    }

    fun rotulo(h: Int) = if (h == 12) "Meio-dia" else "${h}h"

    private fun suave(t: Float) = if (t <= 0f) 0f else if (t >= 1f) 1f else t * t * (3 - 2 * t)

    // ---------- Fonte pixelada 5×7 para a temperatura ----------

    private val GLIFOS = mapOf(
        '0' to arrayOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
        '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to arrayOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to arrayOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to arrayOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        '-' to arrayOf("000", "000", "000", "111", "000", "000", "000"),
        '°' to arrayOf("010", "101", "010", "000", "000", "000", "000"),
    )

    private fun larguraTemp(txt: String) = txt.sumOf { (GLIFOS[it]?.get(0)?.length ?: 3) + 1 } - 1

    /** Diminui o texto até caber em [larg] (sem passar de [minimo]); se nem assim couber, termina em "…". */
    private fun caber(txt: String, p: Paint, larg: Float, tamanho: Float, minimo: Float): String {
        var t = tamanho
        p.textSize = t
        while (p.measureText(txt) > larg && t > minimo) { t -= 0.5f; p.textSize = t }
        return android.text.TextUtils.ellipsize(txt, android.text.TextPaint(p), larg.coerceAtLeast(1f), android.text.TextUtils.TruncateAt.END).toString()
    }

    /** Desenha [txt] alinhado à direita em [dir], com o topo em [topo] e cada pixel com lado [cel]. */
    private fun desenharTemp(c: Canvas, txt: String, dir: Float, topo: Float, cel: Float, cor: Int) {
        var x = dir - larguraTemp(txt) * cel
        val som = Paint().apply { color = 0x40000000 }
        val tinta = Paint().apply { color = cor }
        for (ch in txt) {
            val g = GLIFOS[ch] ?: continue
            for ((li, linha) in g.withIndex()) for ((ci, v) in linha.withIndex()) if (v == '1') {
                val x0 = x + ci * cel; val y0 = topo + li * cel
                c.drawRect(x0 + cel * 0.6f, y0 + cel * 0.6f, x0 + cel * 1.6f, y0 + cel * 1.6f, som)
            }
            for ((li, linha) in g.withIndex()) for ((ci, v) in linha.withIndex()) if (v == '1') {
                val x0 = x + ci * cel; val y0 = topo + li * cel
                c.drawRect(x0, y0, x0 + cel + 0.5f, y0 + cel + 0.5f, tinta)
            }
            x += (g[0].length + 1) * cel
        }
    }

    // ---------- Imagem do widget ----------

    private const val PIXELS_MAX = 640_000f

    /** Tamanho do widget em pixels, a partir do que o launcher informa (retrato: largura mínima, altura máxima). */
    fun tamanho(ctx: Context, id: Int): Triple<Int, Int, Float> {
        // Se a camada da régua já viu o widget na tela, usa o tamanho real (a Samsung informa um maior).
        Prefs.retangulo(ctx, id)?.takeIf { it.width() > 0 && it.height() > 0 }?.let { r ->
            val d = ctx.resources.displayMetrics.density
            val (w, h) = pixels(ctx, r.width() / d, r.height() / d)
            return Triple(w, h, w * d / r.width())
        }
        val op = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(id)
        val wDp = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 180
        val hDp = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 186
        val (w, h) = pixels(ctx, wDp.toFloat(), hDp.toFloat())
        return Triple(w, h, w.toFloat() / wDp)
    }

    fun pixels(ctx: Context, wDp: Float, hDp: Float): Pair<Int, Int> {
        val d = ctx.resources.displayMetrics.density
        val esc = min(d, sqrt(PIXELS_MAX / (wDp * hDp)))
        return (wDp * esc).roundToInt() to (hDp * esc).roundToInt()
    }

    fun imagem(ctx: Context, w: Int, h: Int, p: Previsao, hora: Int, carregando: Boolean, dp: Float = ctx.resources.displayMetrics.density): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        compor(ctx, Canvas(bmp), w, h, p, hora.toFloat(), null, carregando, dp)
        return bmp
    }
}
