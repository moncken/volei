package br.moncken.widgets

import android.content.Context
import org.json.JSONArray
import java.time.LocalDate

/** Uma curiosidade: o fato e o porquê. */
data class Curio(val fato: String, val porque: String, val categoria: String = "")

object Curiosidades {
    @Volatile private var cache: List<Curio>? = null

    fun todas(ctx: Context): List<Curio> = cache ?: synchronized(this) {
        cache ?: run {
            val txt = ctx.assets.open("curiosidades.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(txt)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Curio(o.getString("f"), o.getString("w"), o.optString("c"))
            }.also { cache = it }
        }
    }

    /** A cada dia, uma curiosidade diferente fica no topo da pilha. */
    fun inicioDoDia(total: Int): Int =
        if (total == 0) 0 else ((LocalDate.now().toEpochDay() * 37) % total).toInt()
}

object Paleta {
    private val cartoes = intArrayOf(
        R.drawable.card_ambar, R.drawable.card_menta, R.drawable.card_lavanda,
        R.drawable.card_coral, R.drawable.card_ceu, R.drawable.card_limao,
    )
    fun cartao(i: Int) = cartoes[((i % cartoes.size) + cartoes.size) % cartoes.size]
}

object Prefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("estado", Context.MODE_PRIVATE)

    fun posicao(ctx: Context, tipo: String): Int = p(ctx).getInt("pos_$tipo", 0)
    fun setPosicao(ctx: Context, tipo: String, pos: Int) = p(ctx).edit().putInt("pos_$tipo", pos).apply()

    fun slot(ctx: Context, tipo: String): Int = p(ctx).getInt("slot_$tipo", 0)
    fun setSlot(ctx: Context, tipo: String, slot: Int) = p(ctx).edit().putInt("slot_$tipo", slot).apply()

    fun virada(ctx: Context): Int = p(ctx).getInt("virada", -1)
    fun setVirada(ctx: Context, item: Int) = p(ctx).edit().putInt("virada", item).apply()

    /** Quanto a camada da régua levou para aparecer, da criação até o primeiro desenho (ms). */
    fun salvarAbertura(ctx: Context, ms: Long) = p(ctx).edit().putLong("abertura_ms", ms).apply()
    fun abertura(ctx: Context): Long = p(ctx).getLong("abertura_ms", -1)

    /** O que aconteceu na última vez que a camada da régua abriu (mostrado no app). */
    fun salvarDiagnostico(ctx: Context, txt: String) = p(ctx).edit().putString("regua_diag", txt).apply()
    fun diagnostico(ctx: Context): String? = p(ctx).getString("regua_diag", null)

    fun salvarRetangulo(ctx: Context, id: Int, r: android.graphics.Rect) = p(ctx).edit().putString("regua_rect_$id", r.flattenToString()).apply()
    fun salvarLeitura(ctx: Context, id: Int, l: Leitura) = p(ctx).edit().putString("regua_leitura_$id", l.texto()).apply()
    fun leitura(ctx: Context, id: Int): Leitura? = Leitura.de(p(ctx).getString("regua_leitura_$id", null))
    /** Escala que o launcher aplica aos widgets, aprendida com os toques. */
    fun salvarEscala(ctx: Context, s: Float) = p(ctx).edit().putFloat("regua_escala", s).apply()
    fun escala(ctx: Context): Float = p(ctx).getFloat("regua_escala", Geometria.escalaInicial())
    fun escalaAprendida(ctx: Context) = p(ctx).contains("regua_escala")
    fun retangulo(ctx: Context, id: Int): android.graphics.Rect? =
        p(ctx).getString("regua_rect_$id", null)?.let { android.graphics.Rect.unflattenFromString(it) }

    fun noticiasJson(ctx: Context): String? = p(ctx).getString("noticias", null)
    fun diaNoticias(ctx: Context): String? = p(ctx).getString("dia_noticias", null)
    fun vistas(ctx: Context): List<String> =
        p(ctx).getString("vistas", "")!!.split('\n').filter { it.isNotBlank() }

    fun salvarNoticias(ctx: Context, json: String, dia: String, vistas: List<String>) {
        p(ctx).edit()
            .putString("noticias", json)
            .putString("dia_noticias", dia)
            .putString("vistas", vistas.takeLast(300).joinToString("\n"))
            .putLong("atualizado_em", System.currentTimeMillis())
            .apply()
    }

    fun atualizadoEm(ctx: Context): Long = p(ctx).getLong("atualizado_em", 0)
}
