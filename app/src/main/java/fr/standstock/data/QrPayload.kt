package fr.standstock.data

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Contenu des QR codes StandStock (format versionné "SS1").
 *
 *   SS1:P:<idArticle>   → un article du catalogue (stock suivi)
 *   SS1:T:<idGamme>     → une gamme de prix (le prix dépend du tarif du marché en cours)
 *   SS1:PRICE:<centimes>:<idCatégorie|0>:<libellé> → ancien format de gamme à prix fixe (toujours reconnu)
 *
 * Aucun QR d'article ou de gamme ne contient le prix : la même étiquette sert en marché comme en salon.
 *
 * Tout autre code-barres (EAN, Code 128…) est recherché dans les références des articles.
 * Un QR scanné est une donnée non fiable : parsing strict, bornes sur les montants et les longueurs.
 */
sealed interface ScanTarget {
    data class ProductRef(val id: Long) : ScanTarget
    data class TagRef(val id: Long) : ScanTarget
    data class PriceRef(val priceCents: Long, val categoryId: Long?, val label: String) : ScanTarget
    data class Reference(val code: String) : ScanTarget
}

object QrPayload {
    private const val PREFIX = "SS1:"
    private const val MAX_CENTS = 1_000_000L // 10 000 €
    private val REF_PATTERN = Regex("[A-Za-z0-9._/-]{1,64}")

    fun product(p: Product) = "${PREFIX}P:${p.id}"

    fun tag(t: PriceTag) = "${PREFIX}T:${t.id}"

    @Suppress("unused") // ancien format à prix fixe, conservé pour référence
    fun fixedPrice(t: PriceTag) =
        "${PREFIX}PRICE:${t.priceCents}:${t.categoryId ?: 0}:" + URLEncoder.encode(t.label.take(40), "UTF-8")

    fun parse(raw: String): ScanTarget? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > 300) return null
        if (!text.startsWith(PREFIX)) {
            return if (REF_PATTERN.matches(text)) ScanTarget.Reference(text) else null
        }
        val parts = text.removePrefix(PREFIX).split(":", limit = 4)
        return when (parts.firstOrNull()) {
            "P" -> parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 }?.let { ScanTarget.ProductRef(it) }
            "T" -> parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 }?.let { ScanTarget.TagRef(it) }
            "PRICE" -> {
                val cents = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it in 1..MAX_CENTS } ?: return null
                val cat = parts.getOrNull(2)?.toLongOrNull()?.takeIf { it > 0 }
                val label = parts.getOrNull(3)
                    ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                    ?.filter { !it.isISOControl() }?.take(40)?.trim()
                    .orEmpty()
                ScanTarget.PriceRef(cents, cat, label.ifBlank { "Article à ${Money.fmt(cents)}" })
            }
            else -> null
        }
    }
}
