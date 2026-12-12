package fr.standstock.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Accès aux données 100 % local (SQLite).
 * Chaque écriture incrémente [version] : l'UI recharge ce qu'il faut.
 */
class Repository(private val context: Context) {

    private val helper = DbHelper(context)
    val db: SQLiteDatabase get() = helper.writableDatabase

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()
    fun notifyChanged() = _version.update { it + 1 }

    private fun now() = System.currentTimeMillis()

    // ── Catégories ──────────────────────────────────────────────────────────
    fun categories(): List<Category> =
        db.rawQuery("SELECT * FROM categories ORDER BY position, name COLLATE NOCASE", null).mapRows {
            Category(it.long("id"), it.str("name").orEmpty(), it.long("color"), it.str("emoji") ?: "✨", it.int("position"))
        }

    fun saveCategory(c: Category): Long {
        val cv = ContentValues().apply {
            put("name", c.name.trim()); put("color", c.color); put("emoji", c.emoji); put("position", c.position)
        }
        val id = if (c.id == 0L) db.insert("categories", null, cv)
        else { db.update("categories", cv, "id=?", arrayOf(c.id.toString())); c.id }
        notifyChanged()
        return id
    }

    fun deleteCategory(id: Long) {
        db.transaction {
            execSQL("UPDATE products SET category_id = NULL WHERE category_id = ?", arrayOf(id))
            delete("categories", "id=?", arrayOf(id.toString()))
        }
        notifyChanged()
    }

    // ── Articles ────────────────────────────────────────────────────────────
    fun products(): List<Product> =
        db.rawQuery("SELECT * FROM products ORDER BY name COLLATE NOCASE", null).mapRows { c ->
            Product(
                id = c.long("id"),
                sku = c.str("sku").orEmpty(),
                name = c.str("name").orEmpty(),
                description = c.str("description").orEmpty(),
                categoryId = c.longOrNull("category_id"),
                priceCents = c.long("price_cents"),
                marketPriceCents = c.longOrNull("market_price_cents"),
                costCents = c.long("cost_cents"),
                stock = c.int("stock"),
                lowStock = c.int("low_stock"),
                imageName = c.str("image_name"),
                active = c.int("active") == 1,
                externalId = c.str("external_id"),
                createdAt = c.long("created_at"),
                updatedAt = c.long("updated_at"),
            )
        }

    fun saveProduct(p: Product): Long {
        val cv = ContentValues().apply {
            put("sku", p.sku.trim()); put("name", p.name.trim()); put("description", p.description.trim())
            if (p.categoryId == null) putNull("category_id") else put("category_id", p.categoryId)
            put("price_cents", p.priceCents); put("cost_cents", p.costCents)
            if (p.marketPriceCents == null) putNull("market_price_cents") else put("market_price_cents", p.marketPriceCents)
            put("stock", p.stock.coerceAtLeast(0)); put("low_stock", p.lowStock.coerceAtLeast(0))
            put("image_name", p.imageName); put("active", if (p.active) 1 else 0)
            put("external_id", p.externalId); put("updated_at", now())
        }
        var id = 0L
        db.transaction {
            if (p.id == 0L) {
                cv.put("created_at", now())
                id = insert("products", null, cv)
                if (p.stock > 0) insertMove(this, id, p.stock, "INITIAL", null)
            } else {
                val old = rawQuery("SELECT stock FROM products WHERE id=?", arrayOf(p.id.toString()))
                    .mapRows { it.int("stock") }.firstOrNull() ?: 0
                update("products", cv, "id=?", arrayOf(p.id.toString()))
                if (old != p.stock) insertMove(this, p.id, p.stock - old, "ADJUST", null)
                id = p.id
            }
        }
        notifyChanged()
        return id
    }

    fun deleteProduct(p: Product) {
        db.delete("products", "id=?", arrayOf(p.id.toString()))
        p.imageName?.let { ImageStore.delete(context, it) }
        notifyChanged()
    }

    /** +1 / -1 rapide depuis la liste des articles (réassort, casse…). */
    fun adjustStock(productId: Long, delta: Int, reason: String = "ADJUST") {
        db.transaction {
            execSQL(
                "UPDATE products SET stock = MAX(0, stock + ?), updated_at = ? WHERE id = ?",
                arrayOf<Any?>(delta, now(), productId)
            )
            insertMove(this, productId, delta, reason, null)
        }
        notifyChanged()
    }

    private fun insertMove(db: SQLiteDatabase, productId: Long, delta: Int, reason: String, saleId: Long?) {
        db.insert("stock_moves", null, ContentValues().apply {
            put("product_id", productId); put("delta", delta); put("reason", reason)
            if (saleId == null) putNull("sale_id") else put("sale_id", saleId)
            put("created_at", now())
        })
    }

    // ── Marchés / événements ────────────────────────────────────────────────
    fun events(): List<MarketEvent> =
        db.rawQuery("SELECT * FROM events ORDER BY date DESC", null).mapRows {
            MarketEvent(
                it.long("id"), it.str("name").orEmpty(), it.str("location").orEmpty(), it.long("date"), it.str("notes").orEmpty(),
                runCatching { Tariff.valueOf(it.str("tariff") ?: "STANDARD") }.getOrDefault(Tariff.STANDARD),
                it.int("duration_days").coerceAtLeast(1),
            )
        }

    fun saveEvent(e: MarketEvent): Long {
        val cv = ContentValues().apply {
            put("name", e.name.trim()); put("location", e.location.trim()); put("date", e.date); put("notes", e.notes)
            put("tariff", e.tariff.name); put("duration_days", e.durationDays.coerceIn(1, 60))
        }
        val id = if (e.id == 0L) db.insert("events", null, cv)
        else { db.update("events", cv, "id=?", arrayOf(e.id.toString())); e.id }
        notifyChanged()
        return id
    }

    fun deleteEvent(id: Long) {
        db.transaction {
            execSQL("UPDATE sales SET event_id = NULL WHERE event_id = ?", arrayOf(id))
            delete("events", "id=?", arrayOf(id.toString()))
        }
        notifyChanged()
    }

    // ── Gammes de prix (QR génériques) ──────────────────────────────────────
    fun priceTags(): List<PriceTag> =
        db.rawQuery("SELECT * FROM price_tags ORDER BY price_cents, label COLLATE NOCASE", null).mapRows {
            PriceTag(it.long("id"), it.str("label").orEmpty(), it.long("price_cents"), it.longOrNull("category_id"), it.longOrNull("market_price_cents"))
        }

    fun savePriceTag(t: PriceTag): Long {
        val cv = ContentValues().apply {
            put("label", t.label.trim()); put("price_cents", t.priceCents)
            if (t.marketPriceCents == null) putNull("market_price_cents") else put("market_price_cents", t.marketPriceCents)
            if (t.categoryId == null) putNull("category_id") else put("category_id", t.categoryId)
        }
        val id = if (t.id == 0L) db.insert("price_tags", null, cv)
        else { db.update("price_tags", cv, "id=?", arrayOf(t.id.toString())); t.id }
        notifyChanged()
        return id
    }

    fun deletePriceTag(id: Long) {
        db.delete("price_tags", "id=?", arrayOf(id.toString()))
        notifyChanged()
    }

    // ── Réglages sauvegardés avec les données (infos boutique…) ─────────────
    fun setting(key: String): String? =
        db.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key)).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun putSetting(key: String, value: String) {
        db.insertWithOnConflict("settings", null, ContentValues().apply { put("key", key); put("value", value) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun shopInfo(): ShopInfo {
        val d = ShopInfo()
        return ShopInfo(
            shopName = setting("shop_name") ?: d.shopName,
            makerName = setting("maker_name") ?: d.makerName,
            address = setting("address") ?: d.address,
            city = setting("city") ?: d.city,
            siret = setting("siret") ?: d.siret,
            email = setting("email") ?: d.email,
            phone = setting("phone") ?: d.phone,
            website = setting("website") ?: d.website,
            legalNote = setting("legal_note") ?: d.legalNote,
            certificateText = setting("certificate_text") ?: d.certificateText,
            thanks = setting("thanks") ?: d.thanks,
        )
    }

    fun saveShopInfo(s: ShopInfo) {
        db.transaction {
            putSetting("shop_name", s.shopName.trim()); putSetting("maker_name", s.makerName.trim())
            putSetting("address", s.address.trim()); putSetting("city", s.city.trim())
            putSetting("siret", s.siret.trim()); putSetting("email", s.email.trim())
            putSetting("phone", s.phone.trim()); putSetting("website", s.website.trim())
            putSetting("legal_note", s.legalNote.trim()); putSetting("certificate_text", s.certificateText.trim())
            putSetting("thanks", s.thanks.trim())
        }
        notifyChanged()
    }

    /**
     * Calcule le prix "Marché" = prix salon − [percent] %, arrondi à l'euro (inférieur ou supérieur).
     * @param overwrite si false, ne touche pas aux articles qui ont déjà un prix marché.
     * @return nombre d'articles et de gammes modifiés
     */
    fun applyMarketDiscount(percent: Double, roundUp: Boolean, overwrite: Boolean): Int {
        fun compute(price: Long): Long {
            val raw = price * (100.0 - percent) / 100.0
            val euros = if (roundUp) kotlin.math.ceil(raw / 100.0) else kotlin.math.floor(raw / 100.0)
            return (euros * 100).toLong().coerceAtLeast(100).coerceAtMost(price)
        }
        var n = 0
        db.transaction {
            rawQuery("SELECT id, price_cents, market_price_cents FROM products", null).mapRows {
                Triple(it.long("id"), it.long("price_cents"), it.longOrNull("market_price_cents"))
            }.forEach { (id, price, market) ->
                if (overwrite || market == null) {
                    update("products", ContentValues().apply { put("market_price_cents", compute(price)) }, "id=?", arrayOf(id.toString())); n++
                }
            }
            rawQuery("SELECT id, price_cents, market_price_cents FROM price_tags", null).mapRows {
                Triple(it.long("id"), it.long("price_cents"), it.longOrNull("market_price_cents"))
            }.forEach { (id, price, market) ->
                if (overwrite || market == null) {
                    update("price_tags", ContentValues().apply { put("market_price_cents", compute(price)) }, "id=?", arrayOf(id.toString())); n++
                }
            }
        }
        notifyChanged()
        return n
    }

    fun clearMarketPrices() {
        db.transaction {
            execSQL("UPDATE products SET market_price_cents = NULL")
            execSQL("UPDATE price_tags SET market_price_cents = NULL")
        }
        notifyChanged()
    }

    // ── Ventes ──────────────────────────────────────────────────────────────
    fun saleExists(foreignId: String): Boolean =
        db.rawQuery("SELECT id FROM sales WHERE foreign_id = ?", arrayOf(foreignId)).use { it.moveToFirst() }

    /**
     * Enregistre une vente PAYÉE et décrémente le stock, le tout dans une transaction.
     * Idempotent sur [foreignId] (un même paiement SumUp ne peut pas être compté deux fois).
     */
    fun recordSale(
        lines: List<CartLine>,
        discountCents: Long,
        method: PayMethod,
        txCode: String?,
        foreignId: String,
        eventId: Long?,
        note: String? = null,
    ): Long {
        if (saleExists(foreignId)) return -1
        val subtotal = lines.sumOf { it.lineTotal }
        val discount = discountCents.coerceIn(0, subtotal)
        var saleId = 0L
        db.transaction {
            saleId = insert("sales", null, ContentValues().apply {
                put("created_at", now()); put("subtotal_cents", subtotal); put("discount_cents", discount)
                put("total_cents", subtotal - discount); put("method", method.name); put("status", SaleStatus.PAID.name)
                put("tx_code", txCode); put("foreign_id", foreignId)
                if (eventId == null) putNull("event_id") else put("event_id", eventId)
                put("note", note)
            })
            lines.forEach { l ->
                insert("sale_items", null, ContentValues().apply {
                    put("sale_id", saleId)
                    if (l.productId == null) putNull("product_id") else put("product_id", l.productId)
                    put("name", l.name); put("unit_price_cents", l.unitPriceCents); put("qty", l.qty)
                    put("category_name", l.categoryName)
                })
                if (l.productId != null) {
                    execSQL(
                        "UPDATE products SET stock = MAX(0, stock - ?), updated_at = ? WHERE id = ?",
                        arrayOf<Any?>(l.qty, now(), l.productId)
                    )
                    insertMove(this, l.productId, -l.qty, "SALE", saleId)
                }
            }
        }
        notifyChanged()
        return saleId
    }

    /** Annule une vente et remet les articles en stock (le remboursement SumUp se fait dans l'app SumUp). */
    fun cancelSale(sale: Sale) {
        if (sale.status == SaleStatus.CANCELLED) return
        db.transaction {
            update("sales", ContentValues().apply { put("status", SaleStatus.CANCELLED.name) }, "id=?", arrayOf(sale.id.toString()))
            sale.items.filter { it.productId != null }.forEach { item ->
                execSQL(
                    "UPDATE products SET stock = stock + ?, updated_at = ? WHERE id = ?",
                    arrayOf<Any?>(item.qty, now(), item.productId)
                )
                insertMove(this, item.productId!!, item.qty, "CANCEL", sale.id)
            }
        }
        notifyChanged()
    }

    /** Quantités vendues par article (ventes payées), pour le tri « plus vendus ». */
    fun soldByProduct(): Map<Long, Int> =
        db.rawQuery(
            "SELECT si.product_id AS pid, SUM(si.qty) AS n FROM sale_items si JOIN sales s ON s.id = si.sale_id " +
                "WHERE s.status = 'PAID' AND si.product_id IS NOT NULL GROUP BY si.product_id", null,
        ).mapRows { it.long("pid") to it.int("n") }.toMap()

    fun sale(id: Long): Sale? = sales(0, Long.MAX_VALUE).firstOrNull { it.id == id }

    /** Ventes sur une période (bornes en ms, incluses), éventuellement filtrées par marché. */
    fun sales(from: Long, to: Long, eventId: Long? = null): List<Sale> {
        val where = StringBuilder("s.created_at BETWEEN ? AND ?")
        val args = mutableListOf(from.toString(), to.toString())
        if (eventId != null) { where.append(" AND s.event_id = ?"); args.add(eventId.toString()) }

        val items = db.rawQuery(
            "SELECT si.* FROM sale_items si JOIN sales s ON s.id = si.sale_id WHERE $where",
            args.toTypedArray()
        ).mapRows {
            SaleItem(
                it.long("id"), it.long("sale_id"), it.longOrNull("product_id"), it.str("name").orEmpty(),
                it.long("unit_price_cents"), it.int("qty"), it.str("category_name")
            )
        }.groupBy { it.saleId }

        return db.rawQuery("SELECT * FROM sales s WHERE $where ORDER BY s.created_at DESC", args.toTypedArray())
            .mapRows { c ->
                val id = c.long("id")
                Sale(
                    id = id,
                    createdAt = c.long("created_at"),
                    subtotalCents = c.long("subtotal_cents"),
                    discountCents = c.long("discount_cents"),
                    totalCents = c.long("total_cents"),
                    method = runCatching { PayMethod.valueOf(c.str("method")!!) }.getOrDefault(PayMethod.OTHER),
                    status = runCatching { SaleStatus.valueOf(c.str("status")!!) }.getOrDefault(SaleStatus.PAID),
                    txCode = c.str("tx_code"),
                    foreignId = c.str("foreign_id"),
                    eventId = c.longOrNull("event_id"),
                    note = c.str("note"),
                    items = items[id].orEmpty(),
                )
            }
    }
}
