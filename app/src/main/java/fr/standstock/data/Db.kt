package fr.standstock.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DbHelper(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        createSchema(db)
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPriceTags(db)
        if (oldVersion < 3) upgradeTo3(db)
        if (oldVersion < 4) upgradeTo4(db)
    }

    companion object {
        const val NAME = "standstock.db"
        const val VERSION = 4

        /** Tables dans l'ordre d'insertion (utilisé par la sauvegarde). */
        val TABLES = listOf("categories", "events", "products", "sales", "sale_items", "stock_moves", "price_tags", "settings")

        fun createSchema(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS categories(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    color INTEGER NOT NULL,
                    emoji TEXT NOT NULL DEFAULT '✨',
                    position INTEGER NOT NULL DEFAULT 0)"""
            )
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS products(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sku TEXT NOT NULL DEFAULT '',
                    name TEXT NOT NULL,
                    description TEXT NOT NULL DEFAULT '',
                    category_id INTEGER,
                    price_cents INTEGER NOT NULL,
                    cost_cents INTEGER NOT NULL DEFAULT 0,
                    stock INTEGER NOT NULL DEFAULT 0,
                    low_stock INTEGER NOT NULL DEFAULT 2,
                    image_name TEXT,
                    active INTEGER NOT NULL DEFAULT 1,
                    external_id TEXT,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL)"""
            )
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS events(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    location TEXT NOT NULL DEFAULT '',
                    date INTEGER NOT NULL,
                    notes TEXT NOT NULL DEFAULT '')"""
            )
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS sales(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    created_at INTEGER NOT NULL,
                    subtotal_cents INTEGER NOT NULL,
                    discount_cents INTEGER NOT NULL DEFAULT 0,
                    total_cents INTEGER NOT NULL,
                    method TEXT NOT NULL,
                    status TEXT NOT NULL,
                    tx_code TEXT,
                    foreign_id TEXT,
                    event_id INTEGER,
                    note TEXT)"""
            )
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS sale_items(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sale_id INTEGER NOT NULL,
                    product_id INTEGER,
                    name TEXT NOT NULL,
                    unit_price_cents INTEGER NOT NULL,
                    qty INTEGER NOT NULL,
                    category_name TEXT)"""
            )
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS stock_moves(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    product_id INTEGER NOT NULL,
                    delta INTEGER NOT NULL,
                    reason TEXT NOT NULL,
                    sale_id INTEGER,
                    created_at INTEGER NOT NULL)"""
            )
            createPriceTags(db)
            upgradeTo3(db)
            upgradeTo4(db)
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_date ON sales(created_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_items_sale ON sale_items(sale_id)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_sales_foreign ON sales(foreign_id)")
        }

        /** v2 : gammes de prix pour les QR codes génériques. */
        fun createPriceTags(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS price_tags(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    label TEXT NOT NULL,
                    price_cents INTEGER NOT NULL,
                    category_id INTEGER)"""
            )
        }

        /** v3 : tarif marché (produits + gammes), type d'événement, réglages sauvegardés avec les données. */
        fun upgradeTo3(db: SQLiteDatabase) {
            addColumn(db, "products", "market_price_cents INTEGER")
            addColumn(db, "price_tags", "market_price_cents INTEGER")
            addColumn(db, "events", "tariff TEXT NOT NULL DEFAULT 'STANDARD'")
            db.execSQL("CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT)")
        }

        /** v4 : durée des événements (en jours) pour les rapports journaliers. */
        fun upgradeTo4(db: SQLiteDatabase) {
            addColumn(db, "events", "duration_days INTEGER NOT NULL DEFAULT 1")
        }

        private fun addColumn(db: SQLiteDatabase, table: String, def: String) {
            val col = def.substringBefore(' ')
            val exists = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                var found = false
                while (c.moveToNext()) if (c.getString(c.getColumnIndexOrThrow("name")) == col) found = true
                found
            }
            if (!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $def")
        }

        private fun seed(db: SQLiteDatabase) {
            listOf(
                Triple("Miniatures", 0xFFCFE5C9, "🍄"),
                Triple("Boules de Noël", 0xFFF6D5D3, "🎄"),
                Triple("Aimants", 0xFFF1DDF0, "🧲"),
                Triple("Divers", 0xFFF8E7C2, "✨"),
            ).forEachIndexed { i, (name, color, emoji) ->
                db.insert("categories", null, ContentValues().apply {
                    put("name", name); put("color", color); put("emoji", emoji); put("position", i)
                })
            }
        }
    }
}

// ── petites aides Cursor ────────────────────────────────────────────────────
fun Cursor.str(col: String): String? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getString(it) }
fun Cursor.long(col: String): Long = getLong(getColumnIndexOrThrow(col))
fun Cursor.longOrNull(col: String): Long? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getLong(it) }
fun Cursor.int(col: String): Int = getInt(getColumnIndexOrThrow(col))

inline fun <T> Cursor.mapRows(transform: (Cursor) -> T): List<T> = use {
    val out = ArrayList<T>(count)
    while (moveToNext()) out.add(transform(this))
    out
}
