package fr.standstock.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Paiement carte en cours, persisté au cas où Android tue l'app pendant l'encaissement. */
data class PendingPayment(
    val foreignId: String,
    val lines: List<CartLine>,
    val discountCents: Long,
    val eventId: Long?,
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("standstock", Context.MODE_PRIVATE)

    var affiliateKey: String
        get() = sp.getString("affiliate_key", "") ?: ""
        set(v) = sp.edit().putString("affiliate_key", v.trim()).apply()

    var demoMode: Boolean
        get() = sp.getBoolean("demo_mode", true)
        set(v) = sp.edit().putBoolean("demo_mode", v).apply()

    var activeEventId: Long?
        get() = sp.getLong("active_event", -1L).takeIf { it > 0 }
        set(v) = sp.edit().putLong("active_event", v ?: -1L).apply()

    var scannerFrontCamera: Boolean
        get() = sp.getBoolean("scanner_front", false)
        set(v) = sp.edit().putBoolean("scanner_front", v).apply()

    var labelSize: String
        get() = sp.getString("label_size", "MEDIUM") ?: "MEDIUM"
        set(v) = sp.edit().putString("label_size", v).apply()

    var caisseSort: String
        get() = sp.getString("caisse_sort", "PRICE_ASC") ?: "PRICE_ASC"
        set(v) = sp.edit().putString("caisse_sort", v).apply()

    var articlesSort: String
        get() = sp.getString("articles_sort", "NAME") ?: "NAME"
        set(v) = sp.edit().putString("articles_sort", v).apply()

    var lastBackupAt: Long
        get() = sp.getLong("last_backup", 0L)
        set(v) = sp.edit().putLong("last_backup", v).apply()

    var pending: PendingPayment?
        get() = sp.getString("pending_payment", null)?.let { runCatching { decode(it) }.getOrNull() }
        set(v) {
            if (v == null) sp.edit().remove("pending_payment").commit()
            else sp.edit().putString("pending_payment", encode(v)).commit() // commit: écrit avant de lancer SumUp
        }

    private fun encode(p: PendingPayment): String = JSONObject().apply {
        put("foreignId", p.foreignId)
        put("discount", p.discountCents)
        put("eventId", p.eventId ?: -1L)
        put("lines", JSONArray().apply {
            p.lines.forEach { l ->
                put(JSONObject().apply {
                    put("key", l.key)
                    put("productId", l.productId ?: -1L)
                    put("name", l.name)
                    put("price", l.unitPriceCents)
                    put("qty", l.qty)
                    put("cat", l.categoryName ?: "")
                })
            }
        })
    }.toString()

    private fun decode(s: String): PendingPayment {
        val o = JSONObject(s)
        val arr = o.getJSONArray("lines")
        val lines = (0 until arr.length()).map { i ->
            val l = arr.getJSONObject(i)
            CartLine(
                key = l.getString("key"),
                productId = l.getLong("productId").takeIf { it > 0 },
                name = l.getString("name"),
                unitPriceCents = l.getLong("price"),
                qty = l.getInt("qty"),
                categoryName = l.optString("cat").ifBlank { null },
            )
        }
        return PendingPayment(
            foreignId = o.getString("foreignId"),
            lines = lines,
            discountCents = o.optLong("discount"),
            eventId = o.optLong("eventId", -1L).takeIf { it > 0 },
        )
    }
}
