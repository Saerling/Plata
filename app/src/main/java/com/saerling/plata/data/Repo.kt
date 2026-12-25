package com.saerling.plata.data

import android.content.Context
import com.saerling.plata.detect.Categorizer
import com.saerling.plata.detect.Detected
import com.saerling.plata.detect.Draft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ThemeMode { SYSTEM, LIGHT, DARK, NORD }

/** Qué hace deslizar un movimiento hacia cada lado. */
enum class SwipeAct(val label: String) { NONE("Nada"), REPEAT("Repetir hoy"), EDIT("Editar"), DELETE("Borrar, con deshacer") }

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
    /** Meta del fondo de emergencia; 0 = sugerida (3 meses de gastos). */
    val fundTarget: Long = 0,
    /** Porcentaje de cada ingreso que se aparta solo al fondo. */
    val fundPct: Int = 0,
    /** Buscar versiones nuevas de Plata al abrir (como mucho cada 12 h). */
    val autoUpdate: Boolean = true,
    /** Pasaje (TransMilenio/SITP 2026: $3.550), viajes por día y días con transporte a la semana. */
    val fare: Long = 3_550,
    val trips: Int = 2,
    val transportDays: Int = 5,
    /** Porcentaje de lo que queda que se guarda para imprevistos. */
    val bufferPct: Int = 8,
    /** Precios del mercado corregidos por el usuario: id del producto → precio. */
    val prices: Map<String, Long> = emptyMap(),
    /** Cómo come: qué compra afuera y a qué precio. */
    val breakfastOut: Boolean = false, val lunchOut: Boolean = true, val dinnerOut: Boolean = false,
    val breakfastPrice: Long = 8_000, val lunchPrice: Long = 14_000, val dinnerPrice: Long = 14_000, val snack: Long = 3_000,
    /** Asistente con Gemini usando la clave del propio usuario (apagado por defecto). */
    val aiEnabled: Boolean = false, val aiKey: String = "", val aiModel: String = "gemini-3.6-flash",
    /** Lo que le dijiste a Plata que cambia hasta el próximo pago. */
    val adjusts: List<Adjust> = emptyList(),
    /** Copia privada en la nube para consultarla con Claude (apagada por defecto). */
    val cloudOn: Boolean = false,
    val swipeRight: SwipeAct = SwipeAct.REPEAT, val swipeLeft: SwipeAct = SwipeAct.DELETE,
) {
    val food: FoodProfile get() = FoodProfile(breakfastOut, lunchOut, dinnerOut, breakfastPrice, lunchPrice, dinnerPrice, snack, prices)
}

/** Todo lo que el Inicio y el Plan muestran de hoy, calculado una sola vez. */
class Today(val day: Long, val sum: Summary, val plan: Survival, val ahead: AheadView, val fund: Emergency, val realFood: Long?)

data class Snapshot(
    val txs: List<Tx> = emptyList(),
    val cats: List<Category> = Defaults.categories,
    val rules: Map<String, String> = emptyMap(),
    val recurring: List<Recurring> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val fund: List<FundMove> = emptyList(),
    val settings: Settings = Settings(),
    val loaded: Boolean = false,
) {
    val catMap: Map<String, Category> by lazy { cats.associateBy { it.name } }
    val pending: List<Tx> by lazy { txs.filter { it.pending } }
    val fundBalance: Long by lazy { fund.sumOf { it.amount } }
    fun cat(name: String): Category = catMap[name] ?: Category(name, "•", 0xFFADB5BD)

    @Volatile private var cache: Today? = null
    /** Se calcula en el hilo de datos al cargar y se reusa hasta que cambie algo o empiece otro día. */
    fun today(now: Long = System.currentTimeMillis()): Today {
        val d = Dates.startOfDay(now)
        cache?.let { if (it.day == d) return it }
        val sum = Stats.summary(this, now)
        val plan = Stats.survival(this, now = now, sum = sum)
        return Today(d, sum, plan, Stats.ahead(this, plan, now, sum), Stats.emergency(this, now), Stats.realFoodDay(this, now)).also { cache = it }
    }
}

/**
 * Única fuente de datos. Los datos de finanzas personales son pocos (miles de filas como mucho),
 * así que se mantienen en memoria y se recargan tras cada escritura: sin consultas en cada pantalla.
 */
class Repo(private val ctx: Context) {
    private val db = Db(ctx)
    private val prefs = ctx.getSharedPreferences("plata", Context.MODE_PRIVATE)
    /** Un solo hilo para toda escritura: sin carreras entre la app, el lector y los botones de la notificación. */
    private val one = Executors.newSingleThreadExecutor { r -> Thread(r, "plata-db").apply { priority = Thread.NORM_PRIORITY - 1 } }.asCoroutineDispatcher()
    private val io = CoroutineScope(SupervisorJob() + one)
    private val _state = MutableStateFlow(Snapshot(settings = readSettings()))
    val state: StateFlow<Snapshot> = _state
    @Volatile private var loading = false

    fun load() {
        if (_state.value.loaded || loading) return
        loading = true
        io.launch { if (!_state.value.loaded) { applyRecurring(); reload() } }
    }

    private fun reload() {
        val fresh = Snapshot(db.allTx(), db.categories(), db.rules(), db.recurring(), db.goals(), db.fund(), readSettings(), loaded = true)
        fresh.today()
        // Si un ajuste cambió mientras se leía la base, manda el ajuste nuevo.
        _state.update { cur -> if (cur.settings == fresh.settings || !cur.loaded) fresh else fresh.copy(settings = cur.settings) }
        Nube.push(ctx, _state.value)
        Widgets.refresh(ctx)
    }

    private fun write(block: () -> Unit) = io.launch { block(); reload() }

    /** Para receptores que deben esperar a que quede guardado antes de terminar. */
    fun blocking(block: Repo.() -> kotlinx.coroutines.Job?) = runBlocking { block()?.join() }

    // ---------- Ajustes ----------
    private fun readSettings() = Settings(
        prefs.getString("name", "") ?: "", prefs.getInt("cycleDay", 1), prefs.getLong("budget", 0),
        prefs.getBoolean("autoConfirm", false), prefs.getBoolean("notify", true), prefs.getBoolean("hide", false),
        prefs.getBoolean("lock", false), ThemeMode.entries.getOrElse(prefs.getInt("theme", 0)) { ThemeMode.SYSTEM }, prefs.getBoolean("anyApp", false),
        prefs.getLong("antLimit", 20_000), prefs.getBoolean("onboarded", false),
        prefs.getLong("fundTarget", 0), prefs.getInt("fundPct", 0), prefs.getBoolean("autoUpdate", true),
        prefs.getLong("fare", 3_550), prefs.getInt("trips", 2), prefs.getInt("transportDays", 5), prefs.getInt("bufferPct", 8),
        (prefs.getString("prices", "") ?: "").split(';').mapNotNull { e -> e.split('=').takeIf { it.size == 2 }?.let { (k, v) -> v.toLongOrNull()?.let { k to it } } }.toMap(),
        prefs.getBoolean("bOut", false), prefs.getBoolean("lOut", true), prefs.getBoolean("dOut", false),
        prefs.getLong("bPrice", 8_000), prefs.getLong("lPrice", 14_000), prefs.getLong("dPrice", 14_000), prefs.getLong("snack", 3_000),
        prefs.getBoolean("aiOn", false), prefs.getString("aiKey", "") ?: "", prefs.getString("aiModel", "gemini-3.6-flash") ?: "gemini-3.6-flash",
        Adjust.decodeAll(prefs.getString("adjust", "") ?: ""),
        prefs.getBoolean("cloudOn", false),
        SwipeAct.entries.getOrElse(prefs.getInt("swR", 1)) { SwipeAct.REPEAT }, SwipeAct.entries.getOrElse(prefs.getInt("swL", 3)) { SwipeAct.DELETE },
    )

    fun settings(): Settings = _state.value.settings

    fun update(f: (Settings) -> Settings) {
        val old = _state.value.settings
        val s = f(old)
        if (s == old) return
        prefs.edit().putString("name", s.name).putInt("cycleDay", s.cycleDay).putLong("budget", s.budget)
            .putBoolean("autoConfirm", s.autoConfirm).putBoolean("notify", s.notifyDetections).putBoolean("hide", s.hideAmounts)
            .putBoolean("lock", s.lock).putInt("theme", s.theme.ordinal).putBoolean("anyApp", s.anyApp)
            .putLong("antLimit", s.antLimit).putBoolean("onboarded", s.onboarded)
            .putLong("fundTarget", s.fundTarget).putInt("fundPct", s.fundPct).putBoolean("autoUpdate", s.autoUpdate)
            .putLong("fare", s.fare).putInt("trips", s.trips).putInt("transportDays", s.transportDays).putInt("bufferPct", s.bufferPct)
            .putString("prices", s.prices.entries.joinToString(";") { "${it.key}=${it.value}" })
            .putBoolean("bOut", s.breakfastOut).putBoolean("lOut", s.lunchOut).putBoolean("dOut", s.dinnerOut)
            .putLong("bPrice", s.breakfastPrice).putLong("lPrice", s.lunchPrice).putLong("dPrice", s.dinnerPrice).putLong("snack", s.snack)
            .putBoolean("aiOn", s.aiEnabled).putString("aiKey", s.aiKey).putString("aiModel", s.aiModel)
            .putString("adjust", Adjust.encodeAll(s.adjusts)).putBoolean("cloudOn", s.cloudOn)
            .putInt("swR", s.swipeRight.ordinal).putInt("swL", s.swipeLeft.ordinal).apply()
        _state.update { it.copy(settings = s) }
        io.launch { Nube.push(ctx, _state.value); Widgets.refresh(ctx) }
    }

    // ---------- Movimientos ----------
    fun guessCategory(text: String, kind: Kind): String {
        val s = _state.value
        return Categorizer.guess(text, kind, s.rules, Defaults.keywords, s.cats.filter { it.kind == Kind.INCOME }.map { it.name }.toSet())
    }

    fun save(t: Tx, learn: Boolean = true) = write {
        if (learn && t.merchant.isNotBlank()) db.learn(Categorizer.key(t.merchant), t.category)
        val wasCounted = t.id != 0L && _state.value.txs.firstOrNull { it.id == t.id }?.pending == false
        db.upsertTx(t)
        if (!wasCounted) autoFund(t)
    }

    /** Si el usuario lo pidió, aparta solo un porcentaje de cada ingreso confirmado. */
    private fun autoFund(t: Tx) {
        val pct = _state.value.settings.fundPct
        if (pct > 0 && t.kind == Kind.INCOME && !t.pending) db.addFund(FundMove(amount = t.amount * pct / 100, ts = t.ts, note = "${pct} % de ${t.title}"))
    }

    fun addFund(amount: Long, note: String) = write { if (amount != 0L) db.addFund(FundMove(amount = amount, note = note)) }
    fun deleteFund(id: Long) = write { db.deleteFund(id) }
    fun restoreFund(m: FundMove) = write { db.addFund(m) }

    /** Restaura una copia de una sola vez, sin repetir lo que ya está (importar dos veces la misma copia no duplica nada). */
    fun importBackup(r: Backup.Restored) {
        r.settings?.let { f -> update(f) }
        write {
            db.inTransaction {
                r.cats.forEach(db::upsertCategory)
                val rec = db.recurring().map { listOf(it.name, it.amount, it.period, it.kind) }.toSet()
                r.rec.filter { listOf(it.name, it.amount, it.period, it.kind) !in rec }.forEach(db::upsertRecurring)
                val goals = db.goals().map { it.name to it.target }.toSet()
                r.goals.filter { it.name to it.target !in goals }.forEach(db::upsertGoal)
                val fund = db.fund().map { Triple(it.ts, it.amount, it.note) }.toSet()
                r.fund.filter { Triple(it.ts, it.amount, it.note) !in fund }.forEach(db::addFund)
                r.rules.forEach { (k, v) -> db.learn(k, v) }
                newOnly(r.tx).forEach { db.upsertTx(it) }
            }
        }
    }

    /** Los que aún no están. Dos compras iguales el mismo día siguen siendo dos. */
    private fun newOnly(list: List<Tx>, day: Boolean = false): List<Tx> {
        fun key(t: Tx) = listOf(if (day) Dates.startOfDay(t.ts) else t.ts, t.amount, t.kind, t.merchant.trim().lowercase())
        val have = HashMap<List<Any>, Int>()
        db.allTx().forEach { have.merge(key(it), 1, Int::plus) }
        return list.filter { val k = key(it); val n = have[k] ?: 0; if (n > 0) have[k] = n - 1; n == 0 }
    }

    fun confirm(t: Tx) = save(t.copy(pending = false))
    fun confirmAll() = write { _state.value.pending.forEach { val t = it.copy(pending = false); db.upsertTx(t); autoFund(t) } }
    fun delete(id: Long) = write { db.deleteTx(id) }
    fun restore(t: Tx) = write { db.upsertTx(t.copy(id = 0)) }

    private fun asTx(d: Draft, source: Source) = Tx(amount = d.amount, kind = d.kind, category = d.category ?: guessCategory(d.text, d.kind), merchant = d.text.take(40), ts = d.ts, source = source)

    fun addDrafts(drafts: List<Draft>, source: Source) = write {
        val list = drafts.map { asTx(it, source) }
        db.insertMany(list)
        list.forEach(::autoFund)
    }

    /** Un CSV puede traer solo la fecha: se compara por día, monto y comercio. */
    fun importCsv(list: List<Tx>) = write { db.insertMany(newOnly(list, day = true)) }

    /** Llega desde el lector de notificaciones. Devuelve el movimiento guardado, o null si era repetido. */
    fun onDetected(d: Detected, at: Long = System.currentTimeMillis()): Tx? = runBlocking(one) {
        if (!_state.value.loaded) { applyRecurring(); reload() }
        val snap = _state.value
        // El mismo pago suele avisar dos veces (app del banco + SMS del mismo banco): se toma una sola.
        val dup = snap.txs.asSequence().takeWhile { it.ts > at - 15 * 60_000 }
            .any { it.ts < at + 15 * 60_000 && it.source == Source.NOTIF && it.amount == d.amount && it.kind == d.kind && it.account == d.bank }
        if (dup) return@runBlocking null
        val inc = snap.cats.filter { it.kind == Kind.INCOME }.map { it.name }.toSet()
        val cat = when {
            d.method == "Pago de tarjeta" -> "Transferencias"
            else -> Categorizer.guess(d.merchant.ifBlank { d.raw }, d.kind, snap.rules, Defaults.keywords, inc).let {
                if (d.kind == Kind.EXPENSE && it == "Otros" && d.amount <= snap.settings.antLimit) "Gasto hormiga" else it
            }
        }
        val t = Tx(amount = d.amount, kind = d.kind, category = cat, merchant = d.merchant, ts = at, source = Source.NOTIF,
            account = d.bank, method = d.method, pending = !snap.settings.autoConfirm || d.method == "USD",
            note = if (d.method == "USD") "Monto en dólares: revísalo" else "", raw = d.raw)
        val id = db.upsertTx(t)
        autoFund(t)
        reload()
        t.copy(id = id)
    }

    fun byId(id: Long): Tx? = _state.value.txs.firstOrNull { it.id == id } ?: db.allTx().firstOrNull { it.id == id }

    // ---------- Categorías, programados, metas ----------
    fun saveCategory(c: Category) = write { db.upsertCategory(c) }
    fun deleteCategory(name: String) = write { db.deleteCategory(name) }
    fun saveRecurring(r: Recurring) = write { db.upsertRecurring(r) }
    fun deleteRecurring(id: Long) = write { db.deleteRecurring(id) }
    fun saveGoal(g: Goal) = write { db.upsertGoal(g) }
    fun deleteGoal(id: Long) = write { db.deleteGoal(id) }
    /** Lo que dijiste de los próximos días habla de datos que ya no están: se borra con ellos. */
    fun wipe() { update { it.copy(adjusts = emptyList()) }; write { db.wipe() } }

    /** Los pagos programados vencidos se registran al abrir la app: sin alarmas ni trabajos en segundo plano. */
    private fun applyRecurring() = db.inTransaction {
        val now = System.currentTimeMillis()
        for (r in db.recurring()) {
            if (!r.active) continue
            var next = r.next
            var n = 0
            while (next <= now && n < 24) {
                val t = Tx(amount = r.amount, kind = r.kind, category = r.category, merchant = r.name, ts = next,
                    source = Source.RECURRING, pending = !r.autoAdd, recurringId = r.id)
                db.upsertTx(t)
                autoFund(t)
                next = Dates.next(next, r.period); n++
            }
            if (n > 0) db.upsertRecurring(r.copy(next = next))
        }
    }

    /** Solo toca la base si de verdad venció algo: volver a la app no cuesta una recarga completa. */
    fun refreshRecurring() {
        val s = _state.value
        if (!s.loaded) { load(); return }
        val now = System.currentTimeMillis()
        if (s.recurring.any { it.active && it.next <= now }) write { applyRecurring() }
    }

    fun capNotice(drafts: List<Draft>): String? = drafts.filter { it.ts >= Dates.cycleStart(System.currentTimeMillis(), _state.value.settings.cycleDay) }.map { asTx(it, Source.TEXT) }.groupBy { it.category }.values.firstNotNullOfOrNull { l -> capNotice(l[0].copy(amount = l.sumOf { it.amount })) }

    /** Lo que ya llevas gastado del tope de su categoría con este movimiento, si pasa del 80 %; null si no hay nada que avisar. */
    fun capNotice(t: Tx): String? {
        if (t.kind != Kind.EXPENSE) return null
        val s = _state.value
        val cap = s.cat(t.category).budget
        if (cap <= 0) return null
        val start = Dates.cycleStart(System.currentTimeMillis(), s.settings.cycleDay)
        if (t.ts < start) return null
        val spent = s.txs.sumOf { if (it.id != t.id && !it.pending && it.kind == Kind.EXPENSE && it.category == t.category && it.ts >= start) it.amount else 0L }
        val total = spent + t.amount
        return when {
            total > cap && spent <= cap -> "Con esto pasas el tope de ${t.category}"
            total * 10 >= cap * 8 && spent * 10 < cap * 8 -> "Con esto llegas al ${total * 100 / cap} % del tope de ${t.category}"
            else -> null
        }
    }
}
