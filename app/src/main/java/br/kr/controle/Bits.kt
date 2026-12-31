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

