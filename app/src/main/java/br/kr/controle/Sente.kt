package br.kr.controle

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.*

/**
 * Som e vibração de cada gesto. Os sons são do pacote Interface Sounds, da Kenney (CC0): ver LICENCA-SONS.md.
 * Tudo sai de uma linha própria, para o toque nunca esperar o alto-falante ou o motor.
 */
object Sente {
    var som = true; var vibra = true
    private lateinit var fila: Handler; private var pool: SoundPool? = null; private var motor: Vibrator? = null; private var fino = false
    private val ids = HashMap<Int, Int>(); private val ultimo = LongArray(2)
    private val toque = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    fun prepara(c: Context, aj: Ajustes) {
        som = aj.som; vibra = aj.vibra
        if (::fila.isInitialized) return
        val app = c.applicationContext
        fila = Handler(HandlerThread("sente", Process.THREAD_PRIORITY_URGENT_AUDIO).apply { start() }.looper)
        fila.post {
            motor = app.getSystemService(VibratorManager::class.java).defaultVibrator.takeIf { it.hasVibrator() }
            fino = motor?.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK, VibrationEffect.Composition.PRIMITIVE_CLICK) == true
            // Som de interface: fica quieto quando o celular está no silencioso.
            pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also { p ->
                for (r in intArrayOf(R.raw.som_passo, R.raw.som_tecla, R.raw.som_clique, R.raw.som_confirma, R.raw.som_cancela, R.raw.som_liga, R.raw.som_desliga, R.raw.som_escolhe, R.raw.som_abre, R.raw.som_fecha, R.raw.som_conectou, R.raw.som_falhou, R.raw.som_varre)) ids[r] = p.load(app, r, 1)
            }
        }
    }
    /** [espera]: intervalo mínimo em ms, para uma rolagem rápida não virar zumbido. */
    private fun solta(r: Int, volume: Float, efeito: Int, forca: Float, espera: Long = 0) {
        if (!::fila.isInitialized || (!som && !vibra)) return
        val t = SystemClock.uptimeMillis()
        val toca = som && t - ultimo[0] >= espera; val treme = vibra && t - ultimo[1] >= espera * 2
        if (toca) ultimo[0] = t; if (treme) ultimo[1] = t
        if (toca || treme) fila.post {
            // Um fio de variação no tom: repetido igual, cansa.
            if (toca) ids[r]?.let { pool?.play(it, volume, volume, 1, 0, .96f + Math.random().toFloat() * .08f) }
            if (treme) motor?.vibrate(if (fino) VibrationEffect.startComposition().addPrimitive(if (efeito == VibrationEffect.EFFECT_TICK) VibrationEffect.Composition.PRIMITIVE_TICK else VibrationEffect.Composition.PRIMITIVE_CLICK, forca).compose() else VibrationEffect.createPredefined(efeito), toque)
        }
    }
    private const val LEVE = VibrationEffect.EFFECT_TICK; private const val CLIQUE = VibrationEffect.EFFECT_CLICK; private const val FORTE = VibrationEffect.EFFECT_HEAVY_CLICK
    fun passo() = solta(R.raw.som_passo, .55f, LEVE, .6f, 16)          // tick_001
    fun tecla() = solta(R.raw.som_tecla, .7f, CLIQUE, .5f)             // click_002
    fun repete() = solta(R.raw.som_tecla, .35f, LEVE, .4f, 40)
    fun clique() = solta(R.raw.som_clique, .7f, CLIQUE, .7f)           // click_003
    fun confirma() = solta(R.raw.som_confirma, .8f, FORTE, 1f)         // select_002
    fun cancela() = solta(R.raw.som_cancela, .6f, CLIQUE, .8f)         // back_002
    fun chave(x: Boolean) = solta(if (x) R.raw.som_liga else R.raw.som_desliga, .5f, CLIQUE, .8f) // toggle_001 e 002
    fun escolhe() = solta(R.raw.som_escolhe, .6f, CLIQUE, .7f)         // select_001
    fun abre() = solta(R.raw.som_abre, .8f, LEVE, .5f)                 // open_001
    fun fecha() = solta(R.raw.som_fecha, .8f, LEVE, .3f)               // close_001
    fun conectou() = solta(R.raw.som_conectou, .45f, CLIQUE, 1f)       // confirmation_001
    fun falhou() = solta(R.raw.som_falhou, .5f, FORTE, 1f)             // error_004
    fun varre() = solta(R.raw.som_varre, .6f, FORTE, .9f)              // drop_002
}
