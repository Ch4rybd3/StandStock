package fr.standstock.data

data class Category(
    val id: Long = 0,
    val name: String,
    val color: Long,          // ARGB
    val emoji: String,
    val position: Int = 0,
)

data class Product(
    val id: Long = 0,
    val sku: String = "",
    val name: String,
    val description: String = "",
    val categoryId: Long? = null,
    val priceCents: Long,
    val costCents: Long = 0,
    val stock: Int = 0,
    val lowStock: Int = 2,
    val imageName: String? = null,   // fichier dans filesDir/images
    val active: Boolean = true,
    val externalId: String? = null,  // identifiant côté site web (synchro future)
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val isOut get() = stock <= 0
    val isLow get() = stock in 1..lowStock
}

data class MarketEvent(
    val id: Long = 0,
    val name: String,
    val location: String = "",
    val date: Long = System.currentTimeMillis(),
    val notes: String = "",
)

enum class PayMethod(val label: String) { CARD("Carte"), CASH("Espèces"), OTHER("Autre") }

enum class SaleStatus(val label: String) { PAID("Payée"), CANCELLED("Annulée") }

data class SaleItem(
    val id: Long = 0,
    val saleId: Long = 0,
    val productId: Long?,
    val name: String,
    val unitPriceCents: Long,
    val qty: Int,
    val categoryName: String?,
) {
    val lineTotal get() = unitPriceCents * qty
}

data class Sale(
    val id: Long = 0,
    val createdAt: Long,
    val subtotalCents: Long,
    val discountCents: Long,
    val totalCents: Long,
    val method: PayMethod,
    val status: SaleStatus,
    val txCode: String?,
    val foreignId: String?,
    val eventId: Long?,
    val note: String?,
    val items: List<SaleItem> = emptyList(),
) {
    val itemCount get() = items.sumOf { it.qty }
}

/** Ligne du panier. productId == null pour un "montant libre". */
data class CartLine(
    val key: String,
    val productId: Long?,
    val name: String,
    val unitPriceCents: Long,
    val qty: Int,
    val categoryName: String?,
) {
    val lineTotal get() = unitPriceCents * qty
}

/**
 * Gamme de prix : un QR code générique ("Article à 5 €") pour les petites pièces
 * sans fiche individuelle. Pas de suivi de stock pour ces articles.
 */
data class PriceTag(
    val id: Long = 0,
    val label: String,
    val priceCents: Long,
    val categoryId: Long? = null,
)
