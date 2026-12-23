package br.moncken.widgets

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Uma hora da previsão. */
data class Hora(val temp: Int, val codigo: Int, val chuva: Int, val dia: Boolean)

/** A previsão de um dia, hora a hora (0h a 23h), no fuso de São Paulo. */
data class Previsao(
    val local: String,
    val data: LocalDate,
    val horas: List<Hora>,
    val nascer: Int, // minutos desde 0h
    val por: Int,
)

/** O "jeito" da cena: paleta e elementos. */
enum class Clima { NOITE, NEVOA, SOL, NUVEM, CHUVA, CHUVA_NOITE, POR_DO_SOL, ANOITECER }

object Tempo {
    val FUSO: ZoneId = ZoneId.of("America/Sao_Paulo")
    const val GRAJAU = "Grajaú"
    private const val LAT_GRAJAU = -22.9225
    private const val LON_GRAJAU = -43.2626

    private fun p(ctx: Context) = ctx.getSharedPreferences("tempo", Context.MODE_PRIVATE)

    // ---------- Local: Grajaú, ou "onde estou" se o usuário escolher ----------

    data class Local(val nome: String, val lat: Double, val lon: Double, val fixo: Boolean)

    fun local(ctx: Context): Local {
        val pr = p(ctx)
        if (!pr.getBoolean("aqui", false)) return Local(GRAJAU, LAT_GRAJAU, LON_GRAJAU, true)
        return Local(pr.getString("aqui_nome", "Aqui")!!, pr.getFloat("aqui_lat", 0f).toDouble(), pr.getFloat("aqui_lon", 0f).toDouble(), false)
    }

    fun usarAqui(ctx: Context, nome: String, lat: Double, lon: Double) = p(ctx).edit()
        .putBoolean("aqui", true).putString("aqui_nome", nome)
        .putFloat("aqui_lat", lat.toFloat()).putFloat("aqui_lon", lon.toFloat())
        .remove("json").apply()

    fun usarGrajau(ctx: Context) = p(ctx).edit().putBoolean("aqui", false).remove("json").apply()

    // ---------- Hora escolhida na régua (volta sozinha para a hora atual) ----------

    const val VOLTA_MIN = 5L

    fun horaAgora(): Int = LocalDateTime.now(FUSO).hour

    fun horaMostrada(ctx: Context): Int {
        val pr = p(ctx)
        val ate = pr.getLong("escolha_ate", 0)
        return if (System.currentTimeMillis() < ate) pr.getInt("escolha", horaAgora()) else horaAgora()
    }

    fun escolher(ctx: Context, hora: Int) = p(ctx).edit()
        .putInt("escolha", hora.coerceIn(0, 23))
        .putLong("escolha_ate", System.currentTimeMillis() + VOLTA_MIN * 60_000)
        .apply()

    fun voltarAgora(ctx: Context) = p(ctx).edit().remove("escolha_ate").apply()

    // ---------- Previsão: Open-Meteo (grátis, sem chave) ----------

    fun salva(ctx: Context): Previsao? {
        val json = p(ctx).getString("json", null) ?: return null
        return runCatching { ler(JSONObject(json), local(ctx).nome) }.getOrNull()
    }

    /** Busca se a previsão salva tem mais de 2 horas ou é de outro dia. Devolve se mudou algo. */
    fun atualizar(ctx: Context, forcar: Boolean = false): Boolean {
        val pr = p(ctx)
        val idade = System.currentTimeMillis() - pr.getLong("buscado_em", 0)
        val hoje = LocalDate.now(FUSO)
        if (!forcar && idade < 2 * 3600_000 && salva(ctx)?.data == hoje) return false
        val l = local(ctx)
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${l.lat}&longitude=${l.lon}" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,is_day" +
            "&daily=sunrise,sunset&timezone=America%2FSao_Paulo&forecast_days=2"
        val txt = baixar(url)
        val obj = JSONObject(txt)
        ler(obj, l.nome) // valida antes de salvar
        pr.edit().putString("json", txt).putLong("buscado_em", System.currentTimeMillis()).apply()
        return true
    }

    private fun baixar(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "CartoesDoDia/1.0 (Android)")
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Lê a resposta do Open-Meteo e separa as 24 horas de hoje. */
    fun ler(obj: JSONObject, nome: String, hoje: LocalDate = LocalDate.now(FUSO)): Previsao {
        val h = obj.getJSONObject("hourly")
        val tempos = h.getJSONArray("time")
        val temp = h.getJSONArray("temperature_2m")
        val cod = h.getJSONArray("weather_code")
        val chuva = h.optJSONArray("precipitation_probability")
        val dia = h.optJSONArray("is_day")
        val horas = arrayOfNulls<Hora>(24)
        var usado = hoje
        for (alvo in listOf(hoje, hoje.plusDays(1))) {
            for (i in 0 until tempos.length()) {
                val t = LocalDateTime.parse(tempos.getString(i))
                if (t.toLocalDate() != alvo) continue
                horas[t.hour] = Hora(
                    Math.round(temp.optDouble(i, 0.0)).toInt(), cod.optInt(i, 0),
                    chuva?.optInt(i, 0) ?: 0, (dia?.optInt(i, 1) ?: 1) == 1,
                )
            }
            if (horas.all { it != null }) { usado = alvo; break }
        }
        require(horas.all { it != null }) { "previsão incompleta" }
        val d = obj.optJSONObject("daily")
        fun minuto(arr: JSONArray?, pad: Int): Int {
            if (arr == null) return pad
            for (i in 0 until arr.length()) {
                val t = LocalDateTime.parse(arr.getString(i))
                if (t.toLocalDate() == usado) return t.hour * 60 + t.minute
            }
            return pad
        }
        return Previsao(nome, usado, horas.map { it!! }, minuto(d?.optJSONArray("sunrise"), 5 * 60 + 30), minuto(d?.optJSONArray("sunset"), 18 * 60 + 30))
    }

    // ---------- Como cada hora aparece ----------

    fun chove(codigo: Int) = codigo in 51..67 || codigo in 80..82 || codigo in 95..99

    fun clima(p: Previsao, hora: Int): Clima {
        val h = p.horas[hora]
        val horaNascer = p.nascer / 60
        val horaPor = p.por / 60
        if (chove(h.codigo)) return if (h.dia || hora in horaNascer..horaPor) Clima.CHUVA else Clima.CHUVA_NOITE
        return when {
            hora == horaPor -> Clima.POR_DO_SOL
            hora == horaPor + 1 -> Clima.ANOITECER
            hora == horaNascer || hora == horaNascer + 1 -> Clima.NEVOA
            hora < horaNascer || hora > horaPor -> Clima.NOITE
            h.codigo == 3 || h.codigo == 45 || h.codigo == 48 -> Clima.NUVEM
            else -> Clima.SOL
        }
    }

    /** Quantas nuvens desenhar (0 a 3). */
    fun nuvens(codigo: Int) = when (codigo) { 0 -> 0; 1 -> 1; 2 -> 2; else -> 3 }

    fun condicao(p: Previsao, hora: Int): String {
        val h = p.horas[hora]
        val c = clima(p, hora)
        if (c == Clima.POR_DO_SOL) return "Pôr do sol às %dh%02d".format(p.por / 60, p.por % 60)
        if (c == Clima.ANOITECER && h.codigo <= 2) return "Anoitecer"
        if (c == Clima.NEVOA && h.codigo <= 2) return if (hora == p.nascer / 60) "Nascer do sol às %dh%02d".format(p.nascer / 60, p.nascer % 60) else "Névoa da manhã"
        return when (h.codigo) {
            0 -> if (h.dia) "Ensolarado" else "Céu limpo"
            1 -> if (h.dia) "Quase sem nuvens" else "Céu limpo"
            2 -> "Poucas nuvens"
            3 -> "Nublado"
            45, 48 -> "Neblina"
            51, 53, 55, 56, 57 -> "Garoa"
            61, 66, 80 -> "Chuva fraca"
            63 -> "Chuva"
            65, 67, 81, 82 -> "Chuva forte"
            95, 96, 99 -> "Trovoadas"
            else -> "Variável"
        }
    }

    /** Previsão de exemplo, para quando ainda não houve internet (e para os testes). */
    fun exemplo(nome: String = GRAJAU): Previsao {
        val t = intArrayOf(24, 24, 23, 23, 23, 23, 24, 25, 27, 28, 30, 31, 32, 32, 30, 26, 25, 25, 26, 25, 25, 24, 24, 24)
        val c = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 2, 3, 65, 95, 61, 2, 1, 0, 0, 0, 0)
        val pp = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 5, 10, 20, 45, 90, 80, 50, 15, 5, 0, 0, 0, 0)
        return Previsao(nome, LocalDate.now(FUSO), List(24) { Hora(t[it], c[it], pp[it], it in 6..18) }, 6 * 60 + 2, 18 * 60 + 40)
    }
}
