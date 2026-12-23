package br.moncken.widgets

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * A cena em pixel art (lago, montanha com neve, casinha, pinheiros, juncos), desenhada pixel a pixel
 * em baixa resolução (180 de largura) e depois ampliada sem suavizar. A altura acompanha o formato do widget.
 */
object Cena {
    const val LARGURA = 180

    /** Paleta de cada clima. */
    class Paleta(
        val ceuTopo: Int, val ceuMeio: Int, val ceuHorizonte: Int,
        val astro: Int, val halo: Int,
        val nuvem: Int, val nuvemSombra: Int,
        val montanhaLuz: Int, val montanhaSombra: Int, val neve: Int, val neveSombra: Int,
        val montanhaLonge: Int,
        val arvore: Int, val arvoreSombra: Int,
        val parede: Int, val telhado: Int, val janela: Int, val janelaAcesa: Boolean,
        val agua: Int, val brilho: Int,
        val margem: Int, val junco: Int, val juncoLuz: Int,
        // cores do texto e da barra por cima da cena
        val tinta: Int, val destaque: Int, val apagado: Int, val fundoEtiqueta: Int,
    )

    private fun c(hex: Long) = (hex or 0xFF000000).toInt()

    val PALETAS = mapOf(
        Clima.NOITE to Paleta(
            c(0x0B0D2E), c(0x161A4E), c(0x2E3786), c(0xF3EAD0), c(0x3B4392), c(0x2A3070), c(0x1C2058),
            c(0x3E4C9C), c(0x27306E), c(0x9AA6DE), c(0x6C78BC), c(0x323C84),
            c(0x0E1434), c(0x080C24), c(0xC9B98E), c(0x1A1838), c(0xFFD27A), true,
            c(0x1B2262), c(0xF3EAD0), c(0x0A0C22), c(0x141A3E), c(0x2A3266),
            c(0xF3EAD8), c(0x8D8FE0), c(0x3E4090), c(0x090B20),
        ),
        Clima.NEVOA to Paleta(
            c(0xD86C64), c(0xEA8C78), c(0xF7BBA2), c(0xFFE6CF), c(0xF7C2A8), c(0xF6B4A0), c(0xE08E82),
            c(0xC8686A), c(0x9C4D5C), c(0xF8D6C8), c(0xDDA2A0), c(0xE29C92),
            c(0x6A2E46), c(0x4A2038), c(0xF0C8B0), c(0x5A2440), c(0xFFD9A0), true,
            c(0xE69486), c(0xFFE6CF), c(0x262B4A), c(0x3A3558), c(0xD0706A),
            c(0xFFF3E6), c(0xF08070), c(0xA84448), c(0x222846),
        ),
        Clima.SOL to Paleta(
            c(0x2766AE), c(0x3C88C8), c(0x8DCDEC), c(0xFFF7D2), c(0xBDE6F6), c(0xFFFFFF), c(0xC8E2F2),
            c(0x4E7CAE), c(0x2F557F), c(0xEEF6FF), c(0xB6CCE2), c(0x7EB0D8),
            c(0x12324E), c(0x0A2238), c(0xF4F0E4), c(0x1E3A58), c(0x6A8CA8), false,
            c(0x357FBA), c(0xFFFFFF), c(0x0E2A42), c(0x17405C), c(0x2E6A8C),
            c(0xFFFAF0), c(0x5AB8DC), c(0x2A6C98), c(0x0E2A42),
        ),
        Clima.NUVEM to Paleta(
            c(0x627A8C), c(0x7E95A6), c(0xB2C1CC), c(0xE8EEF2), c(0xC4D0D8), c(0xC9D3DA), c(0x9AABB8),
            c(0x687D8E), c(0x4A5E6E), c(0xDDE5EA), c(0xAEBCC6), c(0x8A9DAC),
            c(0x22303B), c(0x17222B), c(0xD8D8D2), c(0x2C3640), c(0x8A96A0), false,
            c(0x7A90A0), c(0xDDE5EA), c(0x16232E), c(0x22323E), c(0x4E6474),
            c(0xF6F8FA), c(0xA4BCCD), c(0x4F6A80), c(0x16232E),
        ),
        Clima.CHUVA to Paleta(
            c(0x34464F), c(0x485E68), c(0x6C838E), c(0xB9CDD6), c(0x5C727C), c(0x56707C), c(0x3C525E),
            c(0x4E626C), c(0x394B55), c(0xA8B6BC), c(0x7E9098), c(0x5C707A),
            c(0x1A2830), c(0x111C22), c(0xBDB49A), c(0x1E2A32), c(0xFFD27A), true,
            c(0x485D68), c(0xB9CDD6), c(0x13212A), c(0x1E2E36), c(0x3E5662),
            c(0xF1EFE4), c(0x93ADB8), c(0x3F5C68), c(0x13212A),
        ),
        Clima.CHUVA_NOITE to Paleta(
            c(0x161E2A), c(0x1F2A38), c(0x34445A), c(0x9FB4C4), c(0x2C3A4C), c(0x2E3C4E), c(0x202C3A),
            c(0x2E3C50), c(0x222E3E), c(0x7A8AA0), c(0x56667C), c(0x34445A),
            c(0x0E161E), c(0x080E14), c(0x8C8470), c(0x121A22), c(0xFFD27A), true,
            c(0x243246), c(0x9FB4C4), c(0x0A1016), c(0x141E28), c(0x2A3A4A),
            c(0xEDEFF2), c(0x7F95B0), c(0x34445E), c(0x0A1016),
        ),
        Clima.POR_DO_SOL to Paleta(
            c(0xA8302A), c(0xE0602E), c(0xFFB04A), c(0xFFD86E), c(0xFF9A3E), c(0xF7A060), c(0xC85A36),
            c(0xC8502E), c(0x8A2C24), c(0xFFC58A), c(0xE08A5A), c(0xE0703A),
            c(0x3A1418), c(0x260C10), c(0xF2B070), c(0x3A1418), c(0xFFE08A), true,
            c(0xD86430), c(0xFFE08A), c(0x2A1418), c(0x401C1C), c(0x9A3A26),
            c(0xFFF2DC), c(0xF2A444), c(0xB33E2A), c(0x2A1418),
        ),
        Clima.ANOITECER to Paleta(
            c(0x231646), c(0x5A2C72), c(0xD87498), c(0xFFF0D8), c(0xB45A8C), c(0x9A4C88), c(0x6A3270),
            c(0x6E3A7E), c(0x48285E), c(0xD9A6D0), c(0xA878A8), c(0x7E4686),
            c(0x1C0F2E), c(0x120820), c(0xD8B8B0), c(0x1C0F2E), c(0xFFD27A), true,
            c(0x5A2F6E), c(0xF6C8D8), c(0x150C24), c(0x22143A), c(0x5A2E66),
            c(0xFFF0F2), c(0xE07FA8), c(0x7A3A78), c(0x150C24),
        ),
    )

    private class Tela(val w: Int, val h: Int) {
        val px = IntArray(w * h)
        fun dentro(x: Int, y: Int) = x in 0 until w && y in 0 until h
        fun set(x: Int, y: Int, cor: Int) { if (dentro(x, y)) px[y * w + x] = cor }
        fun get(x: Int, y: Int): Int = px[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
        fun mistura(x: Int, y: Int, cor: Int, a: Float) { if (dentro(x, y)) px[y * w + x] = mix(px[y * w + x], cor, a) }
        fun ret(x0: Int, y0: Int, x1: Int, y1: Int, cor: Int) {
            for (y in max(0, y0)..min(h - 1, y1)) for (x in max(0, x0)..min(w - 1, x1)) px[y * w + x] = cor
        }
    }

    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    /** Pontilhado ordenado: o "degradê" de pixel art. */
    private fun pontilha(x: Int, y: Int, t: Float) = t * 16 > BAYER[(y and 3) * 4 + (x and 3)] + 0.5f

    fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1 - u) + ((b shr s) and 0xFF) * u).roundToInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun escurece(c: Int, t: Float) = mix(c, 0xFF000000.toInt(), t)

    /** Desenha a cena de uma hora. [altura] em pixels lógicos (a largura é sempre 180). */
    fun desenhar(clima: Clima, hora: Int, nascer: Int, por: Int, codigo: Int, altura: Int, largura: Int = LARGURA): Bitmap {
        val pal = PALETAS.getValue(clima)
        // Widget largo: a cena cresce para os lados (mais pinheiros e margem), com a composição no meio.
        val w = largura.coerceIn(LARGURA, 480)
        val ox = (w - LARGURA) / 2
        val h = altura.coerceIn(96, 340)
        val t = Tela(w, h)
        val rnd = Random(hora * 31 + 7)
        // Horizonte (linha d'água): fixo em relação ao fundo, como no protótipo (103 de 186).
        val hz = h - 83
        val fimLago = h - 46
        val chuva = clima == Clima.CHUVA || clima == Clima.CHUVA_NOITE
        val noite = clima == Clima.NOITE || clima == Clima.CHUVA_NOITE || clima == Clima.ANOITECER

        // Céu: três cores em faixas pontilhadas.
        for (y in 0 until hz) {
            val f = y.toFloat() / hz
            for (x in 0 until w) {
                val cor = if (f < 0.5f) {
                    val k = f / 0.5f; val q = (k * 4).toInt(); val r = k * 4 - q
                    mix(pal.ceuTopo, pal.ceuMeio, (q + if (pontilha(x, y, r)) 1 else 0) / 4f)
                } else {
                    val k = (f - 0.5f) / 0.5f; val q = (k * 4).toInt(); val r = k * 4 - q
                    mix(pal.ceuMeio, pal.ceuHorizonte, (q + if (pontilha(x, y, r)) 1 else 0) / 4f)
                }
                t.set(x, y, cor)
            }
        }

        // Estrelas.
        if (noite) {
            val n = if (clima == Clima.ANOITECER) 10 else if (chuva) 0 else 46
            repeat(n) {
                val x = rnd.nextInt(w); val y = rnd.nextInt((hz * 0.62f).toInt())
                t.mistura(x, y, pal.astro, if (rnd.nextInt(4) == 0) 1f else 0.55f)
                if (rnd.nextInt(9) == 0) { t.mistura(x - 1, y, pal.astro, .4f); t.mistura(x + 1, y, pal.astro, .4f); t.mistura(x, y - 1, pal.astro, .4f); t.mistura(x, y + 1, pal.astro, .4f) }
            }
        }

        // Sol ou lua.
        var astroX = -100; var astroY = -100; var raio = 0
        if (!chuva) {
            when (clima) {
                Clima.NOITE -> { astroX = ox + 58; astroY = (hz * 0.36f).toInt(); raio = 6 }
                Clima.ANOITECER -> { astroX = ox + 140; astroY = (hz * 0.22f).toInt(); raio = 0 }
                else -> {
                    val f = ((hora + 0.5f) * 60 - nascer) / (por - nascer).coerceAtLeast(60)
                    val ff = f.coerceIn(0.03f, 0.97f)
                    // Arco baixo, do lado esquerdo, longe do nome e da temperatura.
                    astroX = ox + (22 + 96 * ff).roundToInt()
                    astroY = (hz - 8 - sin(PI * ff).toFloat() * (hz * 0.52f)).roundToInt()
                    raio = if (clima == Clima.POR_DO_SOL) 9 else if (clima == Clima.NEVOA) 8 else 7
                    if (clima == Clima.POR_DO_SOL) { astroX = ox + 88; astroY = hz - 3 }
                    if (clima == Clima.NEVOA) { astroX = ox + 30; astroY = hz - 22 }
                }
            }
        }
        fun astro() {
            if (chuva) return
            if (raio > 0) {
                // halo pontilhado
                for (y in astroY - raio * 2..astroY + raio * 2) for (x in astroX - raio * 2..astroX + raio * 2) {
                    val d = Math.hypot((x - astroX).toDouble(), (y - astroY).toDouble()).toFloat()
                    if (d in raio.toFloat()..raio * 2f && pontilha(x, y, 1 - (d - raio) / raio) && y < hz) t.mistura(x, y, pal.halo, 0.75f)
                }
                for (y in astroY - raio..astroY + raio) for (x in astroX - raio..astroX + raio) {
                    val dx = x - astroX; val dy = y - astroY
                    if (dx * dx + dy * dy <= raio * raio + 2) {
                        // lua crescente: recorta um círculo deslocado
                        if (clima == Clima.NOITE) {
                            val ex = x - (astroX + 4); val ey = y - (astroY - 2)
                            if (ex * ex + ey * ey <= raio * raio) continue
                        }
                        if (y < hz) t.set(x, y, pal.astro)
                    }
                }
            } else if (clima == Clima.ANOITECER) {
                // primeira estrela, em cruz
                t.set(astroX, astroY, pal.astro); t.set(astroX - 1, astroY, pal.astro); t.set(astroX + 1, astroY, pal.astro)
                t.set(astroX, astroY - 1, pal.astro); t.set(astroX, astroY + 1, pal.astro)
            }
        }
        if (clima != Clima.POR_DO_SOL) astro()

        // Nuvens.
        fun nuvem(cx: Int, cy: Int, larg: Int, cor: Int, sombra: Int) {
            val linhas = intArrayOf(larg / 3, (larg * 2) / 3, larg, larg, (larg * 4) / 5)
            for ((i, l) in linhas.withIndex()) {
                val off = if (i == 0) larg / 8 else if (i == 1) -larg / 10 else 0
                val x0 = cx - l / 2 + off
                for (x in x0 until x0 + l) t.set(x, cy + i, if (i >= 3) sombra else cor)
            }
        }
        val quantas = when {
            chuva -> 0
            clima == Clima.NUVEM -> 5
            clima == Clima.NOITE -> Tempo.nuvens(codigo).coerceAtMost(1)
            clima == Clima.NEVOA -> 1
            else -> max(1, Tempo.nuvens(codigo))
        }
        val posNuvens = listOf(Triple(40, 0.50f, 26), Triple(150, 0.46f, 24), Triple(112, 0.36f, 18), Triple(70, 0.40f, 20), Triple(96, 0.56f, 30))
        for (i in 0 until quantas) {
            val (x, fy, l) = posNuvens[i]
            nuvem(ox + x, (hz * fy).toInt(), l, pal.nuvem, pal.nuvemSombra)
        }

        // Montanha de longe (à direita, atrás dos pinheiros).
        val picoL = ox + 132; val alturaL = (min(56, hz - 18)).coerceAtLeast(20)
        for (x in ox + 80 until w) {
            val topo = hz - (alturaL - abs(x - picoL) * 0.85f).roundToInt()
            for (y in topo until hz) if (y < hz) t.set(x, y, pal.montanhaLonge)
        }
        // Montanha principal com neve.
        val pico = ox + 78; val alturaM = (min(58, hz - 16)).coerceAtLeast(22)
        val ruidoM = IntArray(w) { rnd.nextInt(3) - 1 }
        for (x in 0 until w) {
            val d = abs(x - pico)
            val inclin = if (x < pico) 0.78f else 0.66f
            val topo = hz - (alturaM - d * inclin).roundToInt() + if (d > 3) ruidoM[x] else 0
            for (y in topo until hz) {
                val luz = x < pico - (y - topo) / 6
                var cor = if (luz) pal.montanhaLuz else pal.montanhaSombra
                val limiteNeve = hz - alturaM + 13 + ruidoM[(x + 3) % w] * 2 + (if (x % 5 == 0) 2 else 0)
                if (y < limiteNeve) cor = if (luz) pal.neve else pal.neveSombra
                t.set(x, y, cor)
            }
        }
        // Névoa por cima das montanhas, de manhã.
        if (clima == Clima.NEVOA || codigo == 45 || codigo == 48) {
            for (y in hz - 20 until hz) for (x in 0 until w) {
                val a = 1 - (hz - y) / 20f
                if (pontilha(x, y, a * 0.8f)) t.mistura(x, y, pal.ceuHorizonte, 0.55f)
            }
        }

        if (clima == Clima.POR_DO_SOL) astro() // na frente da montanha, quase no horizonte

        // Fileira de árvores baixas na margem esquerda.
        for (x in 0 until ox + 48) {
            val alt = 4 + ((x * 7 + 3) % 5) + if (x % 6 == 0) 2 else 0
            for (y in hz - alt until hz) t.set(x, y, if (x % 4 == 0) pal.arvoreSombra else pal.arvore)
        }

        // Pinheiros à direita.
        val alturas = intArrayOf(30, 38, 33, 46, 36, 42, 31, 44, 35, 40)
        val pinheiros = (0 until ((w - ox - 118) / 6.5f).toInt() + 1).map { i -> (ox + 118 + (i * 6.5f).roundToInt()) to alturas[i % alturas.size] }
        for ((px, alt) in pinheiros) {
            val a = min(alt, hz - 6)
            for (i in 0 until a) {
                val y = hz - a + i
                val nivel = i % 7
                val meia = ((i * 0.18f) + nivel * 0.45f).roundToInt().coerceAtMost(6)
                for (x in px - meia..px + meia) t.set(x, y, if (x > px) pal.arvoreSombra else pal.arvore)
            }
            t.set(px, hz - a - 1, pal.arvore)
        }

        // Casinha.
        val cx0 = ox + 98; val cx1 = ox + 116
        t.ret(cx0, hz - 12, cx1, hz - 1, pal.parede)
        t.ret(cx0, hz - 12, cx0 + 1, hz - 1, escurece(pal.parede, 0.15f))
        for (i in 0..8) t.ret(cx0 - 2 + i, hz - 13 - i, cx1 + 2 - i, hz - 13 - i, pal.telhado)
        t.ret(cx1 - 4, hz - 22, cx1 - 3, hz - 16, pal.telhado) // chaminé
        val janela = if (pal.janelaAcesa) pal.janela else escurece(pal.parede, 0.45f)
        t.ret(cx0 + 4, hz - 8, cx0 + 6, hz - 6, janela)
        t.ret(cx0 + 12, hz - 8, cx0 + 14, hz - 6, janela)
        if (pal.janelaAcesa) for (y in hz - 11..hz - 4) for (x in cx0 + 2..cx0 + 16) if (pontilha(x, y, 0.18f)) t.mistura(x, y, pal.janela, 0.25f)

        // Lago: reflexo do que está acima, misturado com a água e com ondinhas.
        for (y in hz until fimLago) {
            val prof = (y - hz).toFloat() / (fimLago - hz)
            val onda = if ((y * 7) % 5 == 0) 1 else if ((y * 3) % 7 == 0) -1 else 0
            for (x in 0 until w) {
                val fonte = t.get(x + onda, 2 * hz - y - 1)
                var cor = mix(fonte, pal.agua, 0.45f + prof * 0.35f)
                cor = escurece(cor, 0.1f + prof * 0.12f)
                t.set(x, y, cor)
            }
        }
        // Ondinhas: traços curtos e claros espalhados.
        repeat(34) {
            val ry = hz + 2 + rnd.nextInt(fimLago - hz - 2)
            val rx = rnd.nextInt(w); val l = 2 + rnd.nextInt(5)
            for (k in 0 until l) t.mistura(rx + k, ry, pal.brilho, 0.18f)
        }
        // Brilho do sol/lua na água: traços horizontais.
        if (astroX in 0 until w) {
            for (y in hz + 2 until fimLago step 2) {
                val larg = 3 + (y - hz) / 6 + rnd.nextInt(3)
                val x0 = astroX - larg / 2 + rnd.nextInt(3) - 1
                if (rnd.nextInt(4) != 0) for (x in x0 until x0 + larg) t.mistura(x, y, pal.brilho, 0.75f)
            }
        }
        // Barquinho de dia.
        if (!noite && !chuva) { t.ret(ox + 64, hz + 10, ox + 69, hz + 10, pal.margem); t.ret(ox + 65, hz + 11, ox + 68, hz + 11, pal.margem) }

        // Margem da frente e juncos.
        t.ret(0, fimLago, w - 1, h - 1, pal.margem)
        for (y in fimLago until fimLago + 3) for (x in 0 until w) if (pontilha(x, y, 0.5f - (y - fimLago) * 0.15f)) t.set(x, y, pal.agua)
        var x = 0
        while (x < w) {
            val esquerda = x < 30
            val direita = x > w - 28
            val alto = if (esquerda) 12 + rnd.nextInt(20) else if (direita) 5 + rnd.nextInt(12) else rnd.nextInt(5)
            val topo = fimLago - alto
            for (y in topo until fimLago + 4) t.set(x, y, pal.junco)
            if (rnd.nextInt(3) == 0) t.set(x, topo, pal.juncoLuz)
            if (esquerda && rnd.nextInt(4) == 0) { t.set(x, topo - 1, pal.juncoLuz); t.set(x, topo - 2, pal.juncoLuz) } // pendão
            x += 1 + rnd.nextInt(if (esquerda) 2 else if (direita) 3 else 6)
        }
        for (y in fimLago + 4 until h) for (xx in 0 until w) if (pontilha(xx, y, 0.12f)) t.set(xx, y, pal.junco)

        // Chuva: céu fechado em cima, riscos inclinados e respingos no lago.
        if (chuva) {
            for (i in 0 until w / 34 + 1) nuvem(10 + i * 34, 2 + (i % 2) * 3, 44, pal.nuvem, pal.nuvemSombra)
            for (y in 0 until 10) for (xx in 0 until w) t.set(xx, y, mix(pal.nuvemSombra, pal.nuvem, (y % 3) / 3f))
            val forte = codigo in 63..67 || codigo in 81..82 || codigo >= 95
            repeat(if (forte) 190 else 90) {
                val rx = rnd.nextInt(w + 20) - 10; val ry = rnd.nextInt(h)
                for (k in 0 until 5) t.mistura(rx + k / 3, ry + k, pal.astro, 0.45f)
            }
            repeat(26) {
                val sx = rnd.nextInt(w); val sy = hz + 3 + rnd.nextInt(fimLago - hz - 3)
                t.mistura(sx - 1, sy, pal.brilho, 0.5f); t.mistura(sx + 1, sy, pal.brilho, 0.5f); t.mistura(sx, sy - 1, pal.brilho, 0.6f)
            }
            if (codigo >= 95) { // raio
                var rx = ox + 150; var ry = 10
                while (ry < hz - 30) { t.set(rx, ry, pal.astro); t.set(rx + 1, ry, pal.astro); ry++; if (ry % 4 == 0) rx += if ((ry / 4) % 2 == 0) -2 else 1 }
            }
        }

        // Passarinhos de manhã.
        if (clima == Clima.NEVOA) for ((bx, by) in listOf(64 to 20, 72 to 16, 80 to 22, 92 to 18).map { (a, b) -> (ox + a) to b }) {
            val y0 = (by * hz / 103f).toInt()
            t.set(bx - 1, y0, pal.montanhaSombra); t.set(bx, y0 + 1, pal.montanhaSombra); t.set(bx + 1, y0, pal.montanhaSombra)
        }

        return Bitmap.createBitmap(t.px, w, h, Bitmap.Config.ARGB_8888)
    }
}
