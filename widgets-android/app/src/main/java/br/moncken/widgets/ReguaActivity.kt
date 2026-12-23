package br.moncken.widgets

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Canvas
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
    private val fecharSozinho = Runnable { fechar(null) }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        semAnimacao(abrindo = true)
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)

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

        val fonte = intent.sourceBounds
        if (fonte == null) { finish(); semAnimacao(abrindo = false); return }
        val alvo = TempoWidget.retanguloDoWidget(tipo, horaTocada, fonte)

        val (p, carregando) = TempoWidget.previsao(this)
        val raiz = FrameLayout(this)
        val vista = ReguaView(this, p, hora.toFloat(), carregando) { final -> fechar(final) }
        raiz.addView(vista, FrameLayout.LayoutParams(alvo.width(), alvo.height()))
        vista.visibility = View.INVISIBLE
        setContentView(raiz)
        // Toque fora do widget fecha a camada sem mudar nada.
        raiz.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_DOWN) fechar(null); true }
        raiz.post {
            val pos = IntArray(2)
            raiz.getLocationOnScreen(pos)
            val lp = vista.layoutParams as FrameLayout.LayoutParams
            lp.leftMargin = alvo.left - pos[0]
            lp.topMargin = alvo.top - pos[1]
            vista.layoutParams = lp
            vista.visibility = View.VISIBLE
            vista.post { Prefs.salvarAbertura(this, SystemClock.uptimeMillis() - inicio) }
        }
        // Se ninguém arrastar, a camada não fica presa por cima da tela inicial.
        main.postDelayed(fecharSozinho, 3500)
    }

    fun tocou() = main.removeCallbacks(fecharSozinho)
    fun soltou() { main.removeCallbacks(fecharSozinho); main.postDelayed(fecharSozinho, 3500) }

    /** Fecha a camada; se [hora] não for nula, o widget fica nessa hora (redesenhado antes de fechar). */
    private fun fechar(hora: Int?) {
        if (fechando) return
        fechando = true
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

    override fun onPause() {
        super.onPause()
        // Saiu por outro caminho (botão de início, notificação): não deixa a camada para trás.
        if (!fechando) { fechando = true; finish() }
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
