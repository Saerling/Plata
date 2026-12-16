package com.saerling.plata.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** SQLite del sistema, sin Room: cero código generado y arranque inmediato. */
class Db(ctx: Context) : SQLiteOpenHelper(ctx, "plata.db", null, 2) {

    override fun onConfigure(db: SQLiteDatabase) { db.enableWriteAheadLogging() }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE tx(id INTEGER PRIMARY KEY AUTOINCREMENT, amount INTEGER, kind INTEGER, category TEXT, merchant TEXT, note TEXT, ts INTEGER, source INTEGER, account TEXT, method TEXT, pending INTEGER, recurring INTEGER, raw TEXT)")
        db.execSQL("CREATE INDEX tx_ts ON tx(ts)")
        db.execSQL("CREATE TABLE cat(name TEXT PRIMARY KEY, emoji TEXT, color INTEGER, kind INTEGER, budget INTEGER, pos INTEGER)")
        db.execSQL("CREATE TABLE rule(merchant TEXT PRIMARY KEY, category TEXT)")
        db.execSQL("CREATE TABLE rec(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, amount INTEGER, kind INTEGER, category TEXT, period INTEGER, next INTEGER, active INTEGER, auto INTEGER)")
        db.execSQL("CREATE TABLE goal(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, emoji TEXT, target INTEGER, saved INTEGER, deadline INTEGER)")
        Defaults.categories.forEachIndexed { i, c -> db.insert("cat", null, catValues(c, i)) }
        createFund(db)
    }

    private fun createFund(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE IF NOT EXISTS fund(id INTEGER PRIMARY KEY AUTOINCREMENT, amount INTEGER, ts INTEGER, note TEXT)")

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createFund(db)
    }

    fun fund(): List<FundMove> = query("SELECT id,amount,ts,note FROM fund ORDER BY ts DESC") { c -> FundMove(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3) ?: "") }

    fun addFund(m: FundMove) {
        writableDatabase.insert("fund", null, ContentValues().apply { put("amount", m.amount); put("ts", m.ts); put("note", m.note) })
    }

    fun deleteFund(id: Long) { writableDatabase.delete("fund", "id=?", arrayOf(id.toString())) }

    private fun catValues(c: Category, pos: Int) = ContentValues().apply {
        put("name", c.name); put("emoji", c.emoji); put("color", c.color); put("kind", c.kind.ordinal); put("budget", c.budget); put("pos", pos)
    }

    private fun txValues(t: Tx) = ContentValues().apply {
        put("amount", t.amount); put("kind", t.kind.ordinal); put("category", t.category); put("merchant", t.merchant); put("note", t.note)
        put("ts", t.ts); put("source", t.source.ordinal); put("account", t.account); put("method", t.method); put("pending", if (t.pending) 1 else 0)
        put("recurring", t.recurringId); put("raw", t.raw)
    }

    private inline fun <T> query(sql: String, args: Array<String>? = null, row: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    fun allTx(): List<Tx> = query("SELECT id,amount,kind,category,merchant,note,ts,source,account,method,pending,recurring,raw FROM tx ORDER BY ts DESC") { c ->
        Tx(c.getLong(0), c.getLong(1), Kind.entries[c.getInt(2)], c.getString(3), c.getString(4) ?: "", c.getString(5) ?: "", c.getLong(6),
            Source.entries.getOrElse(c.getInt(7)) { Source.MANUAL }, c.getString(8) ?: "", c.getString(9) ?: "", c.getInt(10) == 1, c.getLong(11), c.getString(12) ?: "")
    }

    fun upsertTx(t: Tx): Long = if (t.id == 0L) writableDatabase.insert("tx", null, txValues(t))
    else { writableDatabase.update("tx", txValues(t), "id=?", arrayOf(t.id.toString())); t.id }

    fun insertMany(list: List<Tx>) {
        val db = writableDatabase
        db.beginTransaction()
        try { list.forEach { db.insert("tx", null, txValues(it)) }; db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    fun inTransaction(block: () -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try { block(); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    fun deleteTx(id: Long) { writableDatabase.delete("tx", "id=?", arrayOf(id.toString())) }

    fun categories(): List<Category> = query("SELECT name,emoji,color,kind,budget FROM cat ORDER BY pos") { c ->
        Category(c.getString(0), c.getString(1), c.getLong(2), Kind.entries[c.getInt(3)], c.getLong(4))
    }

    fun upsertCategory(c: Category) {
        val pos = query("SELECT COALESCE(MAX(pos),0)+1 FROM cat") { it.getInt(0) }.first()
        val v = catValues(c, pos)
        if (writableDatabase.update("cat", v.apply { remove("pos") }, "name=?", arrayOf(c.name)) == 0) writableDatabase.insert("cat", null, catValues(c, pos))
    }

    fun deleteCategory(name: String) { writableDatabase.delete("cat", "name=?", arrayOf(name)) }

    fun rules(): Map<String, String> = query("SELECT merchant,category FROM rule") { it.getString(0) to it.getString(1) }.toMap()

    fun learn(merchantKey: String, category: String) {
        if (merchantKey.isBlank()) return
        writableDatabase.insertWithOnConflict("rule", null, ContentValues().apply { put("merchant", merchantKey); put("category", category) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun recurring(): List<Recurring> = query("SELECT id,name,amount,kind,category,period,next,active,auto FROM rec ORDER BY next") { c ->
        Recurring(c.getLong(0), c.getString(1), c.getLong(2), Kind.entries[c.getInt(3)], c.getString(4), Period.entries[c.getInt(5)], c.getLong(6), c.getInt(7) == 1, c.getInt(8) == 1)
    }

    fun upsertRecurring(r: Recurring) {
        val v = ContentValues().apply {
            put("name", r.name); put("amount", r.amount); put("kind", r.kind.ordinal); put("category", r.category); put("period", r.period.ordinal)
            put("next", r.next); put("active", if (r.active) 1 else 0); put("auto", if (r.autoAdd) 1 else 0)
        }
        if (r.id == 0L) writableDatabase.insert("rec", null, v) else writableDatabase.update("rec", v, "id=?", arrayOf(r.id.toString()))
    }

    fun deleteRecurring(id: Long) { writableDatabase.delete("rec", "id=?", arrayOf(id.toString())) }

    fun goals(): List<Goal> = query("SELECT id,name,emoji,target,saved,deadline FROM goal") { c ->
        Goal(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4), c.getLong(5))
    }

    fun upsertGoal(g: Goal) {
        val v = ContentValues().apply { put("name", g.name); put("emoji", g.emoji); put("target", g.target); put("saved", g.saved); put("deadline", g.deadline) }
        if (g.id == 0L) writableDatabase.insert("goal", null, v) else writableDatabase.update("goal", v, "id=?", arrayOf(g.id.toString()))
    }

    fun deleteGoal(id: Long) { writableDatabase.delete("goal", "id=?", arrayOf(id.toString())) }

    fun wipe() {
        val db = writableDatabase
        listOf("tx", "rule", "rec", "goal", "fund").forEach { db.delete(it, null, null) }
    }
}
