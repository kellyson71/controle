// Versões nativas e leves de componentes do React Bits (https://reactbits.dev), © 2026 David Haz,
// MIT + Commons Clause: ver LICENCA-REACTBITS.md. Uso dentro do app; não redistribuir os componentes à parte.
// Regra: desenho simples em Canvas e nenhum quadro gasto com o componente parado.
package br.kr.controle

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.graphics.*
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.*
import kotlin.math.*

/** Cor com função: amarelo confirma, vermelho cancela, DESTAQUE diz qual computador está na mão. */
object Tom {
    const val FUNDO = 0xFF202B2F.toInt(); const val POCO = 0xFF151D20.toInt(); const val PLACA = 0xFF33434A.toInt(); const val TRILHO = 0xFF172023.toInt()
    const val LINHA = 0xFF43555D.toInt(); const val SOMBRA = 0xFF10171A.toInt(); const val TINTA = 0xFFF3F0E7.toInt(); const val APAGADO = 0xFFA9B6B7.toInt(); const val ESCURO = 0xFF141B1E.toInt()
    const val AMARELO = 0xFFF6C433.toInt(); const val VERDE = 0xFF45CF97.toInt(); const val AMBAR = 0xFFFFA94D.toInt(); const val VERMELHO = 0xFFFF7D66.toInt()
    const val MAC = 0xFFD9E0E3.toInt(); const val CACHY = 0xFF2ED1AE.toInt()
    var DESTAQUE = CACHY
}
private val D = Resources.getSystem().displayMetrics.density
val Int.dp get() = (this * D + .5f).toInt()
val Float.dp get() = this * D
val SAIDA = PathInterpolator(.23f, 1f, .32f, 1f)
fun animado() = ValueAnimator.areAnimatorsEnabled()
fun mistura(a: Int, b: Int, t: Float): Int {
    fun c(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * t).toInt() shl s
    return c(24) or c(16) or c(8) or c(0)
}
private fun alfa(cor: Int, a: Float) = (cor and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
private fun suave(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * x * (x * (x * 6 - 15) + 10) }

/** Chama [passo] a cada quadro enquanto ele devolver true; depois dorme. */
class Relogio(private val v: View, private val passo: (Float) -> Boolean) : Runnable {
    private var antes = 0L; private var vivo = false
    fun acorda() { if (!vivo) { vivo = true; antes = 0; v.postOnAnimation(this) } }
    override fun run() {
        if (!v.isAttachedToWindow || !v.isShown) { vivo = false; return }
        val t = System.nanoTime(); val dt = if (antes == 0L) .016f else ((t - antes) / 1e9f).coerceAtMost(.034f); antes = t
        if (passo(dt)) v.postOnAnimation(this) else vivo = false
        v.invalidate()
    }
}
class Mola(var x: Float, private val rigidez: Float, private val atrito: Float) {
    var alvo = x; var v = 0f
    fun anda(dt: Float): Boolean {
        repeat(2) { v += ((alvo - x) * rigidez - v * atrito) * dt / 2; x += v * dt / 2 }
        if (abs(alvo - x) < .002f && abs(v) < .02f) { x = alvo; v = 0f; return false }
        return true
    }
}

/** DotGrid: pontos que fogem do dedo, onda no toque e volta com mola. */
class DotGrid(private val v: View) {
    private val passo = 23f.dp; private var n = 0; private var w = 0; private var h = 0
    private var bx = FloatArray(0); private var by = bx; private var ox = bx; private var oy = bx; private var vx = bx; private var vy = bx
    private val faixas = 6; private var pts = Array(faixas) { FloatArray(0) }; private val qt = IntArray(faixas)
    private val tintas = Array(faixas) { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; val t = it / (faixas - 1f); strokeWidth = (3.2f + 3.6f * t).dp } }
    init { cores() }
    fun cores() = tintas.forEachIndexed { i, p -> p.color = mistura(0xFF2C3A40.toInt(), Tom.DESTAQUE, i / (faixas - 1f)) }
    private var dx = 0f; private var dy = 0f; private var fx = 0f; private var fy = 0f; private var presenca = 0f; var dentro = false
    private val ondas = ArrayList<FloatArray>()
    private val relogio = Relogio(v, ::anda)
    fun tamanho(lw: Int, lh: Int) {
        if (lw == w && lh == h || lw == 0 || lh == 0) return
        w = lw; h = lh; val c = (w / passo).toInt().coerceAtLeast(1); val l = (h / passo).toInt().coerceAtLeast(1); n = c * l
        bx = FloatArray(n) { (w - (c - 1) * passo) / 2 + it % c * passo }; by = FloatArray(n) { (h - (l - 1) * passo) / 2 + it / c * passo }
        ox = FloatArray(n); oy = FloatArray(n); vx = FloatArray(n); vy = FloatArray(n); pts = Array(faixas) { FloatArray(n * 2) }
    }
    fun dedo(x: Float, y: Float, mx: Float, my: Float) { dx = x; dy = y; fx += mx; fy += my; dentro = true; if (animado()) relogio.acorda() }
    fun onda(x: Float, y: Float) { if (animado()) { if (ondas.size < 3) ondas += floatArrayOf(x, y, 0f); relogio.acorda() } }
    private fun anda(dt: Float): Boolean {
        val r = 110f.dp; var mexe = false; presenca += ((if (dentro) 1f else 0f) - presenca) * (1 - exp(-dt / .12f))
        for (o in ondas) o[2] += dt * 620f.dp
        val vel = hypot(fx, fy).coerceAtMost(40f.dp)
        for (i in 0 until n) {
            var ax = -ox[i] * 170 - vx[i] * 13; var ay = -oy[i] * 170 - vy[i] * 13
            val ex = bx[i] + ox[i] - dx; val ey = by[i] + oy[i] - dy
            if (vel > 0 && abs(ex) < r && abs(ey) < r) { val d = hypot(ex, ey); if (d < r) { val f = suave(1 - d / r) * vel * 95; val k = if (d > 1) 1 / d else 0f; ax += f * ex * k; ay += f * ey * k } }
            for (o in ondas) { val px = bx[i] - o[0]; val py = by[i] - o[1]; val d = hypot(px, py); val u = (d - o[2]) / (30f.dp); if (abs(u) < 1.6f && d > 1) { val f = exp(-u * u) * (1 - o[2] / 330f.dp).coerceAtLeast(0f) * 2600f.dp; ax += f * px / d; ay += f * py / d } }
            vx[i] += ax * dt; vy[i] += ay * dt; ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            if (abs(ox[i]) + abs(oy[i]) > .25f || abs(vx[i]) + abs(vy[i]) > 4f) mexe = true
        }
        fx = 0f; fy = 0f; ondas.removeAll { it[2] > 340f.dp }
        if (!mexe && !dentro && presenca < .02f) { presenca = 0f; ox.fill(0f); oy.fill(0f); vx.fill(0f); vy.fill(0f) }
        // Com o dedo parado não há o que redesenhar: o próximo movimento acorda de novo.
        return mexe || ondas.isNotEmpty() || (if (dentro) presenca < .97f else presenca > 0)
    }
    fun desenha(c: Canvas) {
        qt.fill(0); val r = 120f.dp
        for (i in 0 until n) {
            val x = bx[i] + ox[i]; val y = by[i] + oy[i]; var e = (abs(ox[i]) + abs(oy[i])) / 16f.dp
            if (presenca > 0) { val d = hypot(x - dx, y - dy); if (d < r) e = max(e, suave(1 - d / r) * .8f * presenca) }
            val k = (e.coerceAtMost(1f) * (faixas - 1) + .5f).toInt(); pts[k][qt[k]++] = x; pts[k][qt[k]++] = y
        }
        for (k in 0 until faixas) if (qt[k] > 0) c.drawPoints(pts[k], 0, qt[k], tintas[k])
    }
}

/** ClickSpark: faíscas no ponto do toque. */
class ClickSpark(v: View) {
    private val f = ArrayList<FloatArray>(); private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tom.TINTA; strokeWidth = 2f.dp; strokeCap = Paint.Cap.ROUND }
    private val relogio = Relogio(v) { dt -> f.forEach { it[2] += dt / .4f }; f.removeAll { it[2] >= 1 }; f.isNotEmpty() }
    fun solta(x: Float, y: Float) { if (animado() && f.size < 4) { f += floatArrayOf(x, y, 0f); relogio.acorda() } }
    fun desenha(c: Canvas) { for (s in f) { val e = s[2] * (2 - s[2]); val d = (10 + e * 22).dp; val l = 10 * (1 - e).dp; for (k in 0 until 8) { val a = k * PI.toFloat() / 4; val x = cos(a); val y = sin(a); c.drawLine(s[0] + d * x, s[1] + d * y, s[0] + (d + l) * x, s[1] + (d + l) * y, p) } } }
}

/** ShinyText enquanto [brilha] e DecryptedText a cada texto novo. */
@SuppressLint("AppCompatCustomView")
class TextoVivo(c: Context) : TextView(c) {
    var brilha = false; set(x) { field = x; if (x && animado()) relogio.acorda() else { paint.shader = null; invalidate() } }
    private var final = ""; private var t = 1f; private var luz = 0f; private val m = Matrix(); private var grad: LinearGradient? = null
    private val relogio = Relogio(this) { dt ->
        if (t < 1) { t += dt / .45f; val ate = (final.length * t).toInt(); super.setText(if (t >= 1) final else String(CharArray(final.length) { i -> if (i < ate || !final[i].isLetterOrDigit()) final[i] else "abcdefghkmnopqrstuvxz0123456789".random() })) }
        if (brilha) { luz = (luz + dt / 1.6f) % 1f; m.setTranslate((luz * 2.4f - .7f) * max(width, 1), 0f); val g = grad ?: LinearGradient(0f, 0f, 90f.dp, 0f, intArrayOf(currentTextColor, Tom.TINTA, currentTextColor), null, Shader.TileMode.CLAMP).also { grad = it }; g.setLocalMatrix(m); paint.shader = g }
        t < 1 || brilha
    }
    fun mostra(s: String) { if (s == final) return; final = s; contentDescription = s; if (animado() && isShown) { t = 0f; relogio.acorda() } else { t = 1f; text = s } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (brilha) relogio.acorda() }
    override fun onVisibilityAggregated(v: Boolean) { super.onVisibilityAggregated(v); if (v && brilha && animado()) relogio.acorda(); if (!v && t < 1) { t = 1f; text = final } }
}

/** Rodinha do mouse: cilindro com ranhuras, um estalo por passo e embalo ao soltar. Toque = botão do meio. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Roda(c: Context, private val rolo: () -> Rolo, private val meio: () -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var pos = 0f; private var resto = 0f; private var vel = 0f; private var y0 = 0f; private var andou = 0f; private var t0 = 0L; private var preso = false
    private val relogio = Relogio(this) { dt -> if (preso) false else { rola(vel * dt); vel *= exp(-dt / .325f); abs(vel) > 14f.dp } }
    init { contentDescription = "Rodinha do mouse"; isClickable = true }
    // A página anda junto com o dedo; o "tec" marca cada ranhura.
    private fun rola(d: Float) { pos += d; resto += d; if (preso) rolo().anda(0f, d / 1f.dp * FORCA); val passo = 17f.dp; while (abs(resto) >= passo) { resto -= if (resto > 0) passo else -passo; Sente.passo() }; invalidate() }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { preso = true; y0 = e.y; andou = 0f; vel = 0f; t0 = e.eventTime; rolo().segura(); invalidate() }
            MotionEvent.ACTION_MOVE -> { val d = e.y - y0; val dt = (e.eventTime - t0).coerceAtLeast(1) / 1000f; y0 = e.y; t0 = e.eventTime; andou += abs(d); vel = vel * .6f + d / dt * .4f; if (andou > 5f.dp) rola(d) }
            MotionEvent.ACTION_UP -> { preso = false; if (andou < 5f.dp) { Sente.clique(); meio() } else { val v = if (e.eventTime - t0 < 60) vel else 0f; rolo().solta(0f, v / 1f.dp * FORCA); vel = v; if (animado()) relogio.acorda() }; invalidate() }
            MotionEvent.ACTION_CANCEL -> { preso = false; rolo().solta(0f, 0f); invalidate() }
        }
        return true
    }
    private companion object { const val FORCA = 1.6f }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val x = 5f.dp; val r = 13f.dp; val R = h / 2 - 8f.dp
        p.color = Tom.SOMBRA; c.drawRoundRect(x - 3f.dp, 2f.dp, w - x + 3f.dp, h - 2f.dp, r + 3f.dp, r + 3f.dp, p)
        p.color = if (preso) mistura(Tom.PLACA, Tom.TINTA, .12f) else Tom.PLACA; c.drawRoundRect(x, 5f.dp, w - x, h - 5f.dp, r, r, p)
        // Ranhuras de um cilindro: apertadas nas pontas, largas no meio.
        val passo = 17f.dp / R; var a = -1.45f + ((pos / R) % passo + passo) % passo
        p.strokeCap = Paint.Cap.ROUND
        while (a < 1.45f) { val f = cos(a); p.strokeWidth = (1 + 2.4f * f).dp; p.color = mistura(Tom.PLACA, Tom.SOMBRA, f); val y = h / 2 + R * sin(a); c.drawLine(x + 8f.dp, y, w - x - 8f.dp, y, p); a += passo }
    }
}


/** RubberSegment: a marca estica até o destino, solta a ponta de trás e assenta. Dá para arrastar. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Segmentos(c: Context, private val itens: List<String>, atual: Int, private val icones: List<Int> = emptyList(), private val muda: (Int) -> Unit) : LinearLayout(c) {
    private var qual = atual; private val e = Mola(atual.toFloat(), 420f, 34f); private val d = Mola(atual + 1f, 420f, 34f)
    private var pegou = false; private var arrasta = false; private var x0 = 0f; private var desvio = 0f; private var cor = Tom.DESTAQUE; private var corDe = cor; private var tc = 1f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val r = RectF(); private val corta = Path()
    private val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13.5f * c.resources.displayMetrics.scaledDensity; typeface = Typeface.create("sans-serif-medium", 0) }
    private val figuras = icones.map { c.getDrawable(it)!!.mutate() }
    private val relogio = Relogio(this) { dt -> val a = if (arrasta) false else e.anda(dt); val b = if (arrasta) false else d.anda(dt); if (tc < 1) tc = (tc + dt * 5).coerceAtMost(1f); a || b || tc < 1 }
    init {
        setWillNotDraw(false); minimumHeight = 44.dp
        itens.forEachIndexed { i, s -> addView(View(c).apply { contentDescription = s; isClickable = true; isSelected = i == qual; setOnClickListener { vai(i) } }, LayoutParams(0, -1, 1f)) }
    }
    override fun onInterceptTouchEvent(ev: MotionEvent) = true
    private val casa get() = (width - 8f.dp) / itens.size
    private fun vai(i: Int, avisa: Boolean = true) {
        val volta = i < qual; val outro = i != qual; qual = i; e.alvo = i.toFloat(); d.alvo = i + 1f
        // A ponta da frente sai antes; a de trás vem puxada.
        if (outro) { if (volta) e.v = -9f else d.v = 9f }
        if (!animado()) { e.x = e.alvo; d.x = d.alvo }
        for (k in 0 until childCount) getChildAt(k).isSelected = k == i
        if (outro && avisa) { Sente.escolhe(); muda(i) }
        if (Tom.DESTAQUE != cor) { corDe = cor; cor = Tom.DESTAQUE; tc = 0f }; relogio.acorda()
    }
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val x = (ev.x - 4f.dp) / casa
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = x; pegou = x >= e.x && x <= d.x; desvio = x - e.x; arrasta = false }
            MotionEvent.ACTION_MOVE -> if (pegou && (arrasta || abs(x - x0) * casa > 8f.dp)) {
                if (!arrasta) { arrasta = true; parent.requestDisallowInterceptTouchEvent(true) }
                val max = itens.size - 1f; val l = x - desvio; val fora = if (l < 0) l else if (l > max) l - max else 0f
                val puxa = fora * .3f / (1 + abs(fora)); e.x = l.coerceIn(0f, max) + if (puxa > 0) puxa else puxa * .3f; d.x = l.coerceIn(0f, max) + 1 + if (puxa < 0) puxa else puxa * .3f
                e.v = 0f; d.v = 0f; invalidate()
            }
            MotionEvent.ACTION_UP -> { val era = arrasta; arrasta = false; vai((if (era) ((e.x + d.x) / 2) else x).toInt().coerceIn(0, itens.size - 1)) }
            MotionEvent.ACTION_CANCEL -> { arrasta = false; vai(qual) }
        }
        return true
    }
    private fun nomes(c: Canvas, tinta: Int) {
        letra.color = tinta
        for (i in itens.indices) {
            val f = figuras.getOrNull(i); val lado = if (f != null) 17.dp else 0; val vao = if (f != null) 6f.dp else 0f; val cabe = casa - lado - vao - 10f.dp
            var s = itens[i]; if (letra.measureText(s) > cabe) s = s.take(letra.breakText(s, true, cabe - letra.measureText("…"), null)) + "…"
            val w = letra.measureText(s); var x = 4f.dp + casa * i + (casa - w - lado - vao) / 2; val y = height / 2f
            f?.let { it.setTint(tinta); it.setBounds(x.toInt(), (y - lado / 2f).toInt(), x.toInt() + lado, (y + lado / 2f).toInt()); it.draw(c) }; x += lado + vao
            c.drawText(s, x, y - (letra.ascent() + letra.descent()) / 2, letra)
        }
    }
    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); p.color = Tom.TRILHO; r.set(0f, 0f, width.toFloat(), h); c.drawRoundRect(r, h / 2, h / 2, p); nomes(c, Tom.APAGADO)
        val esq = 4f.dp + casa * min(e.x, d.x); val dir = 4f.dp + casa * max(e.x, d.x); val murcha = ((dir - esq) / casa - 1).coerceIn(0f, .8f) * 4f.dp
        r.set(max(esq, 1f.dp), 4f.dp + murcha, min(dir, width - 1f.dp), h - 4f.dp - murcha); p.color = mistura(corDe, cor, tc); c.drawRoundRect(r, h / 2, h / 2, p)
        corta.rewind(); corta.addRoundRect(r, h / 2, h / 2, Path.Direction.CW); c.save(); c.clipPath(corta); nomes(c, Tom.ESCURO); c.restore()
    }
}

/** SquishSwitch: a bolinha estica na corrida e incha sob o dedo. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class Chave(c: Context, rotulo: String, ligado: Boolean, icone: Int = 0, private val muda: (Boolean) -> Unit) : CompoundButton(c) {
    private var calada = false; private val x = Mola(if (ligado) 1f else 0f, 330f, 27f); private val incha = Mola(1f, 520f, 30f)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val r = RectF(); private val figura = if (icone != 0) c.getDrawable(icone)!!.mutate() else null
    private val relogio = Relogio(this) { dt -> val a = x.anda(dt); val b = incha.anda(dt); a || b }
    init {
        isChecked = ligado; minHeight = 48.dp; minWidth = 60.dp; textSize = 15f; setTextColor(Tom.TINTA); isClickable = true; gravity = Gravity.CENTER_VERTICAL; contentDescription = rotulo
        setPadding(4.dp, 0, 68.dp, 0); if (icone == 0) text = rotulo
        setOnCheckedChangeListener { _, l -> x.alvo = if (l) 1f else 0f; if (animado()) relogio.acorda() else { x.x = x.alvo; invalidate() }; if (!calada) { Sente.chave(l); muda(l) } }
    }
    fun por(l: Boolean) { calada = true; isChecked = l; calada = false }
    override fun getAccessibilityClassName() = "android.widget.Switch"
    override fun setPressed(l: Boolean) { super.setPressed(l); @Suppress("UNNECESSARY_SAFE_CALL") incha?.let { it.alvo = if (l) 1.12f else 1f; if (animado()) relogio.acorda() } }
    override fun onDraw(c: Canvas) {
        super.onDraw(c); val w = 56f.dp; val h = 30f.dp; val l = width - w - 4f.dp; val t = (height - h) / 2; val cheio = x.x.coerceIn(0f, 1f)
        p.color = mistura(Tom.TRILHO, Tom.DESTAQUE, cheio); r.set(l, t, l + w, t + h); c.drawRoundRect(r, h / 2, h / 2, p)
        val estica = 1 + min(.4f, abs(x.v) * .045f); val raio = 11f.dp * incha.x; val cx = l + h / 2 + (w - h) * x.x; val cy = t + h / 2
        p.color = mistura(Tom.APAGADO, Tom.ESCURO, cheio); r.set(cx - raio * estica, cy - raio / estica, cx + raio * estica, cy + raio / estica); c.drawRoundRect(r, raio, raio, p)
        figura?.let { it.setTint(mistura(Tom.TRILHO, Tom.DESTAQUE, cheio)); val k = 7.dp; it.setBounds(cx.toInt() - k, cy.toInt() - k, cx.toInt() + k, cy.toInt() + k); it.draw(c) }
    }
}

/** ElasticSlider: engrossa sob o dedo e estica quando passa do fim. Um "tec" a cada marca. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Regua(c: Context, nome: String, private val min: Float, private val max: Float, valor: Float, private val muda: (Float) -> Unit) : View(c) {
    private var v = valor.coerceIn(min, max); private val pos = Mola((v - min) / (max - min), 700f, 48f); private val grossa = Mola(0f, 420f, 26f); private val passa = Mola(0f, 260f, 15f)
    private var preso = false; private var x0 = 0f; private var marca = 0; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val r = RectF()
    private val relogio = Relogio(this) { dt -> val a = pos.anda(dt); val b = grossa.anda(dt); val d = passa.anda(dt); a || b || d }
    init { contentDescription = nome; minimumHeight = 48.dp; isFocusable = true; marca = tec() }
    private fun tec() = ((v - min) / (max - min) * 16).toInt()
    fun por(x: Float) { if (preso) return; v = x.coerceIn(min, max); marca = tec(); pos.alvo = (v - min) / (max - min); relogio.acorda() }
    private val borda get() = 12f.dp
    private fun leva(x: Float) {
        val bruto = (x - borda) / (width - 2 * borda); val t = bruto.coerceIn(0f, 1f); val fora = bruto - t; passa.x = fora / (1 + abs(fora) * 4); passa.alvo = passa.x; passa.v = 0f
        v = min + (max - min) * t; pos.alvo = t; val m = tec(); if (m != marca) { marca = m; Sente.passo() }; muda(v); if (!animado()) pos.x = t; relogio.acorda(); invalidate()
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; preso = false; grossa.alvo = 1f; relogio.acorda() }
            MotionEvent.ACTION_MOVE -> { if (!preso && abs(e.x - x0) > 6f.dp) { preso = true; parent.requestDisallowInterceptTouchEvent(true) }; if (preso) leva(e.x) }
            MotionEvent.ACTION_UP -> { leva(e.x); larga() }
            MotionEvent.ACTION_CANCEL -> larga()
        }
        return true
    }
    private fun larga() { preso = false; grossa.alvo = 0f; passa.alvo = 0f; if (!animado()) passa.x = 0f; relogio.acorda() }
    override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.className = "android.widget.SeekBar"; i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD); i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD); i.setRangeInfo(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.obtain(1, min, max, v)) }
    override fun performAccessibilityAction(a: Int, b: android.os.Bundle?): Boolean { val s = if (a == 4096) 1 else if (a == 8192) -1 else return super.performAccessibilityAction(a, b); por(v + s * (max - min) / 16); muda(v); return true }
    override fun onDraw(c: Canvas) {
        val g = 5f.dp + 5f.dp * grossa.x; val w = width - 2 * borda; val puxa = passa.x * 46f.dp; val esq = borda + min(puxa, 0f); val dir = borda + w + max(puxa, 0f); val y = height / 2f; val fina = g * (1 - min(.45f, abs(passa.x) * 1.4f))
        p.color = Tom.TRILHO; r.set(esq, y - fina, dir, y + fina); c.drawRoundRect(r, fina, fina, p)
        val x = esq + (dir - esq) * pos.x.coerceIn(0f, 1f); p.color = Tom.DESTAQUE; r.set(esq, y - fina, max(x, esq + 2 * fina), y + fina); c.drawRoundRect(r, fina, fina, p)
        p.color = Tom.TINTA; val k = 10f.dp + 2f.dp * grossa.x; c.drawCircle(x.coerceIn(esq + fina, dir - fina), y, k, p)
    }
}
fun regua(c: Context, nome: String, min: Float, max: Float, valor: Float, muda: (Float) -> Unit) = Regua(c, nome, min, max, valor, muda)

/** CountUp dentro de um anel: o número sobe até o valor e o arco acompanha. */
@SuppressLint("ViewConstructor")
class Medidor(c: Context, private val rotulo: String, private val sufixo: String, private val alerta: Int) : View(c) {
    private val m = Mola(0f, 60f, 15f); private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 5f.dp }; private val r = RectF()
    private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", 0) }
    var nota = rotulo; set(x) { field = x; invalidate() }
    private val relogio = Relogio(this) { m.anda(it) }
    fun por(v: Int) { m.alvo = v.toFloat(); contentDescription = "$nota $v$sufixo"; if (animado()) relogio.acorda() else { m.x = m.alvo; invalidate() } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (m.x != m.alvo) relogio.acorda() }
    override fun onDraw(c: Canvas) {
        val d = min(width - 12f.dp, 64f.dp); val cx = width / 2f; r.set(cx - d / 2, 4f.dp, cx + d / 2, 4f.dp + d); p.color = Tom.TRILHO; c.drawArc(r, 135f, 270f, false, p)
        val v = m.x.coerceIn(0f, 100f); val ruim = if (alerta < 0) m.alvo <= -alerta else m.alvo >= alerta; p.color = if (ruim) Tom.VERMELHO else Tom.DESTAQUE; if (v > .5f) c.drawArc(r, 135f, 2.7f * v, false, p)
        val s = resources.displayMetrics.scaledDensity; t.color = Tom.TINTA; t.textSize = 17f * s; c.drawText("${m.x.roundToInt()}$sufixo", cx, r.centerY() + 6f.dp, t); t.color = Tom.APAGADO; t.textSize = 11.5f * s; c.drawText(nota, cx, r.bottom + 12f.dp, t)
    }
}

/** StarBorder: uma luz corre pela borda ao aparecer, dá duas voltas e descansa. */
@SuppressLint("ViewConstructor")
class Estrela(c: Context, s: String) : Placa(c, s) {
    private var t = 0f; private val m = Matrix(); private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f.dp }; private val r = RectF()
    private val relogio = Relogio(this) { t += it / 3.4f; t < 1 }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); t = if (animado()) 0f else 1f; relogio.acorda() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); p.shader = SweepGradient(w / 2f, h / 2f, intArrayOf(0, 0, -1, 0, 0), floatArrayOf(0f, .36f, .5f, .64f, 1f)) }
    override fun onDraw(c: Canvas) {
        super.onDraw(c); if (t <= 0 || t >= 1) return
        m.setRotate(t * 720, width / 2f, height / 2f); p.shader?.setLocalMatrix(m); p.alpha = (255 * min(1f, (1 - t) * 4)).toInt(); r.set(2f.dp, 2f.dp, width - 2f.dp, height - 2f.dp); c.drawRoundRect(r, 16f.dp, 16f.dp, p)
    }
}

/** AnimatedList: os itens entram em sequência, de baixo para cima. */
fun entra(g: ViewGroup, desde: Int = 0) {
    if (!animado()) return
    for (i in desde until g.childCount) { val v = g.getChildAt(i); val k = i - desde; if (k > 11) break
        v.alpha = 0f; v.translationY = 22f.dp; v.scaleX = .96f; v.scaleY = .96f; v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(k * 32L).setDuration(300).setInterpolator(SAIDA).withLayer().start() }
}
