package br.moncken.widgets

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * Camada transparente que abre exatamente por cima do widget do tempo quando a régua é tocada.
 * O widget não recebe a posição do dedo; aqui, sim: arrastar troca a hora ao vivo.
 * Ao soltar, encaixa na hora mais próxima, o widget fica nela e a camada fecha.
 */
class ReguaActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    private var fechando = false
    private val inicio = SystemClock.uptimeMillis()
    private val fecharSozinho = Runnable { fechar(null, "ninguém arrastou em 6 s") }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        semAnimacao(abrindo = true)
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        window.setWindowAnimations(R.style.ReguaAnimacao)

        id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        val tipo = intent.getIntExtra(TempoWidget.EXTRA_TIPO, TempoWidget.TIPO_RESTO)
        val horaTocada = intent.getIntExtra(TempoWidget.EXTRA_HORA, 0)
        val hora = if (tipo == TempoWidget.TIPO_FAIXA) horaTocada else Tempo.horaMostrada(this)
        if (tipo == TempoWidget.TIPO_FAIXA) {
            // O toque já pula para a hora daquele ponto, mesmo que o dedo não arraste depois.
            Tempo.escolher(this, hora)
            TempoAgenda.voltarDepois(this)
            val app = applicationContext
            thread { runCatching { TempoWidget.atualizar(app, id, hora) } }
        }

        // Onde está o widget. O launcher informa o retângulo da faixa tocada (getSourceBounds); se não
        // informar, usa a última posição conhecida deste widget; se nunca houve uma, abre no meio da tela.
        val fonte = intent.sourceBounds
        val alvo: Rect
        var tamU: Pair<Int, Int>
        if (fonte != null && !fonte.isEmpty) {
            val l = Geometria.leitura(tipo, horaTocada, fonte)
            val aprendeu = Geometria.calibrar(Prefs.leitura(this, id), l)
            if (aprendeu != null) Prefs.salvarEscala(this, aprendeu)
            Prefs.salvarLeitura(this, id, l)
            escala = Prefs.escala(this)
            alvo = Geometria.naTela(l, escala)
            tamU = l.wU to l.hU
            origem = "informada pelo launcher ($fonte); escala " + "%.3f".format(escala) +
                (if (aprendeu != null) " (aprendida agora)" else if (Prefs.escalaAprendida(this)) " (aprendida)" else " (estimada)")
            Prefs.salvarRetangulo(this, id, alvo)
        } else {
            val salvo = Prefs.retangulo(this, id)
            val l = Prefs.leitura(this, id)
            if (salvo != null && l != null) {
                alvo = salvo; tamU = l.wU to l.hU; escala = salvo.width().toFloat() / l.wU
                origem = "última conhecida (o launcher não informou)"
            } else {
                alvo = estimado(); tamU = alvo.width() to alvo.height(); escala = 1f
                origem = "estimada no meio da tela (o launcher não informou)"; alinhado = false
            }
        }

        val (p, carregando) = TempoWidget.previsao(this)
        val raiz = FrameLayout(this)
        vista = ReguaView(this, p, hora.toFloat(), carregando) { final -> fechar(final, "soltou em ${TempoArte.rotulo(final)}") }
        val v = vista!!
        // A vista tem o tamanho em que o launcher monta o widget e é encolhida pela mesma escala,
        // para ficar idêntica ao widget por baixo (inclusive os tamanhos de letra).
        raiz.addView(v, FrameLayout.LayoutParams(tamU.first, tamU.second))
        v.pivotX = 0f; v.pivotY = 0f; v.scaleX = escala; v.scaleY = escala
        v.visibility = View.INVISIBLE
        setContentView(raiz)
        // Toques na camada: dentro do widget (com folga de 24dp nas bordas) arrastam a hora;
        // fora, fecham sem mudar nada. Sem a posição exata, a tela toda arrasta.
        val folga = (24 * resources.displayMetrics.density).roundToInt()
        raiz.setOnTouchListener { _, e ->
            val lp = v.layoutParams as FrameLayout.LayoutParams
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                janelaParada = true; mostrar()
                val dentro = e.x >= lp.leftMargin - folga && e.x <= lp.leftMargin + v.width * escala + folga &&
                    e.y >= lp.topMargin - folga && e.y <= lp.topMargin + v.height * escala + folga
                repassando = dentro || !alinhado
                if (!repassando) { fechar(null, "toque fora do widget"); return@setOnTouchListener true }
            }
            if (repassando) {
                val ev = MotionEvent.obtain(e)
                ev.setLocation((e.x - lp.leftMargin) / escala, (e.y - lp.topMargin) / escala)
                v.onTouchEvent(ev)
                ev.recycle()
            }
            true
        }
        raiz.post {
            val pos = IntArray(2)
            raiz.getLocationOnScreen(pos)
            val lp = v.layoutParams as FrameLayout.LayoutParams
            lp.leftMargin = alvo.left - pos[0]
            lp.topMargin = alvo.top - pos[1]
            v.layoutParams = lp
            posicionada = true
            mostrar()
        }
        // Se o launcher ainda animar a janela (deslizando de baixo), a camada só aparece quando ela
        // já parou no lugar; até lá o widget de verdade, já na hora tocada, continua à vista.
        main.postDelayed({ janelaParada = true; mostrar() }, 600)
        // Se ninguém arrastar, a camada não fica presa por cima da tela inicial.
        main.postDelayed(fecharSozinho, 6000)
    }

    private var vista: ReguaView? = null
    private var posicionada = false
    private var janelaParada = false

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        janelaParada = true
        mostrar()
    }

    private fun mostrar() {
        val v = vista ?: return
        if (!posicionada || !janelaParada || v.visibility == View.VISIBLE) return
        v.visibility = View.VISIBLE
        v.post {
            abriuEm = SystemClock.uptimeMillis() - inicio
            Prefs.salvarAbertura(this, abriuEm)
        }
    }
    private var origem = ""
    private var escala = 1f
    private var alinhado = true
    private var repassando = false
    private var abriuEm = -1L
    var toques = 0

    /** Sem posição: o tamanho do widget (pelo que o launcher informa em dp) no meio da tela. */
    private fun estimado(): Rect {
        val d = resources.displayMetrics
        val op = AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
        val w = ((op.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 180) * d.density).roundToInt()
        val h = ((op.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 186) * d.density).roundToInt()
        val x = (d.widthPixels - w) / 2; val y = (d.heightPixels * 0.42f - h / 2f).roundToInt().coerceAtLeast(0)
        return Rect(x, y, x + w, y + h)
    }

    fun tocou() { toques++; main.removeCallbacks(fecharSozinho) }
    fun soltou() { main.removeCallbacks(fecharSozinho); main.postDelayed(fecharSozinho, 6000) }

    /** Fecha a camada; se [hora] não for nula, o widget fica nessa hora (redesenhado antes de fechar). */
    private fun fechar(hora: Int?, motivo: String) {
        if (fechando) return
        fechando = true
        diagnostico(motivo)
        main.removeCallbacks(fecharSozinho)
        if (hora == null) { finish(); semAnimacao(abrindo = false); return }
        Tempo.escolher(this, hora)
        TempoAgenda.voltarDepois(this)
        val app = applicationContext
        thread {
            try {
                runCatching { TempoWidget.atualizar(app, id, hora) }
            } finally {
                // Fecha sempre. Antes, dá um instante para o launcher trocar a imagem.
                main.postDelayed({ finish(); semAnimacao(abrindo = false) }, 140)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun semAnimacao(abrindo: Boolean) {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(if (abrindo) OVERRIDE_TRANSITION_OPEN else OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else overridePendingTransition(0, 0)
    }

    private fun diagnostico(motivo: String) = Prefs.salvarDiagnostico(this,
        "posição $origem; apareceu em ${if (abriuEm >= 0) "$abriuEm ms" else "?"}; " +
            "eventos de toque recebidos: $toques; fechou: $motivo.")

    // Uma pausa rápida (o launcher terminando a animação de abrir) não fecha a camada; só sair de vez.
    override fun onStop() {
        super.onStop()
        if (!fechando) { fechando = true; diagnostico("a camada saiu da tela (início, voltar ou outro app)"); finish() }
    }
}

/** O widget desenhado de novo, agora recebendo o dedo. */
@SuppressLint("ViewConstructor")
class ReguaView(
    ctx: Context, private val p: Previsao, private var u: Float,
    private val carregando: Boolean, private val aoTerminar: (Int) -> Unit,
) : View(ctx) {
    private var arrastando = false
    private var encaixe: ValueAnimator? = null

    override fun onDraw(c: Canvas) {
        TempoArte.compor(context, c, width, height, p, u, if (arrastando) TempoArte.Regua(u) else null, carregando)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val act = context as? ReguaActivity
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                act?.tocou()
                encaixe?.cancel()
                arrastando = true
                u = TempoArte.horaDoY(e.y / height)
                invalidate()
            }
            MotionEvent.ACTION_UP -> soltar(true)
            MotionEvent.ACTION_CANCEL -> soltar(false)
        }
        return true
    }

    private fun soltar(confirmar: Boolean) {
        val alvo = u.roundToInt().coerceIn(0, 23)
        encaixe = ValueAnimator.ofFloat(u, alvo.toFloat()).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener { u = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                var cancelado = false
                override fun onAnimationCancel(a: android.animation.Animator) { cancelado = true }
                override fun onAnimationEnd(a: android.animation.Animator) {
                    if (cancelado) return
                    arrastando = false
                    invalidate()
                    if (confirmar) aoTerminar(alvo) else (context as? ReguaActivity)?.soltou()
                }
            })
            start()
        }
    }

    init { contentDescription = "Arraste para cima ou para baixo para escolher a hora" }
}
