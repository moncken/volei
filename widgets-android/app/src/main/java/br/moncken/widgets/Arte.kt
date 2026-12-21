package br.moncken.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Desenha cada cartão como imagem. O launcher da Samsung ignora fontes próprias em widgets,
 * então a identidade (Fraunces/Manrope, ícone, rótulo, contador, botão) só fica fiel assim.
 */
object Arte {
    /** Tamanho do cartão em dp e quantos pixels por dp usar na imagem. */
    data class Tamanho(val wDp: Float, val hDp: Float, val escala: Float) {
        val wPx get() = (wDp * escala).toInt()
        val hPx get() = (hDp * escala).toInt()
    }

    private const val PIXELS_MAX = 560_000f

    /**
     * O StackView dá a cada cartão 90% da largura e da altura da pilha; a pilha ocupa o widget
     * menos 4dp de cada lado. No retrato, a Samsung informa a largura em MIN_WIDTH e a altura em MAX_HEIGHT.
     */
    fun tamanho(ctx: Context, id: Int): Tamanho {
        val op = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(id)
        val w = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 340
        val h = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 250
        return deDp(ctx, (w - 8) * 0.9f, (h - 8) * 0.9f)
    }

    fun deDp(ctx: Context, wDp: Float, hDp: Float): Tamanho {
        val d = ctx.resources.displayMetrics.density
        val esc = min(d, sqrt(PIXELS_MAX / (wDp * hDp)))
        return Tamanho(wDp, hDp, esc)
    }

    private const val TINTA = 0xFF1E1530.toInt()
    private val CORES = intArrayOf(
        0xFFFFB547.toInt(), 0xFF7EE0C3.toInt(), 0xFFB9A7FF.toInt(),
        0xFFFF9B85.toInt(), 0xFF8FD3FF.toInt(), 0xFFF7E35C.toInt(),
    )
    fun cor(i: Int) = CORES[((i % CORES.size) + CORES.size) % CORES.size]

    /** Nome do ícone (Material Symbols, por ligadura) para cada categoria ou tema. */
    fun icone(rotulo: String) = when (rotulo) {
        "Animais" -> "pets"
        "Espaço" -> "rocket_launch"
        "Corpo humano" -> "accessibility_new"
        "Plantas", "Meio ambiente" -> "eco"
        "Terra e clima" -> "partly_cloudy_day"
        "Ciência" -> "science"
        "Comida" -> "restaurant"
        "História" -> "history_edu"
        "Invenções" -> "lightbulb"
        "Palavras" -> "translate"
        "Lugares" -> "explore"
        "Boa notícia" -> "volunteer_activism"
        "Mundo" -> "public"
        "Saúde" -> "health_and_safety"
        "Natureza" -> "forest"
        "Brasil" -> "flag"
        "Por quê?" -> "help"
        else -> "auto_stories"
    }

    private class Fontes(ctx: Context) {
        val titulo: Typeface = ctx.resources.getFont(R.font.fraunces_semibold)
        val italico: Typeface = ctx.resources.getFont(R.font.fraunces_italic)
        val corpo: Typeface = ctx.resources.getFont(R.font.manrope_medium)
        val negrito: Typeface = ctx.resources.getFont(R.font.manrope_bold)
        val icones: Typeface = ctx.resources.getFont(R.font.icones)
    }
    @Volatile private var fontes: Fontes? = null
    private fun f(ctx: Context) = fontes ?: Fontes(ctx.applicationContext).also { fontes = it }

    enum class Texto { TITULO, CORPO }

    fun cartao(
        ctx: Context, t: Tamanho, cor: Int,
        rotulo: String, contador: String?,
        texto: String, tipo: Texto,
        rodape: String?, botao: String,
    ): Bitmap {
        val fs = f(ctx)
        val s = t.escala
        val bmp = Bitmap.createBitmap(t.wPx, t.hPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Em cartões pequenos tudo encolhe junto (até 70%).
        val k = min(1f, min(t.wDp / 250f, t.hDp / 165f)).coerceAtLeast(0.7f)
        val u = s * k
        // Estreito: o botão não cabe ao lado do rótulo e desce para o canto de baixo (como no widget do Claude).
        val estreito = t.wDp < 205f
        // Baixo demais: sem botão; o cartão inteiro continua sendo tocável.
        val semBotao = t.hDp < 112f
        // Uma fileira só: sem a linha do rótulo nem rodapé; o texto ocupa tudo.
        val faixa = t.hDp < 90f

        // Cartão: margem para a inclinação e a sombra suave embaixo.
        val r = 24 * u
        val caixa = RectF(4 * s, 7 * s, t.wPx - 6 * s, t.hPx - 10 * s)
        p.color = 0x2E140A2E
        c.drawRoundRect(RectF(caixa.left + 2 * s, caixa.top + 5 * s, caixa.right - 2 * s, caixa.bottom + 5 * s), r, r, p)
        p.color = cor
        c.drawRoundRect(caixa, r, r, p)

        val pad = 17 * u
        val esq = caixa.left + pad
        val dir = caixa.right - pad
        var y = caixa.top + 15 * u
        var fim = caixa.bottom - 14 * u

        if (!faixa) {
            // Linha de cima: ícone num círculo claro e o rótulo.
            val diam = 24 * u
            val meio = y + diam / 2
            p.color = 0xF2FFFFFF.toInt()
            c.drawCircle(esq + diam / 2, meio, diam / 2, p)
            val ic = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fs.icones; textSize = 16 * u; color = TINTA; textAlign = Paint.Align.CENTER }
            centrado(c, icone(rotulo), esq + diam / 2, meio, ic)

            // Botão (pílula com seta): ao lado do rótulo ou, se estreito, no canto de baixo.
            val bp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fs.titulo; textSize = 13 * u; color = TINTA }
            val seta = TextPaint(ic).apply { textSize = 15 * u; textAlign = Paint.Align.LEFT }
            val alt = 26 * u
            val largBotao = 12 * u + bp.measureText(botao) + 1 * u + seta.measureText("chevron_right") + 7 * u
            var bot: RectF? = null
            if (!semBotao) {
                val cy = if (estreito) fim - alt / 2 else meio
                bot = RectF(dir - largBotao, cy - alt / 2, dir, cy + alt / 2)
                p.color = 0x1F1E1530
                c.drawRoundRect(bot, alt / 2, alt / 2, p)
                centrado(c, botao, bot.left + 12 * u, cy, bp)
                centrado(c, "chevron_right", bot.left + 12 * u + bp.measureText(botao) + 1 * u, cy, seta)
            }

            val rp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fs.negrito; textSize = 11.5f * u; color = 0xBF1E1530.toInt() }
            // Fim do rótulo: antes do botão (se ele está em cima) ou do contador (se o estreito o leva para cima).
            var limiteRotulo = if (bot != null && !estreito) bot.left - 8 * u else dir
            var contadorFeito = false
            if (contador != null && (estreito || semBotao) && t.wDp >= 140f) {
                val cp = TextPaint(rp).apply { textAlign = Paint.Align.RIGHT }
                centrado(c, contador, dir, meio, cp)
                limiteRotulo = dir - cp.measureText(contador) - 8 * u
                contadorFeito = true
            }
            val rot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fs.titulo; textSize = 14 * u; color = TINTA }
            val xRot = esq + diam + 8 * u
            centrado(c, elipse(rotulo, rot, limiteRotulo - xRot), xRot, meio, rot)
            y += diam + 9 * u

            // Linha de baixo: fonte (e contador) discretos; no estreito dividem a linha com o botão.
            val restoContador = if (contadorFeito || estreito || semBotao) null else contador
            if (estreito && bot != null) {
                if (rodape != null && bot.left - 8 * u - esq > 40 * u) centrado(c, elipse(rodape, rp, bot.left - 8 * u - esq), esq, bot.centerY(), rp)
                fim = bot.top - 6 * u
            } else if (rodape != null || restoContador != null) {
                val cy = fim - 7 * u
                var limite = dir
                if (restoContador != null) {
                    val cp = TextPaint(rp).apply { textAlign = Paint.Align.RIGHT }
                    centrado(c, restoContador, dir, cy, cp)
                    limite = dir - cp.measureText(restoContador) - 10 * u
                }
                if (rodape != null) centrado(c, elipse(rodape, rp, limite - esq), esq, cy, rp)
                fim -= 15 * u
            }
        }

        // Texto principal: o maior tamanho que couber, alinhado em cima. Se nem o menor couber, termina em "…".
        val area = fim - y
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = if (tipo == Texto.TITULO) fs.titulo else fs.corpo
            color = TINTA
        }
        val largTexto = (dir - esq).toInt()
        val (maxSp, minSp, entre) = if (tipo == Texto.TITULO) Triple(26f, 10.5f, 1.05f) else Triple(17f, 9f, 1.1f)
        fun montar(linhas: Int) = StaticLayout.Builder.obtain(texto, 0, texto.length, tp, largTexto)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, entre)
            .setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setMaxLines(linhas)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        var sp = maxSp
        var lay: StaticLayout
        while (true) {
            tp.textSize = sp * s
            lay = montar(Int.MAX_VALUE)
            if (lay.height <= area) break
            if (sp <= minSp) {
                val porLinha = lay.height.toFloat() / lay.lineCount
                lay = montar((area / porLinha).toInt().coerceAtLeast(1))
                break
            }
            sp -= 0.5f
        }
        c.save()
        c.translate(esq, y)
        c.clipRect(0f, 0f, largTexto.toFloat(), area)
        lay.draw(c)
        c.restore()
        return bmp
    }

    private fun elipse(txt: String, p: TextPaint, larg: Float) =
        android.text.TextUtils.ellipsize(txt, p, larg.coerceAtLeast(1f), android.text.TextUtils.TruncateAt.END).toString()

    /** Desenha uma linha de texto com o centro vertical em [cy]. */
    private fun centrado(c: Canvas, txt: String, x: Float, cy: Float, p: Paint) {
        val fm = p.fontMetrics
        c.drawText(txt, x, cy - (fm.ascent + fm.descent) / 2, p)
    }
}
