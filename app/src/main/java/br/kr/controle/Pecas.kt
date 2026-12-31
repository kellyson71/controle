package br.kr.controle

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.*
import com.google.android.material.button.*
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.*
import com.google.android.material.textfield.*

// As peças vêm prontas do Material 3 Expressive (biblioteca do Google). Aqui só entram cor, som e o jeito de tecla.
private fun lista(c: Int) = ColorStateList.valueOf(c)
private val LIGADO = intArrayOf(android.R.attr.state_checked)
private fun duas(sim: Int, nao: Int) = ColorStateList(arrayOf(LIGADO, intArrayOf()), intArrayOf(sim, nao))

/** Tecla: muda de forma ao apertar e, dentro de um [Grupo], empurra as vizinhas. */
@SuppressLint("ClickableViewAccessibility")
open class Placa(c: Context, s: String) : MaterialButton(c, null, R.attr.teclaStyle) {
    var aceso = false; set(x) { field = x; isChecked = x; pinta() }
    var cor = Tom.PLACA; set(x) { field = x; pinta() }
    var tinta = 0; set(x) { field = x; pinta() }
    /** Avisa quando o dedo desce e quando sobe. */
    var aoApertar: ((Boolean) -> Unit)? = null
    /** Dispara ao descer e repete enquanto segura, como num teclado. */
    var repete: (() -> Unit)? = null
    var som: () -> Unit = Sente::tecla
    private var preso = false; private var tinge = false
    private val denovo = object : Runnable { override fun run() { repete?.invoke(); Sente.repete(); postDelayed(this, 55) } }
    init { text = s; isAllCaps = false; isSingleLine = true; isCheckable = true; isToggleCheckedStateOnClick = false; insetTop = 0; insetBottom = 0; minWidth = 0; minimumWidth = 46.dp; minHeight = 0; minimumHeight = 48.dp; textSize = 14f; setPadding(10.dp, 0, 10.dp, 0); gravity = Gravity.CENTER; pinta() }
    private fun pinta() {
        val face = if (aceso) Tom.DESTAQUE else cor; val t = if (Color.luminance(face) > .3f) Tom.ESCURO else if (tinta != 0) tinta else Tom.TINTA
        backgroundTintList = lista(face); setTextColor(t); rippleColor = lista((t and 0xFFFFFF) or 0x33000000); if (tinge) iconTint = lista(t)
    }
    /** Ícones do Lucide seguem a cor do texto; logos ficam com as próprias cores. */
    fun icone(r: Int, lado: Int = 22): Placa {
        tinge = resources.getResourceEntryName(r).startsWith("ic_"); iconTint = null; iconGravity = if (text.isEmpty()) ICON_GRAVITY_TEXT_START else ICON_GRAVITY_TEXT_TOP; icon = context.getDrawable(r)!!.mutate(); iconSize = lado.dp
        if (text.isEmpty()) { iconPadding = 0; minimumWidth = 0; setPadding(0, 0, 0, 0) }
        else { iconPadding = 3.dp; isSingleLine = false; maxLines = 2; textSize = 11.5f; setPadding(2.dp, 0, 2.dp, 0) }
        pinta(); return this
    }
    override fun setPressed(x: Boolean) { if (x && !isPressed) som(); super.setPressed(x) }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { preso = true; aoApertar?.invoke(true); repete?.let { it(); postDelayed(denovo, 380) } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> larga()
        }
        return super.onTouchEvent(e)
    }
    private fun larga() { if (!preso) return; preso = false; removeCallbacks(denovo); aoApertar?.invoke(false) }
    override fun onDetachedFromWindow() { larga(); super.onDetachedFromWindow() }
}
fun principal(c: Context, s: String, fn: () -> Unit) = Placa(c, s).apply { cor = Tom.AMARELO; som = Sente::confirma; textSize = 16f; minimumHeight = 56.dp; setPadding(28.dp, 0, 28.dp, 0); setOnClickListener { fn() } }

/** Fileira em que a tecla apertada cresce e as do lado cedem. */
class Grupo(c: Context) : MaterialButtonGroup(c) { init { spacing = 6.dp; isBaselineAligned = false } }
/** Quatro colunas iguais: aqui a biblioteca alargaria as de nome comprido. */
fun grade(c: Context, itens: List<View>) = LinearLayout(c).apply {
    orientation = LinearLayout.VERTICAL
    itens.chunked(4).forEach { l -> addView(LinearLayout(c).apply { isBaselineAligned = false
        repeat(4) { i -> addView(l.getOrNull(i) ?: View(c), LinearLayout.LayoutParams(0, 72.dp, 1f).apply { if (i > 0) marginStart = 6.dp }) }
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 6.dp }) }
}
/** Fileira que rola para o lado. */
class Tira(c: Context) : HorizontalScrollView(c) { val fila = Grupo(c); init { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(8.dp, 6.dp, 8.dp, 0); addView(fila) } }

/** Escolha única em botões ligados. */
class Segmentos(c: Context, itens: List<String>, atual: Int, icones: List<Int> = emptyList(), soIcone: Boolean = false, muda: (Int) -> Unit) : MaterialButtonToggleGroup(c) {
    private val botoes = itens.mapIndexed { i, s -> MaterialButton(c, null, R.attr.segmentoStyle).apply { id = View.generateViewId(); text = if (soIcone) "" else s; contentDescription = s; isCheckable = true; isSingleLine = true; insetTop = 0; insetBottom = 0; minWidth = 0; minimumWidth = 0; textSize = 14f; setPadding(8.dp, 0, 8.dp, 0)
        icones.getOrNull(i)?.let { icon = c.getDrawable(it)!!.mutate(); iconSize = 18.dp; iconPadding = if (soIcone) 0 else 6.dp; if (soIcone) iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START } } }
    init {
        if (soIcone) botoes.forEach { it.minimumHeight = 0; it.minHeight = 0 }; isSingleSelection = true; isSelectionRequired = true; spacing = 3.dp; pinta()
        botoes.forEach { addView(it, LinearLayout.LayoutParams(-2, if (soIcone) 40.dp else 48.dp, 1f)) }; check(botoes[atual].id)
        addOnButtonCheckedListener { _, id, sim -> if (sim) { Sente.escolhe(); muda(botoes.indexOfFirst { it.id == id }); pinta() } }
    }
    private fun pinta() = botoes.forEach { it.backgroundTintList = duas(Tom.DESTAQUE, Tom.TRILHO); val t = duas(Tom.ESCURO, Tom.APAGADO); it.setTextColor(t); it.iconTint = t }
}

/** Chave liga e desliga. Com ícone, ele vai dentro do botão. */
@SuppressLint("ViewConstructor")
class Chave(c: Context, rotulo: String, ligado: Boolean, icone: Int = 0, private val muda: (Boolean) -> Unit) : MaterialSwitch(c) {
    private var calada = false
    init {
        isChecked = ligado; minimumHeight = 48.dp; textSize = 15f; setTextColor(Tom.TINTA); contentDescription = rotulo; pinta()
        if (icone != 0) thumbIconDrawable = c.getDrawable(icone)!!.mutate() else text = rotulo
        setOnCheckedChangeListener { _, x -> if (!calada) { Sente.chave(x); muda(x) } }
    }
    private fun pinta() { trackTintList = duas(Tom.DESTAQUE, Tom.TRILHO); thumbTintList = duas(Tom.ESCURO, Tom.APAGADO); thumbIconTintList = duas(Tom.DESTAQUE, Tom.TRILHO); trackDecorationTintList = duas(Tom.DESTAQUE, Tom.LINHA) }
    fun por(x: Boolean) { calada = true; isChecked = x; calada = false; pinta() }
}

/** Régua com um "tec" a cada marca. */
fun regua(c: Context, nome: String, min: Float, max: Float, valor: Float, muda: (Float) -> Unit) = Slider(c).apply {
    contentDescription = nome; valueFrom = min; valueTo = max; value = valor.coerceIn(min, max); labelBehavior = LabelFormatter.LABEL_GONE
    trackActiveTintList = lista(Tom.DESTAQUE); trackInactiveTintList = lista(Tom.TRILHO); thumbTintList = lista(Tom.TINTA)
    fun marca(v: Float): Int { return ((v - min) / (max - min) * 16).toInt() }
    var antes = marca(value)
    addOnChangeListener { _, v, dedo -> if (dedo) { val m = marca(v); if (m != antes) { antes = m; Sente.passo() }; muda(v) } }
}

@SuppressLint("ViewConstructor")
class Campo(c: Context, dica: String, valor: String, tipo: Int = InputType.TYPE_CLASS_TEXT) : TextInputLayout(c) {
    private val dentro = TextInputEditText(context).apply { inputType = tipo; setText(valor); textSize = 16f; setTextColor(Tom.TINTA); isSingleLine = true }
    val texto get() = dentro.text.toString()
    fun limpa() { dentro.setText("") }
    init { hint = dica; addView(dentro, LinearLayout.LayoutParams(-1, -2)); if (tipo and InputType.TYPE_TEXT_VARIATION_PASSWORD != 0) endIconMode = END_ICON_PASSWORD_TOGGLE }
}

/** Folha que sobe de baixo e fecha arrastando. */
class Folha(c: Context, titulo: String, vararg itens: View) : BottomSheetDialog(c) {
    init {
        val coluna = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(16.dp, 0, 16.dp, 16.dp)
            addView(BottomSheetDragHandleView(c)); addView(TextView(c).apply { text = titulo; textSize = 22f; setTextColor(Tom.TINTA); typeface = Typeface.create("sans-serif-medium", 0); setPadding(4.dp, 0, 0, 6.dp) })
            itens.forEach { addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8.dp }) } }
        setContentView(NestedScrollView(c).apply { addView(coluna)
            // O teclado empurra o conteúdo; a barra de navegação a biblioteca já desconta.
            setOnApplyWindowInsetsListener { v, i -> v.setPadding(0, 0, 0, (i.getInsets(WindowInsets.Type.ime()).bottom - i.getInsets(WindowInsets.Type.navigationBars()).bottom).coerceAtLeast(0)); i } })
        @Suppress("DEPRECATION") window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        behavior.skipCollapsed = true; behavior.state = BottomSheetBehavior.STATE_EXPANDED
        setOnShowListener { Sente.abre() }; setOnDismissListener { Sente.fecha() }
    }
    fun fechar() { currentFocus?.let { context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }; dismiss() }
}

/** Direcional: a posição do dedo escolhe a seta, deslizar troca e segurar repete. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Setas(c: Context, private val vai: (Int) -> Unit) : Placa(c, "") {
    private val traco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f.dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val ponta = Path().apply { moveTo(-5f.dp, 3f.dp); lineTo(0f, -2.5f.dp); lineTo(5f.dp, 3f.dp) }
    private var dir = -1
    private val denovo = object : Runnable { override fun run() { if (dir >= 0) { vai(dir); Sente.repete(); postDelayed(this, 70) } } }
    init { contentDescription = "Setas"; isSingleLine = false; som = {} }
    /** 0 esquerda, 1 cima, 2 direita, 3 baixo: a ordem das teclas do teclado. */
    private fun qual(x: Float, y: Float): Int { val a = (x - width / 2f) / width; val b = (y - height / 2f) / height * .8f; return if (Math.abs(a) > Math.abs(b)) (if (a < 0) 0 else 2) else if (b < 0) 1 else 3 }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> { isPressed = true; val q = qual(e.x, e.y); if (q != dir) { dir = q; removeCallbacks(denovo); vai(q); Sente.tecla(); postDelayed(denovo, 380); invalidate() } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { isPressed = false; dir = -1; removeCallbacks(denovo); invalidate() }
        }
        return true
    }
    override fun onDetachedFromWindow() { dir = -1; removeCallbacks(denovo); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        super.onDraw(c); val w = width.toFloat(); val y = height / 2f
        for (k in 0..3) {
            c.save(); when (k) { 0 -> { c.translate(18f.dp, y); c.rotate(-90f) } 1 -> c.translate(w / 2, y - 12f.dp); 2 -> { c.translate(w - 18f.dp, y); c.rotate(90f) } else -> { c.translate(w / 2, y + 12f.dp); c.rotate(180f) } }
            traco.color = if (k == dir) Tom.AMARELO else Tom.TINTA; c.drawPath(ponta, traco); c.restore()
        }
    }
}
