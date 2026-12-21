package br.moncken.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/**
 * Widget Curiosidades. Sem coleção (o launcher da Samsung ignorava a troca de cartão nela):
 * o cartão da frente é desenhado direto no widget, em dois espaços (a/b) de um ViewFlipper.
 * Para avançar, o próximo cartão é escrito no espaço escondido e o ViewFlipper troca de espaço,
 * com animação. Tudo por atualização parcial, a mesma que já atualizava o contador.
 */
class CurioWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        Agenda.garantir(ctx)
    }

    /** Ao redimensionar, redesenha os cartões no tamanho novo. */
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, op: android.os.Bundle) {
        if (Modo.deslizar(ctx)) Deslizar.recarregar(ctx, intArrayOf(id))
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Deslizar.ACAO_VIRAR -> {
                val item = intent.getIntExtra(Deslizar.EXTRA_ITEM, -1)
                Prefs.setVirada(ctx, if (Prefs.virada(ctx) == item) -1 else item)
                Deslizar.recarregar(ctx, ids(ctx))
            }
            ACAO_VIRAR -> {
                val pos = Prefs.posicao(ctx, TIPO)
                val virada = if (Prefs.virada(ctx) == item(ctx, pos)) -1 else item(ctx, pos)
                Prefs.setVirada(ctx, virada)
                val slot = Prefs.slot(ctx, TIPO)
                parcial(ctx) {
                    setViewVisibility(Slots.FRONT[slot], if (virada == -1) View.VISIBLE else View.GONE)
                    setViewVisibility(Slots.BACK[slot], if (virada == -1) View.GONE else View.VISIBLE)
                }
            }
            ACAO_PROXIMA -> {
                val total = Curiosidades.todas(ctx).size
                val pos = (Prefs.posicao(ctx, TIPO) + 1) % total
                val slot = 1 - Prefs.slot(ctx, TIPO)
                Prefs.setPosicao(ctx, TIPO, pos)
                Prefs.setSlot(ctx, TIPO, slot)
                Prefs.setVirada(ctx, -1)
                parcial(ctx) {
                    preencher(ctx, this, slot, pos)
                    setDisplayedChild(R.id.flipper, slot)
                    enfeitar(ctx, this, pos)
                }
            }
        }
    }

    companion object {
        const val TIPO = "curio"
        const val ACAO_VIRAR = "br.moncken.widgets.VIRAR"
        const val ACAO_PROXIMA = "br.moncken.widgets.PROXIMA_CURIO"

        fun item(ctx: Context, pos: Int): Int {
            val total = Curiosidades.todas(ctx).size
            return (Curiosidades.inicioDoDia(total) + pos) % total
        }

        fun preencher(ctx: Context, rv: RemoteViews, slot: Int, pos: Int, virada: Boolean = false) {
            val idx = item(ctx, pos)
            val c = Curiosidades.todas(ctx)[idx]
            rv.setInt(Slots.CARD[slot], "setBackgroundResource", Paleta.cartao(idx))
            rv.setTextViewText(Slots.NUM[slot], "Nº ${idx + 1}")
            rv.setTextViewText(Slots.FACT[slot], c.fato)
            rv.setTextViewText(Slots.WHY[slot], c.porque)
            rv.setViewVisibility(Slots.FRONT[slot], if (virada) View.GONE else View.VISIBLE)
            rv.setViewVisibility(Slots.BACK[slot], if (virada) View.VISIBLE else View.GONE)
        }

        /** Contador e cores dos dois cartões de trás (as dos próximos da fila). */
        fun enfeitar(ctx: Context, rv: RemoteViews, pos: Int) {
            val total = Curiosidades.todas(ctx).size
            rv.setTextViewText(R.id.counter, "${item(ctx, pos) + 1} de $total")
            rv.setInt(R.id.pile1, "setBackgroundResource", Paleta.cartao(item(ctx, (pos + 1) % total)))
            rv.setInt(R.id.pile2, "setBackgroundResource", Paleta.cartao(item(ctx, (pos + 2) % total)))
        }

        fun montar(ctx: Context, id: Int): RemoteViews =
            if (Modo.deslizar(ctx)) Deslizar.montarCurio(ctx, id) else montarTocar(ctx, id)

        fun montarTocar(ctx: Context, id: Int) = RemoteViews(ctx.packageName, R.layout.widget_curio).apply {
            val total = Curiosidades.todas(ctx).size
            val pos = Prefs.posicao(ctx, TIPO) % total
            val slot = Prefs.slot(ctx, TIPO)
            preencher(ctx, this, slot, pos, Prefs.virada(ctx) == item(ctx, pos))
            preencher(ctx, this, 1 - slot, (pos + total - 1) % total)
            setDisplayedChild(R.id.flipper, slot)
            enfeitar(ctx, this, pos)
            setViewVisibility(R.id.empty, View.GONE)

            val virar = PendingIntent.getBroadcast(ctx, 0,
                Intent(ctx, CurioWidget::class.java).setAction(ACAO_VIRAR),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            Slots.CARD.forEach { setOnClickPendingIntent(it, virar) }

            val proxima = PendingIntent.getBroadcast(ctx, 1,
                Intent(ctx, CurioWidget::class.java).setAction(ACAO_PROXIMA),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            setOnClickPendingIntent(R.id.btn_next, proxima)
            setOnClickPendingIntent(R.id.pile1, proxima)
            setOnClickPendingIntent(R.id.pile2, proxima)
        }

        fun ids(ctx: Context): IntArray = AppWidgetManager.getInstance(ctx)
            .getAppWidgetIds(ComponentName(ctx, CurioWidget::class.java))

        private fun parcial(ctx: Context, bloco: RemoteViews.() -> Unit) {
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { mgr.partiallyUpdateAppWidget(it, RemoteViews(ctx.packageName, R.layout.widget_curio).apply(bloco)) }
        }

        fun remontarTodos(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { mgr.updateAppWidget(it, montar(ctx, it)) }
        }

        /** Chamado várias vezes ao dia: se virou o dia, a fila recomeça na curiosidade nova. */
        fun atualizarDados(ctx: Context) {
            val hoje = java.time.LocalDate.now().toEpochDay().toInt()
            if (Prefs.posicao(ctx, "dia_curio") != hoje) {
                Prefs.setPosicao(ctx, "dia_curio", hoje)
                Prefs.setPosicao(ctx, TIPO, 0)
                Prefs.setVirada(ctx, -1)
                remontarTodos(ctx)
                if (Modo.deslizar(ctx)) Deslizar.recarregar(ctx, ids(ctx))
            }
        }
    }
}
