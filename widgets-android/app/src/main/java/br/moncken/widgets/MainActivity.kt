package br.moncken.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.text.format.DateUtils
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.work.WorkInfo
import androidx.work.WorkManager

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Agenda.garantir(this)
        CurioWidget.remontarTodos(this)
        NewsWidget.remontarTodos(this)

        findViewById<Button>(R.id.add_curio).setOnClickListener { fixar(CurioWidget::class.java) }
        findViewById<Button>(R.id.add_news).setOnClickListener { fixar(NewsWidget::class.java) }
        findViewById<Button>(R.id.refresh).setOnClickListener {
            Agenda.forcar(this)
            Toast.makeText(this, "Buscando notícias…", Toast.LENGTH_SHORT).show()
        }
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("forcar").observeForever(observador)
    }

    private val observador = androidx.lifecycle.Observer<List<WorkInfo>> { infos ->
        if (infos?.firstOrNull()?.state == WorkInfo.State.SUCCEEDED) mostrarStatus()
    }

    override fun onDestroy() {
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("forcar").removeObserver(observador)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        mostrarStatus()
    }

    private fun fixar(cls: Class<*>) {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, cls), null, null)
        } else {
            Toast.makeText(this, "Segure um espaço vazio da tela inicial › Widgets › Cartões do Dia", Toast.LENGTH_LONG).show()
        }
    }

    private fun mostrarStatus() {
        val noticias = Noticias.salvas(this)
        val quando = Prefs.atualizadoEm(this)
        val texto = buildString {
            append("${Curiosidades.todas(this@MainActivity).size} curiosidades no aparelho.\n")
            if (noticias.isEmpty()) {
                append("Ainda sem notícias: elas chegam assim que houver internet.")
            } else {
                append("Notícias de hoje, atualizadas ")
                append(DateUtils.getRelativeTimeSpanString(quando))
                append(":\n")
                noticias.forEach { append("• ${it.titulo} (${it.fonte})\n") }
            }
        }
        findViewById<TextView>(R.id.status).text = texto
    }
}
