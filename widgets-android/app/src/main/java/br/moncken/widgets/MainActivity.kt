package br.moncken.widgets

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import java.util.Locale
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
        kotlin.concurrent.thread { TempoWidget.atualizarTodos(applicationContext) }

        val grupo = findViewById<android.widget.RadioGroup>(R.id.modo)
        grupo.check(if (Modo.deslizar(this)) R.id.modo_deslizar else R.id.modo_tocar)
        mostrarModo()
        grupo.setOnCheckedChangeListener { _, id ->
            Modo.definir(this, if (id == R.id.modo_deslizar) Modo.DESLIZAR else Modo.TOCAR)
            mostrarModo()
        }

        findViewById<Button>(R.id.add_curio).setOnClickListener { fixar(CurioWidget::class.java) }
        findViewById<Button>(R.id.add_news).setOnClickListener { fixar(NewsWidget::class.java) }
        findViewById<Button>(R.id.refresh).setOnClickListener {
            Agenda.forcar(this)
            Toast.makeText(this, "Buscando notícias…", Toast.LENGTH_SHORT).show()
        }
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("forcar").observeForever(observador)

        TempoAgenda.garantir(this)
        findViewById<Button>(R.id.add_tempo).setOnClickListener { fixar(TempoWidget::class.java) }
        findViewById<Button>(R.id.local).setOnClickListener {
            if (Tempo.local(this).fixo) pedirLocal() else {
                Tempo.usarGrajau(this); TempoAgenda.forcar(this); mostrarTempo()
            }
        }
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("tempo_forcar").observeForever(observadorTempo)
    }

    private val observadorTempo = androidx.lifecycle.Observer<List<WorkInfo>> { infos ->
        if (infos?.firstOrNull()?.state?.isFinished == true) mostrarTempo()
    }

    // ---------- "Usar onde estou": uma localização aproximada, pega uma vez ----------

    private fun pedirLocal() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) pegarLocal()
        else requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 7)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 7 && res.firstOrNull() == PackageManager.PERMISSION_GRANTED) pegarLocal()
        else if (code == 7) Toast.makeText(this, "Sem permissão de localização: o widget segue no Grajaú.", Toast.LENGTH_LONG).show()
    }

    @SuppressLint("MissingPermission")
    private fun pegarLocal() {
        val lm = getSystemService(LocationManager::class.java)
        val ativos = lm.getProviders(true)
        val prov = listOf(LocationManager.NETWORK_PROVIDER, "fused", LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { it in ativos }
        if (prov == null) { Toast.makeText(this, "Ligue a localização do celular e tente de novo.", Toast.LENGTH_LONG).show(); return }
        Toast.makeText(this, "Procurando onde você está…", Toast.LENGTH_SHORT).show()
        val usar = { loc: Location? ->
            val l = loc ?: ativos.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
            if (l == null) Toast.makeText(this, "Não achei a localização agora. Tente de novo em instantes.", Toast.LENGTH_LONG).show()
            else kotlin.concurrent.thread {
                val nome = runCatching {
                    @Suppress("DEPRECATION")
                    Geocoder(this, Locale("pt", "BR")).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull()
                        ?.let { it.subLocality ?: it.locality ?: it.subAdminArea }
                }.getOrNull() ?: "Aqui"
                Tempo.usarAqui(this, nome, l.latitude, l.longitude)
                TempoAgenda.forcar(this)
                runOnUiThread { mostrarTempo() }
            }
        }
        if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(prov, null, mainExecutor) { usar(it) }
        else usar(null)
    }

    private fun mostrarTempo() {
        val l = Tempo.local(this)
        findViewById<Button>(R.id.local).text = if (l.fixo) "Usar onde estou" else "Voltar para o Grajaú"
        val p = Tempo.salva(this)
        val ms = Prefs.abertura(this)
        findViewById<TextView>(R.id.tempo_status).text = buildString {
            append("Local: ${l.nome}.\n")
            if (p == null) append("Ainda sem previsão: ela chega assim que houver internet.\n")
            else {
                val h = Tempo.horaAgora()
                append("Agora: ${p.horas[h].temp}°, ${Tempo.condicao(p, h).lowercase()}. ")
                append("Hoje entre ${p.horas.minOf { it.temp }}° e ${p.horas.maxOf { it.temp }}°.\n")
            }
            val diag = Prefs.diagnostico(this@MainActivity)
            if (diag != null) append("Última vez que a régua abriu: $diag")
            else if (ms >= 0) append("A camada da régua levou $ms ms para aparecer na última vez.")
        }
    }

    private val observador = androidx.lifecycle.Observer<List<WorkInfo>> { infos ->
        if (infos?.firstOrNull()?.state == WorkInfo.State.SUCCEEDED) mostrarStatus()
    }

    override fun onDestroy() {
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("forcar").removeObserver(observador)
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("tempo_forcar").removeObserver(observadorTempo)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        mostrarStatus()
        mostrarTempo()
    }

    private fun mostrarModo() {
        findViewById<TextView>(R.id.modo_info).text = if (Modo.deslizar(this))
            "Deslize o cartão da frente para cima ou para baixo. É o único gesto que o Android permite em widgets, e a pilha fica no desenho do sistema, em cascata."
        else
            "Cartões tortos como no protótipo, com animação ao passar. Widgets não aceitam arrastar nesse desenho: passe tocando no › ou nos cartões de trás."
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
