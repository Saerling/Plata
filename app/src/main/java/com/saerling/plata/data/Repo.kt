package com.saerling.plata.data

import android.content.Context
import com.saerling.plata.detect.Categorizer
import com.saerling.plata.detect.Detected
import com.saerling.plata.detect.Draft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val name: String = "",
    val cycleDay: Int = 1,
    val budget: Long = 0,
    val autoConfirm: Boolean = false,
    val notifyDetections: Boolean = true,
    val hideAmounts: Boolean = false,
    val lock: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val anyApp: Boolean = false,
    val antLimit: Long = 20_000,
    val onboarded: Boolean = false,
)

data class Snapshot(
    val txs: List<Tx> = emptyList(),
    val cats: List<Category> = Defaults.categories,
    val rules: Map<String, String> = emptyMap(),
    val recurring: List<Recurring> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val settings: Settings = Settings(),
    val loaded: Boolean = false,
) {
    val catMap: Map<String, Category> by lazy { cats.associateBy { it.name } }
    val pending: List<Tx> by lazy { txs.filter { it.pending } }
    fun cat(name: String): Category = catMap[name] ?: Category(name, "•", 0xFFADB5BD)
}

/**
 * Única fuente de datos. Los datos de finanzas personales son pocos (miles de filas como mucho),
 * así que se mantienen en memoria y se recargan tras cada escritura: sin consultas en cada pantalla.
 */
class Repo(private val ctx: Context) {
    private val db = Db(ctx)
    private val prefs = ctx.getSharedPreferences("plata", Context.MODE_PRIVATE)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _state = MutableStateFlow(Snapshot(settings = readSettings()))
    val state: StateFlow<Snapshot> = _state
    @Volatile private var loading = false

    fun load() {
        if (_state.value.loaded || loading) return
        loading = true
        io.launch { applyRecurring(); reload() }
    }

    private fun reload() {
        _state.value = Snapshot(db.allTx(), db.categories(), db.rules(), db.recurring(), db.goals(), readSettings(), loaded = true)
        Widgets.refresh(ctx)
    }

    private fun write(block: () -> Unit) = io.launch { block(); reload() }

    // ---------- Ajustes ----------
    private fun readSettings() = Settings(
        prefs.getString("name", "") ?: "", prefs.getInt("cycleDay", 1), prefs.getLong("budget", 0),
        prefs.getBoolean("autoConfirm", false), prefs.getBoolean("notify", true), prefs.getBoolean("hide", false),
        prefs.getBoolean("lock", false), ThemeMode.entries[prefs.getInt("theme", 0)], prefs.getBoolean("anyApp", false),
        prefs.getLong("antLimit", 20_000), prefs.getBoolean("onboarded", false),
    )

    fun settings(): Settings = _state.value.settings

    fun update(f: (Settings) -> Settings) {
        val s = f(_state.value.settings)
        prefs.edit().putString("name", s.name).putInt("cycleDay", s.cycleDay).putLong("budget", s.budget)
            .putBoolean("autoConfirm", s.autoConfirm).putBoolean("notify", s.notifyDetections).putBoolean("hide", s.hideAmounts)
            .putBoolean("lock", s.lock).putInt("theme", s.theme.ordinal).putBoolean("anyApp", s.anyApp)
            .putLong("antLimit", s.antLimit).putBoolean("onboarded", s.onboarded).apply()
        _state.value = _state.value.copy(settings = s)
        Widgets.refresh(ctx)
    }

    // ---------- Movimientos ----------
    fun guessCategory(text: String, kind: Kind): String {
        val s = _state.value
        return Categorizer.guess(text, kind, s.rules, Defaults.keywords, s.cats.filter { it.kind == Kind.INCOME }.map { it.name }.toSet())
    }

    fun save(t: Tx, learn: Boolean = true) = write {
        if (learn && t.merchant.isNotBlank()) db.learn(Categorizer.key(t.merchant), t.category)
        db.upsertTx(t)
    }

    fun confirm(t: Tx) = save(t.copy(pending = false))
    fun confirmAll() = write { _state.value.pending.forEach { db.upsertTx(it.copy(pending = false)) } }
    fun delete(id: Long) = write { db.deleteTx(id) }
    fun restore(t: Tx) = write { db.upsertTx(t.copy(id = 0)) }

    fun addDrafts(drafts: List<Draft>, source: Source) = write {
        val s = _state.value
        val inc = s.cats.filter { it.kind == Kind.INCOME }.map { it.name }.toSet()
        db.insertMany(drafts.map { d ->
            Tx(amount = d.amount, kind = d.kind, category = d.category ?: Categorizer.guess(d.text, d.kind, s.rules, Defaults.keywords, inc),
                merchant = d.text.take(40), ts = d.ts, source = source)
        })
    }

    fun importAll(list: List<Tx>) = write { db.insertMany(list) }

    /** Llega desde el lector de notificaciones. Devuelve el movimiento guardado, o null si era repetido. */
    fun onDetected(d: Detected): Tx? {
        val snap = if (_state.value.loaded) _state.value else Snapshot(db.allTx(), db.categories(), db.rules(), settings = readSettings(), loaded = true)
        val now = System.currentTimeMillis()
        // La misma compra suele avisar dos veces (app del banco + SMS): se toma una sola.
        val dup = snap.txs.asSequence().takeWhile { it.ts > now - 15 * 60_000 }.any { it.amount == d.amount && it.kind == d.kind }
        if (dup) return null
        val inc = snap.cats.filter { it.kind == Kind.INCOME }.map { it.name }.toSet()
        val cat = Categorizer.guess(d.merchant.ifBlank { d.raw }, d.kind, snap.rules, Defaults.keywords, inc).let {
            if (d.kind == Kind.EXPENSE && it == "Otros" && d.amount <= snap.settings.antLimit) "Gasto hormiga" else it
        }
        val t = Tx(amount = d.amount, kind = d.kind, category = cat, merchant = d.merchant, ts = now, source = Source.NOTIF,
            account = d.bank, method = d.method, pending = !snap.settings.autoConfirm, raw = d.raw)
        val id = db.upsertTx(t)
        reload()
        return t.copy(id = id)
    }

    fun byId(id: Long): Tx? = _state.value.txs.firstOrNull { it.id == id } ?: db.allTx().firstOrNull { it.id == id }

    // ---------- Categorías, programados, metas ----------
    fun saveCategory(c: Category) = write { db.upsertCategory(c) }
    fun deleteCategory(name: String) = write { db.deleteCategory(name) }
    fun saveRecurring(r: Recurring) = write { db.upsertRecurring(r) }
    fun deleteRecurring(id: Long) = write { db.deleteRecurring(id) }
    fun saveGoal(g: Goal) = write { db.upsertGoal(g) }
    fun deleteGoal(id: Long) = write { db.deleteGoal(id) }
    fun wipe() = write { db.wipe() }

    /** Los pagos programados vencidos se registran al abrir la app: sin alarmas ni trabajos en segundo plano. */
    private fun applyRecurring() {
        val now = System.currentTimeMillis()
        for (r in db.recurring()) {
            if (!r.active) continue
            var next = r.next
            var n = 0
            while (next <= now && n < 24) {
                db.upsertTx(Tx(amount = r.amount, kind = r.kind, category = r.category, merchant = r.name, ts = next,
                    source = Source.RECURRING, pending = !r.autoAdd, recurringId = r.id))
                next = Dates.next(next, r.period); n++
            }
            if (n > 0) db.upsertRecurring(r.copy(next = next))
        }
    }

    fun refreshRecurring() = write { applyRecurring() }
}
