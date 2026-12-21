package br.moncken.widgets

import android.content.Context
import android.text.Html
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class Noticia(val titulo: String, val resumo: String, val link: String, val fonte: String, val tema: String)

data class Fonte(val nome: String, val tema: String, val url: String, val bonus: Int = 0)

object Noticias {

    val FONTES = listOf(
        Fonte("Jornal da USP", "Ciência", "https://jornal.usp.br/feed/", 1),
        Fonte("Pesquisa FAPESP", "Ciência", "https://revistapesquisa.fapesp.br/feed/", 1),
        Fonte("CicloVivo", "Meio ambiente", "https://ciclovivo.com.br/feed/", 1),
        Fonte("Só Notícia Boa", "Boa notícia", "https://www.sonoticiaboa.com.br/feed"),
        Fonte("BBC News Brasil", "Mundo", "https://feeds.bbci.co.uk/portuguese/rss.xml"),
        Fonte("g1 Ciência e Saúde", "Saúde", "https://g1.globo.com/rss/g1/ciencia-e-saude/"),
        Fonte("g1 Natureza", "Natureza", "https://g1.globo.com/rss/g1/natureza/", 1),
        Fonte("Superinteressante", "Ciência", "https://super.abril.com.br/feed/"),
        Fonte("Agência Brasil", "Brasil", "https://agenciabrasil.ebc.com.br/rss/ultimasnoticias/feed.xml"),
    )

    // ---------- Seleção: o que é uma boa notícia ----------

    private val POSITIVAS = listOf(
        "descobr", "avanc", "cura ", "curar", "tratamento", "terapia", "vacina", "recupera", "restaura", "reflorest",
        "preserv", "protege", "protecao", "renovave", "solar", "eolic", "energia limpa", "recicla", "economia circular",
        "inova", "premio", "premiad", "conquista", "supera", "aprova", "inaugura", "amplia", "gratuit", "nova especie",
        "filhote", "volta a", "retorna", "salva", "resgat", "sustentav", "despolui", "alfabetiz", "pesquisa", "cientista",
        "estudo", "desenvolve", "cria ", "criam", "eletric", "biodiversidade", "floresta", "oceano", "recife", "reduz",
        "queda", "caem", "cai ", "diminui", "melhora", "eficaz", "primeir", "bate recorde", "acesso", "doacao", "doa ",
        "mudas", "nativas", "planta ", "repovoa", "extincao",
    )
    private val REDUCAO = listOf("caem", "cai ", "queda", "reduz", "diminui", "menor")
    private val TRAGEDIA = listOf("morte", "mortes", "mortos", "violencia", "crime", "crimes", "homicidio", "acidentes")
    private val NEGATIVAS = listOf(
        "morre", "morte", "mortos", "mortes", "assassin", "crime", "preso", "presos", "prisao", "policia", "tiroteio",
        "guerra", "ataque", "bomba", "acidente", "tragedia", "desab", "estupro", "abuso", "violencia", "golpe", "fraude",
        "corrupc", "escandalo", "sequestr", "surto", "epidemia", "inflacao", "juros", "crise", "condenad", "julgamento",
        "stf", "eleic", "partido", "deputad", "senador", "presidente", "trump", "bolsonaro", "lula", "moraes", "ditadura",
        "extrema direita", "alerta", "risco", "vilao", "retrocesso", "chuvas", "enchente", "incendio", "corpos", "feridos",
        "homicidio", "demiss", "falencia", "tarifa", "imposto",
    )
    private val CELEBRIDADES = listOf(
        "ator ", "atriz", "cantor", "cantora", "famos", "celebridade", "influenciador", "influencer", "bbb", "reality",
        "novela", "mc ", "youtuber", "tiktok", "instagram", "fofoca", "namor", "casamento", "divorcio", "netflix",
        "streaming", "prime video", "show ", "jogador", "craque", "campeonato", "vence na", "futebol", "esqui", "lutador",
        "copa do mundo", "brasileirao", "flamengo", "corinthians", "palmeiras",
    )
    private val BANAIS = listOf(
        "\\bidos[oa]s? de \\d+", "\\bmenin[oa]s?\\b", "\\bbebes?\\b", "\\bgarot[oa]s?\\b", "\\bvideo\\b", "viraliza",
        "emociona", "homenage", "aniversari", "boas acoes", "retrospectiva", "\\bdicas?\\b", "como fazer", "^veja",
        "o que plantar", "^\\d+ ", "natal", "receita", "fe na humanidade", "adotad", "passagens", "^o que ",
        "^por que ", "^quem ", "^como ", "palavra do ano", "fotorreportagem", "\\?$", "[:“\"]", "entenda", "saiba",
        "recorde mundial de mais", "clique", "inscrever", "podcast", "^boletim", "o boletim",
    ).map { Regex(it) }

    private fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    fun pontuar(titulo: String, resumo: String): Int {
        val t = normalizar(titulo)
        if (CELEBRIDADES.any { it in t }) return -10
        if (BANAIS.any { it.containsMatchIn(t) }) return -10
        val negativas = NEGATIVAS.filter { it in t }
        if (negativas.isNotEmpty()) {
            // "Mortes violentas caem 9%" é boa notícia; "Moraes reduz penas" não é.
            val soTragediaEmQueda = negativas.all { it in TRAGEDIA } && REDUCAO.any { it in t }
            if (!soTragediaEmQueda) return -10
        }
        val tudo = t + " " + normalizar(resumo).take(300)
        return POSITIVAS.count { it in t } * 2 + POSITIVAS.count { it in tudo }
    }

    // ---------- Busca nos feeds ----------

    private data class Item(val n: Noticia, val nota: Int)

    private fun baixar(url: String): String {
        var atual = URL(url)
        repeat(4) {
            val c = atual.openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) CartoesDoDia/0.1")
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    atual = URL(atual, c.getHeaderField("Location") ?: error("redirect"))
                    return@repeat
                }
                if (code != 200) error("HTTP $code")
                return c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
            } finally {
                c.disconnect()
            }
        }
        error("muitos redirecionamentos")
    }

    private fun limpar(html: String): String =
        Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace('\uFFFC', ' ')
            .replace(Regex("(O post|The post) .*$", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun encurtar(s: String, max: Int = 150): String {
        if (s.length <= max) return s
        val corte = s.lastIndexOf(' ', max).takeIf { it > 60 } ?: max
        return s.substring(0, corte).trimEnd(',', ';', ':', '.', ' ') + "…"
    }

    private fun recente(data: String?): Boolean {
        if (data.isNullOrBlank()) return true
        return runCatching {
            val d = runCatching { ZonedDateTime.parse(data.trim(), DateTimeFormatter.RFC_1123_DATE_TIME) }
                .getOrElse { ZonedDateTime.parse(data.trim()) }
            d.toLocalDate().isAfter(LocalDate.now().minusDays(5))
        }.getOrDefault(true)
    }

    private fun ler(fonte: Fonte): List<Item> {
        val xml = baixar(fonte.url)
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(xml.reader())
        val itens = mutableListOf<Item>()
        var dentro = false
        var titulo = ""; var link = ""; var resumo = ""; var data: String? = null
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            val nome = p.name?.lowercase()
            when (p.eventType) {
                XmlPullParser.START_TAG -> when {
                    nome == "item" || nome == "entry" -> {
                        dentro = true; titulo = ""; link = ""; resumo = ""; data = null
                    }
                    !dentro -> {}
                    nome == "title" -> titulo = limpar(p.nextText())
                    nome == "link" -> {
                        val href = p.getAttributeValue(null, "href")
                        if (href != null) { if (link.isEmpty()) link = href } else link = p.nextText().trim()
                    }
                    nome == "description" || nome == "summary" -> resumo = limpar(p.nextText())
                    nome == "pubdate" || nome == "updated" || nome == "published" -> data = p.nextText()
                }
                XmlPullParser.END_TAG -> if (nome == "item" || nome == "entry") {
                    dentro = false
                    if (titulo.isNotBlank() && link.startsWith("http") && recente(data)) {
                        val nota = pontuar(titulo, resumo) + fonte.bonus
                        itens += Item(Noticia(titulo, encurtar(resumo), link, fonte.nome, fonte.tema), nota)
                    }
                }
            }
        }
        return itens
    }

    // ---------- Escolha das 3 do dia ----------

    fun salvas(ctx: Context): List<Noticia> {
        val json = Prefs.noticiasJson(ctx) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Noticia(o.getString("t"), o.getString("r"), o.getString("l"), o.getString("f"), o.getString("m"))
            }
        }.getOrDefault(emptyList())
    }

    /** Busca e guarda as 3 notícias do dia. Retorna true se há notícias de hoje guardadas. */
    fun atualizar(ctx: Context, forcar: Boolean = false): Boolean {
        val hoje = LocalDate.now().toString()
        if (!forcar && Prefs.diaNoticias(ctx) == hoje && salvas(ctx).size >= 3) return true

        val vistas = Prefs.vistas(ctx).toSet()
        val doDia = salvas(ctx).takeIf { Prefs.diaNoticias(ctx) == hoje }?.map { it.link }?.toSet() ?: emptySet()
        val todos = FONTES.flatMap { f -> runCatching { ler(f) }.getOrDefault(emptyList()) }
            .filter { it.n.link !in vistas || it.n.link in doDia }
            .distinctBy { normalizar(it.n.titulo) }
        if (todos.isEmpty()) return false

        val escolhidas = mutableListOf<Item>()
        fun escolher(minimo: Int, fonteUnica: Boolean) {
            for (it in todos.sortedByDescending { it.nota }) {
                if (escolhidas.size >= 3) return
                if (it.nota < minimo || it in escolhidas) continue
                if (fonteUnica && escolhidas.any { e -> e.n.fonte == it.n.fonte }) continue
                escolhidas += it
            }
        }
        escolher(4, true)
        escolher(2, true)
        escolher(2, false)
        if (escolhidas.isEmpty()) return false

        val arr = JSONArray()
        escolhidas.forEach { (n) ->
            arr.put(JSONObject().put("t", n.titulo).put("r", n.resumo).put("l", n.link).put("f", n.fonte).put("m", n.tema))
        }
        Prefs.salvarNoticias(ctx, arr.toString(), hoje, Prefs.vistas(ctx) + escolhidas.map { it.n.link })
        return true
    }
}
