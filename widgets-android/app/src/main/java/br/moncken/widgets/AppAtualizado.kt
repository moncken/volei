package br.moncken.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Depois de instalar uma versão nova por cima, o Android não redesenha os widgets sozinho:
 * eles ficariam com os comandos da versão anterior. Aqui eles são remontados.
 */
class AppAtualizado : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        CurioWidget.remontarTodos(ctx)
        NewsWidget.remontarTodos(ctx)
        Agenda.garantir(ctx)
        TempoAgenda.garantir(ctx)
        val app = ctx.applicationContext
        val r = goAsync()
        kotlin.concurrent.thread { try { TempoWidget.atualizarTodos(app) } finally { r.finish() } }
    }
}
