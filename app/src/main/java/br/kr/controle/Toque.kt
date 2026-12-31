package br.kr.controle

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import kotlin.math.abs
import kotlin.math.hypot

/** Área de toque: touchpad puro ou a tela do computador com o mesmo touchpad por cima. Também recebe o teclado. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Toque(c: Context, private val aj: Ajustes, private val rfb: () -> Rfb?, private val digita: (String) -> Unit, private val tecla: (Int) -> Unit, private val varrer: (Int) -> Unit, private val mudouTela: (corte: Int, cheia: Boolean, fim: Boolean) -> Unit, private val moveu: (Matrix) -> Unit, private val rolo: () -> Rolo) : View(c), Tela {
    private val d = resources.displayMetrics.density
    private val trava = Any()
    private var bmp: Bitmap? = null
    private var larg = 0; private var alt = 0
    private var px = -1f; private var py = -1f          // cursor, em pontos do computador
    private var zoom = 1f; private var ox = 0f; private var oy = 0f
    private val tinta = Paint(Paint.FILTER_BITMAP_FLAG)
    private val grade = DotGrid(this); private val faisca = ClickSpark(this); private var dica = 1f
    private val pTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tom.APAGADO; textSize = 14 * resources.displayMetrics.scaledDensity; textAlign = Paint.Align.CENTER }
    private val pFundo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tom.POCO }
    private val pCursor = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tom.DESTAQUE; style = Paint.Style.STROKE; strokeWidth = 2 * d }
    var tela = false; set(v) { field = v; if (!v) { video = false; synchronized(trava) { bmp = null } }; dividir(); invalidate() }
    /** Há vídeo na camada de baixo: aqui só entram o cursor e o touchpad. */
    var video = false; set(v) { field = v; if (v) synchronized(trava) { bmp = null }; ajustar(); invalidate() }
    /** Alturas cobertas pelos controles, em pé. */
    private var topo = 0; private var fundo = 0
    fun margens(t: Int, f: Int) { if (t != topo || f != fundo) { topo = t; fundo = f; dividir() } }
    private val mat = Matrix()
    private var fixos = 0
    /** Botão de verdade segurado fora do touchpad: dá para arrastar com o outro dedo. */
    fun segura(b: Int, sim: Boolean) { fixos = if (sim) fixos or b else fixos and b.inv(); envia() }
    fun soltarTudo() { fixos = 0; botoes = 0 }
    /** Um clique de rodinha: só quando a ponte não está no ar. */
    fun degrau(vertical: Boolean, mais: Boolean) = clica(if (vertical) (if (mais) 16 else 8) else if (mais) 64 else 32)
    private var rastro: VelocityTracker? = null; private var estalo = 0f
    fun doMeio() = clique(2)
    fun cores() { grade.cores(); pCursor.color = Tom.DESTAQUE; invalidate() }
    /** Em pé, a imagem fica em cima e o touchpad embaixo; deitado, um por cima do outro. */
    private var corte = 0
    /** A imagem tomou o espaço do touchpad: agora se toca nela. */
    var cheia = false; private set
    private val empe get() = height > width * 1.05f
    private val chao get() = height - if (empe) fundo else 0
    private fun dividir() { grade.tamanho(width, (height - topo).coerceAtLeast(1)); ajustar(); if (tela) seguir(); avisa(true) }
    private var dito = -1
    private fun avisa(fim: Boolean) { if (fim || corte != dito) { dito = corte; mudouTela(corte, cheia, fim) } }
    val ampliado get() = zoom > 1.3f
    fun lupa() { if (ampliado) leva(1f, larg / 2f, alt / 2f) else leva(if (empe && larg > 0) ((height - topo) / (alt * base())).coerceIn(2f, 4f) else 2.5f, px, py) }
    /** Aproxima numa parte da tela, dada em frações dela. */
    fun aproxima(x: Float, y: Float, w: Float, h: Float) {
        if (!tela || larg == 0 || w <= 0 || h <= 0) return
        val b = base(); leva(minOf(width / (w * larg * b), (chao - topo) / (h * alt * b)).coerceIn(1f, 4f), (x + w / 2) * larg, (y + h / 2) * alt)
    }
    private var viagem: android.animation.ValueAnimator? = null
    private fun leva(z: Float, cx: Float, cy: Float) {
        viagem?.cancel(); val z0 = zoom; val e0 = base() * zoom; val x0 = (width / 2f - ox) / e0; val y0 = ((topo + chao) / 2f - oy) / e0
        viagem = android.animation.ValueAnimator.ofFloat(0f, 1f).apply { duration = 260; interpolator = SAIDA
            addUpdateListener { val t = it.animatedValue as Float; zoom = z0 + (z - z0) * t; val e = base() * zoom; ox = width / 2f - (x0 + (cx - x0) * t) * e; oy = (topo + chao) / 2f - (y0 + (cy - y0) * t) * e; ajustar(); invalidate(); if (t == 1f) avisa(true) }; start() }
    }

    init { isFocusable = true; isFocusableInTouchMode = true; keepScreenOn = true }

    // ---- imagem
    override fun tamanho(w: Int, h: Int) { synchronized(trava) { larg = w; alt = h; bmp = null }; post { if (w == 0) { px = -1f; py = -1f } else if (px < 0 || px >= w || py >= h) { px = w / 2f; py = h / 2f }; ajustar(); invalidate() } }
    private fun folha(): Bitmap? { if (!tela || larg == 0) return null; return bmp ?: Bitmap.createBitmap(larg, alt, Bitmap.Config.RGB_565).also { bmp = it } }
    override fun pinta(px: IntArray, x: Int, y: Int, w: Int, h: Int) = synchronized(trava) { val b = folha(); if (b != null && w > 0 && h > 0 && x + w <= b.width && y + h <= b.height) b.setPixels(px, 0, w, x, y, w, h) }
    override fun copia(sx: Int, sy: Int, x: Int, y: Int, w: Int, h: Int) = synchronized(trava) {
        val b = folha(); if (b != null && w > 0 && h > 0 && maxOf(sx, x) + w <= b.width && maxOf(sy, y) + h <= b.height) { val t = IntArray(w * h); b.getPixels(t, 0, w, sx, sy, w, h); b.setPixels(t, 0, w, x, y, w, h) }
    }
    override fun pronto() { if (tela) postInvalidateOnAnimation() }
    private fun base() = if (larg == 0 || width == 0) 1f else if (empe) minOf(width / larg.toFloat(), height * .5f / alt) else minOf(width / larg.toFloat(), height / alt.toFloat())
    private fun ajustar() {
        val e = base() * zoom; val w = larg * e; val h = alt * e
        ox = if (w <= width) (width - w) / 2 else ox.coerceIn(width - w, 0f)
        if (!empe) { oy = if (h <= height) (height - h) / 2 else oy.coerceIn(height - h, 0f); cheia = tela; corte = 0 }
        else if (!tela) { corte = topo; cheia = false }
        else {
            // A imagem cresce para baixo; quando o touchpad ficaria pequeno demais, ela passa por trás dos botões.
            cheia = larg > 0 && topo + h > chao - 96 * d; oy = if (topo + h <= chao) topo.toFloat() else oy.coerceIn(chao - h, topo.toFloat())
            corte = if (cheia) height else topo + (if (larg > 0) h else width * .5625f).toInt()
        }
        if (tela && larg > 0 && width > 0) { mat.setScale(w / width, h / height); mat.postTranslate(ox, oy); moveu(mat) }
        avisa(false)
    }
    private fun seguir() {
        val e = base() * zoom; val de = if (empe) topo else 0; val ate = if (cheia) chao else corte; val m = if (ampliado) minOf(width, ate - de) * .3f else 48 * d
        val sx = ox + px * e; val sy = oy + py * e
        if (sx < m) ox += m - sx else if (sx > width - m) ox -= sx - (width - m)
        if (sy < de + m) oy += de + m - sy else if (sy > ate - m) oy -= sy - (ate - m)
        ajustar()
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = dividir()
    override fun onDraw(c: Canvas) {
        if (tela) {
            val e = base() * zoom
            c.save()
            if (!video) synchronized(trava) { bmp?.let { c.save(); c.translate(ox, oy); c.scale(e, e); c.drawBitmap(it, 0f, 0f, tinta); c.restore() } }
            c.drawCircle(ox + px * e, oy + py * e, 7 * d, pCursor); c.restore()
        }
        if (noPe()) {
            c.save(); c.clipRect(0, corte, width, height); c.translate(0f, corte.toFloat()); grade.desenha(c); c.restore()
            if (dica > 0) { pTexto.alpha = (dica * 255).toInt(); val x = width / 2f - 22 * d; val y = (corte + chao) / 2f
                pFundo.alpha = pTexto.alpha; val l = pTexto.measureText("Arraste para mover, toque para clicar") / 2 + 12 * d; c.drawRoundRect(x - l, y - 40 * d, x + l, y + 42 * d, 14 * d, 14 * d, pFundo)
                c.drawText("Arraste para mover, toque para clicar", x, y - 16 * d, pTexto); c.drawText("Dois dedos rolam a página", x, y + 6 * d, pTexto); c.drawText("Três dedos trocam de área", x, y + 28 * d, pTexto) }
        }
        faisca.desenha(c)
    }

    // ---- mouse
    private var botoes = 0; private var marcado = false
    private fun envia() { if (larg > 0) rfb()?.ponteiro(px.toInt(), py.toInt(), botoes or fixos) }
    private val direto = Runnable { marcado = false; envia(); invalidate() }
    private val quadro = Runnable { marcado = false; envia(); if (tela) { seguir(); invalidate() } }
    private fun noPe() = !tela || !cheia
    private fun noPad() = noPe() && (!tela || uy > corte)
    /** O dedo desceu em cima da imagem: o toque vale onde ele está. */
    private var naTela = false
    private fun poe(x: Float, y: Float) { val e = base() * zoom; px = ((x - ox) / e).coerceIn(0f, maxOf(0f, larg - 1f)); py = ((y - oy) / e).coerceIn(0f, maxOf(0f, alt - 1f)) }
    private fun clique(b: Int) { faisca.solta(if (tela) ox + px * base() * zoom else ux, if (tela) oy + py * base() * zoom else uy); if (noPad()) grade.onda(ux, uy - corte); Sente.clique(); envia(); botoes = botoes or b; envia(); botoes = botoes and b.inv(); envia() }
    private var ux = 0f; private var uy = 0f; private var andou = 0f; private var maxDedos = 0; private var inicio = 0L; private var toqueAntes = 0L; private var arrasta = false
    private var rx = 0f; private var ry = 0f; private var abre = 0f; private var abre0 = 0f; private var gesto = 0
    private fun meio(e: MotionEvent, sem: Int = -1): FloatArray { var x = 0f; var y = 0f; var n = 0; for (i in 0 until e.pointerCount) if (i != sem) { x += e.getX(i); y += e.getY(i); n++ }; return floatArrayOf(x / n, y / n) }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { rastro?.recycle(); rastro = VelocityTracker.obtain() }; rastro?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                viagem?.cancel(); ux = e.x; uy = e.y; andou = 0f; maxDedos = 1; naTela = tela && larg > 0 && !noPad(); inicio = e.eventTime; gesto = 0; rolo().segura()
                arrasta = e.eventTime - toqueAntes < 260
                if (dica == 1f) android.animation.ValueAnimator.ofFloat(1f, 0f).apply { duration = 500; addUpdateListener { dica = it.animatedValue as Float; invalidate() } }.start()
                if (noPad()) grade.dedo(ux, uy - corte, 0f, 0f)
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                val m = meio(e, if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1)
                ux = m[0]; uy = m[1]; maxDedos = maxOf(maxDedos, e.pointerCount); rx = 0f; ry = 0f
                if (gesto == 1 && e.actionMasked == MotionEvent.ACTION_POINTER_UP && e.pointerCount == 2) embala(e)
                if (e.actionMasked == MotionEvent.ACTION_POINTER_DOWN && e.pointerCount == 2) { abre0 = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); abre = abre0 }
            }
            MotionEvent.ACTION_MOVE -> {
                val m = meio(e); val dx = m[0] - ux; val dy = m[1] - uy
                ux = m[0]; uy = m[1]; andou += hypot(dx, dy)
                if (e.pointerCount == 3 && gesto != 3) { rx += dx; ry += dy; if (maxOf(abs(rx), abs(ry)) > 46 * d) { gesto = 3; Sente.varre(); varrer(if (abs(rx) > abs(ry)) (if (rx < 0) 0 else 2) else if (ry < 0) 1 else 3) } }
                if (noPad()) grade.dedo(ux, uy - corte, dx, dy) else grade.dentro = false
                if (e.pointerCount == 1 && maxDedos == 1) {
                    if (andou > 6 * d) {
                        if (naTela && (ampliado || arrasta)) {
                            // Ampliado, um dedo passeia pela imagem; tocar e arrastar seleciona.
                            if (arrasta) { if (botoes == 0) { envia(); botoes = 1; envia() }; poe(ux, uy); if (!marcado) { marcado = true; postOnAnimation(direto) } }
                            else { ox += dx; oy += dy; ajustar(); invalidate() }
                            return true
                        }
                        if (arrasta && botoes == 0) { botoes = 1; envia() }
                        // Movimento lento é preciso; rápido atravessa a tela.
                        val v = hypot(dx, dy) / d
                        val g = aj.rapidez * (0.7f + minOf(v / 9f, 2.2f)) * (if (tela) 1f / (base() * zoom) * .6f else maxOf(1f, larg / 1920f) / d * 1.6f)
                        px = (px + dx * g).coerceIn(0f, maxOf(0f, larg - 1f)); py = (py + dy * g).coerceIn(0f, maxOf(0f, alt - 1f))
                        if (!marcado) { marcado = true; postOnAnimation(quadro) }
                    }
                } else if (e.pointerCount == 2) {
                    val a = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
                    if (gesto == 0) { if (tela && abs(a - abre0) > 28 * d) gesto = 2 else if (andou > 12 * d) gesto = 1 }
                    if (gesto == 2 && abre > 0) {
                        val z = (zoom * a / abre).coerceIn(1f, 6f); val k = z / zoom
                        ox = m[0] - (m[0] - ox) * k + dx; oy = m[1] - (m[1] - oy) * k + dy; zoom = z; ajustar(); invalidate()
                    } else if (gesto == 1) {
                        // O conteúdo acompanha o dedo; só o eixo principal, até o outro ficar claro.
                        rx += dx; ry += dy; val sx = abs(rx) > abs(ry) * .5f; val sy = abs(ry) > abs(rx) * .5f
                        rolo().anda(if (sx) -dx / d else 0f, if (sy) -dy / d else 0f)
                        estalo += hypot(dx, dy); if (estalo > 40 * d) { estalo = 0f; Sente.passo() }
                    }
                    abre = a
                }
            }
            MotionEvent.ACTION_UP -> {
                if (grade.dentro) grade.dedo(ux, uy - corte, 0f, 0f); grade.dentro = false
                val curto = e.eventTime - inicio < 260; if (gesto == 2 || (naTela && andou > 6 * d)) avisa(true)
                if (naTela && botoes == 0 && maxDedos <= 2 && andou < 10 * d * maxDedos) poe(ux, uy)
                if (botoes != 0) { botoes = 0; envia() } else if (andou < 10 * d * maxDedos) {
                    when {
                        maxDedos == 1 && curto -> { clique(1); toqueAntes = e.eventTime }
                        maxDedos == 1 && e.eventTime - inicio > 450 -> clique(4)
                        maxDedos == 2 && e.eventTime - inicio < 400 -> clique(4)
                        maxDedos == 3 -> clique(2)
                    }
                }
                if (maxDedos != 1 || !curto) toqueAntes = 0
            }
            MotionEvent.ACTION_CANCEL -> { grade.dentro = false; botoes = 0; envia(); if (gesto == 1) rolo().solta(0f, 0f) }
        }
        return true
    }
    private fun embala(e: MotionEvent) {
        val r = rastro ?: return; r.computeCurrentVelocity(1000); var x = 0f; var y = 0f
        for (i in 0 until e.pointerCount) { x += r.getXVelocity(e.getPointerId(i)); y += r.getYVelocity(e.getPointerId(i)) }
        gesto = 4; rolo().solta(-x / e.pointerCount / d, -y / e.pointerCount / d)
    }
    private fun clica(b: Int) { rfb()?.ponteiro(px.toInt(), py.toInt(), b or fixos); rfb()?.ponteiro(px.toInt(), py.toInt(), fixos) }

    // ---- teclado
    fun teclado(abrir: Boolean) { val m = context.getSystemService(InputMethodManager::class.java); if (abrir) { requestFocus(); m.showSoftInput(this, 0) } else m.hideSoftInputFromWindow(windowToken, 0) }
    override fun onCheckIsTextEditor() = true
    override fun onCreateInputConnection(o: EditorInfo) = object : BaseInputConnection(this, false) {
        private var compondo = ""
        private fun troca(novo: String) {
            val igual = compondo.commonPrefixWith(novo)
            repeat(compondo.codePointCount(igual.length, compondo.length)) { tecla(Teclas.APAGA) }
            if (novo.length > igual.length) digita(novo.substring(igual.length))
        }
        override fun setComposingText(t: CharSequence, p: Int): Boolean { troca(t.toString()); compondo = t.toString(); return true }
        override fun commitText(t: CharSequence, p: Int): Boolean { troca(t.toString()); compondo = ""; return true }
        override fun finishComposingText(): Boolean { compondo = ""; return true }
        override fun deleteSurroundingText(a: Int, b: Int): Boolean { repeat(a) { tecla(Teclas.APAGA) }; repeat(b) { tecla(0xffff) }; return true }
        override fun performEditorAction(a: Int): Boolean { tecla(Teclas.ENTER); return true }
        override fun getTextBeforeCursor(n: Int, f: Int) = ""
        override fun getTextAfterCursor(n: Int, f: Int) = ""
    }.also {
        o.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        o.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_NONE
    }
    override fun onKeyDown(k: Int, e: KeyEvent): Boolean {
        val s = when (k) { KeyEvent.KEYCODE_DEL -> Teclas.APAGA; KeyEvent.KEYCODE_ENTER -> Teclas.ENTER; KeyEvent.KEYCODE_TAB -> Teclas.TAB; KeyEvent.KEYCODE_ESCAPE -> Teclas.ESC
            KeyEvent.KEYCODE_DPAD_LEFT -> 0xff51; KeyEvent.KEYCODE_DPAD_UP -> 0xff52; KeyEvent.KEYCODE_DPAD_RIGHT -> 0xff53; KeyEvent.KEYCODE_DPAD_DOWN -> 0xff54; else -> 0 }
        if (s != 0) { tecla(s); return true }
        val u = e.unicodeChar
        if (u > 0 && u and KeyEvent.META_SYM_ON.inv() != 0 && !e.isSystem) { digita(String(Character.toChars(u and 0x7fffffff))); return true }
        return super.onKeyDown(k, e)
    }
}
