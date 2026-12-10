package fr.standstock.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Préparation de la synchro avec une source externe (ex. le site web).
 *
 * Aujourd'hui : import d'un fichier JSON.
 * Plus tard : il suffira d'ajouter une implémentation HTTP de [CatalogSource]
 * (ex. un export JSON/WooCommerce/Shopify du site) sans toucher au reste.
 *
 * Format attendu (clés en français ou en anglais) :
 * {
 *   "products": [
 *     { "reference": "BN-001", "nom": "Boule sapin doré", "prix": 12.5, "prix_marche": 10, "stock": 4,
 *       "categorie": "Boules de Noël", "description": "...", "id_externe": "wc-123" }
 *   ]
 * }
 */
data class CatalogItem(
    val reference: String,
    val name: String,
    val priceCents: Long?,
    val marketPriceCents: Long? = null,
    val stock: Int?,
    val category: String?,
    val description: String?,
    val externalId: String?,
)

interface CatalogSource {
    suspend fun fetch(): List<CatalogItem>
}

class JsonFileCatalogSource(private val context: Context, private val uri: Uri) : CatalogSource {
    override suspend fun fetch(): List<CatalogItem> {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("Fichier illisible")
        return parse(text)
    }

    companion object {
        fun parse(text: String): List<CatalogItem> {
            val trimmed = text.trim()
            val arr: JSONArray = if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).let { it.optJSONArray("products") ?: it.optJSONArray("produits") ?: JSONArray() }
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                fun s(vararg keys: String) = keys.firstNotNullOfOrNull { k -> o.optString(k).takeIf { o.has(k) && it.isNotBlank() && it != "null" } }
                val name = s("name", "nom") ?: return@mapNotNull null
                CatalogItem(
                    reference = s("reference", "sku", "ref").orEmpty(),
                    name = name,
                    priceCents = s("price", "prix", "prix_salon")?.let { Money.parse(it) },
                    marketPriceCents = s("market_price", "prix_marche")?.let { Money.parse(it) },
                    stock = s("stock", "quantite", "quantity")?.toDoubleOrNull()?.toInt(),
                    category = s("category", "categorie"),
                    description = s("description"),
                    externalId = s("external_id", "id_externe", "id"),
                )
            }
        }
    }
}

object CatalogImporter {

    data class Result(val created: Int, val updated: Int, val skipped: Int)

    /**
     * Fusionne le catalogue : correspondance par id externe, puis référence, puis nom exact.
     * @param updateStock si false, le stock de la tablette n'est jamais écrasé (seulement à la création).
     */
    fun merge(repo: Repository, items: List<CatalogItem>, updateStock: Boolean): Result {
        val products = repo.products()
        val categories = repo.categories().toMutableList()
        var created = 0; var updated = 0; var skipped = 0

        fun categoryId(name: String?): Long? {
            if (name.isNullOrBlank()) return null
            categories.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.let { return it.id }
            val color = CATEGORY_COLORS[categories.size % CATEGORY_COLORS.size]
            val c = Category(name = name.trim(), color = color, emoji = "✨", position = categories.size)
            val id = repo.saveCategory(c)
            categories += c.copy(id = id)
            return id
        }

        items.forEach { item ->
            val existing = products.firstOrNull { p -> item.externalId != null && p.externalId == item.externalId }
                ?: products.firstOrNull { p -> item.reference.isNotBlank() && p.sku.equals(item.reference, true) }
                ?: products.firstOrNull { p -> p.name.equals(item.name, true) }
            if (existing == null) {
                if (item.priceCents == null) { skipped++; return@forEach }
                repo.saveProduct(
                    Product(
                        sku = item.reference, name = item.name, description = item.description.orEmpty(),
                        categoryId = categoryId(item.category), priceCents = item.priceCents,
                        marketPriceCents = item.marketPriceCents,
                        stock = item.stock ?: 0, externalId = item.externalId,
                    )
                )
                created++
            } else {
                repo.saveProduct(
                    existing.copy(
                        name = item.name,
                        sku = item.reference.ifBlank { existing.sku },
                        description = item.description ?: existing.description,
                        categoryId = if (item.category != null) categoryId(item.category) else existing.categoryId,
                        priceCents = item.priceCents ?: existing.priceCents,
                        marketPriceCents = item.marketPriceCents ?: existing.marketPriceCents,
                        stock = if (updateStock && item.stock != null) item.stock else existing.stock,
                        externalId = item.externalId ?: existing.externalId,
                    )
                )
                updated++
            }
        }
        return Result(created, updated, skipped)
    }
}

/** Palette pastel féérique pour les catégories. */
val CATEGORY_COLORS = listOf(
    0xFFCFE5C9, 0xFFF6D5D3, 0xFFF1DDF0, 0xFFF8E7C2,
    0xFFD6E6F2, 0xFFE4DCF5, 0xFFDDEFE7, 0xFFF3E1CF,
)
