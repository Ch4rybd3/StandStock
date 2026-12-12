package fr.standstock.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.standstock.StandStockApp
import fr.standstock.data.BackupManager
import fr.standstock.data.CartLine
import fr.standstock.data.CatalogImporter
import fr.standstock.data.Category
import fr.standstock.data.CsvExport
import fr.standstock.data.ImageStore
import fr.standstock.data.JsonFileCatalogSource
import fr.standstock.data.MarketEvent
import fr.standstock.data.Money
import fr.standstock.data.PayMethod
import fr.standstock.data.PendingPayment
import fr.standstock.data.PriceTag
import fr.standstock.data.QrPayload
import fr.standstock.data.ScanTarget
import fr.standstock.data.ShopInfo
import fr.standstock.data.ProductSort
import fr.standstock.print.SalesReportPdf
import fr.standstock.data.Tariff
import fr.standstock.print.ReceiptOptions
import fr.standstock.print.ReceiptPdf
import java.io.File
import fr.standstock.data.Product
import fr.standstock.data.Sale
import fr.standstock.data.SalesFilter
import fr.standstock.data.Stats
import fr.standstock.data.StatsCalculator
import fr.standstock.payment.PaymentResult
import fr.standstock.payment.PaymentStatus
import fr.standstock.payment.SumUpGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Confirmation affichée après un encaissement réussi. */
data class SaleDone(val totalCents: Long, val method: PayMethod, val changeCents: Long? = null, val saleId: Long? = null)

/** Retour visuel/sonore d'un scan en caisse. */
data class ScanFeedback(val ok: Boolean, val message: String, val at: Long = System.currentTimeMillis())

data class SumUpUiState(
    val loggedIn: Boolean = false,
    val merchantCode: String? = null,
    val affiliateKey: String = "",
    val demoMode: Boolean = true,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx get() = getApplication<StandStockApp>()
    private val repo = ctx.repository
    private val prefs = ctx.prefs

    // ── Données ─────────────────────────────────────────────────────────────
    val products: StateFlow<List<Product>> = repo.version.map { repo.products() }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories: StateFlow<List<Category>> = repo.version.map { repo.categories() }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val events: StateFlow<List<MarketEvent>> = repo.version.map { repo.events() }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val priceTags: StateFlow<List<PriceTag>> = repo.version.map { repo.priceTags() }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _activeEventId = MutableStateFlow(prefs.activeEventId)
    val activeEventId: StateFlow<Long?> = _activeEventId.asStateFlow()

    /** Tarif appliqué en caisse : celui du marché/salon sélectionné (Salon par défaut). */
    val activeTariff: StateFlow<Tariff> = combine(events, _activeEventId) { ev, id ->
        ev.firstOrNull { it.id == id }?.tariff ?: Tariff.STANDARD
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Tariff.STANDARD)

    /** Quantités vendues par article, pour le tri « plus vendus ». */
    val soldByProduct: StateFlow<Map<Long, Int>> = repo.version.map { repo.soldByProduct() }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _caisseSort = MutableStateFlow(runCatching { ProductSort.valueOf(prefs.caisseSort) }.getOrDefault(ProductSort.PRICE_ASC))
    val caisseSort: StateFlow<ProductSort> = _caisseSort.asStateFlow()
    fun setCaisseSort(s: ProductSort) { prefs.caisseSort = s.name; _caisseSort.value = s }

    private val _articlesSort = MutableStateFlow(runCatching { ProductSort.valueOf(prefs.articlesSort) }.getOrDefault(ProductSort.NAME))
    val articlesSort: StateFlow<ProductSort> = _articlesSort.asStateFlow()
    fun setArticlesSort(s: ProductSort) { prefs.articlesSort = s.name; _articlesSort.value = s }

    val shopInfo: StateFlow<ShopInfo> = repo.version.map { repo.shopInfo() }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, ShopInfo())

    /** Filtre partagé par les écrans Ventes et Tableau de bord. */
    private val _filter = MutableStateFlow(SalesFilter())
    val filter: StateFlow<SalesFilter> = _filter.asStateFlow()

    val filteredSales: StateFlow<List<Sale>> = combine(repo.version, _filter) { _, f ->
        val (from, to) = f.period.range()
        repo.sales(from, to, f.eventId)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stats: StateFlow<Stats> = combine(filteredSales, products, categories) { s, p, c ->
        StatsCalculator.compute(s, p, c)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, Stats())

    // ── Panier ──────────────────────────────────────────────────────────────
    private val _cart = MutableStateFlow<List<CartLine>>(emptyList())
    val cart: StateFlow<List<CartLine>> = _cart.asStateFlow()

    private val _discount = MutableStateFlow(0L)
    val discount: StateFlow<Long> = _discount.asStateFlow()

    val subtotal get() = _cart.value.sumOf { it.lineTotal }
    val total get() = (subtotal - _discount.value).coerceAtLeast(0)

    // ── UI : messages et dialogues ─────────────────────────────────────────
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()
    fun toast(msg: String) { _messages.tryEmit(msg) }

    private val _saleDone = MutableStateFlow<SaleDone?>(null)
    val saleDone: StateFlow<SaleDone?> = _saleDone.asStateFlow()
    fun dismissSaleDone() { _saleDone.value = null }

    /** Paiement dont le statut SumUp est inconnu (réseau coupé…) : la vendeuse doit trancher. */
    private val _unknownPayment = MutableStateFlow<PaymentResult?>(null)
    val unknownPayment: StateFlow<PaymentResult?> = _unknownPayment.asStateFlow()

    /** Mode démo : simulateur de terminal. */
    private val _demoCheckout = MutableStateFlow<Long?>(null)
    val demoCheckout: StateFlow<Long?> = _demoCheckout.asStateFlow()

    private val _sumup = MutableStateFlow(SumUpUiState(affiliateKey = prefs.affiliateKey, demoMode = prefs.demoMode))
    val sumup: StateFlow<SumUpUiState> = _sumup.asStateFlow()

    private val _lastBackupAt = MutableStateFlow(prefs.lastBackupAt)
    val lastBackupAt: StateFlow<Long> = _lastBackupAt.asStateFlow()

    init {
        // Si Android a fermé l'app pendant un paiement carte, on retrouve le panier.
        prefs.pending?.let { p ->
            if (repo.saleExists(p.foreignId)) prefs.pending = null
            else { _cart.value = p.lines; _discount.value = p.discountCents }
        }
    }

    // ── Actions panier ─────────────────────────────────────────────────────
    fun qtyInCart(productId: Long) = _cart.value.firstOrNull { it.productId == productId }?.qty ?: 0

    fun addToCart(p: Product) {
        tryAddProduct(p)?.let { toast(it) }
    }

    /** Ajoute un article ; renvoie un message d'erreur, ou null si c'est bon. */
    private fun tryAddProduct(p: Product): String? {
        if (!p.active) return "« ${p.name} » est masqué en caisse"
        val inCart = qtyInCart(p.id)
        if (inCart >= p.stock) return "Plus de « ${p.name} » en stock"
        val catName = categories.value.firstOrNull { it.id == p.categoryId }?.name
        _cart.update { lines ->
            if (lines.any { it.productId == p.id }) lines.map { if (it.productId == p.id) it.copy(qty = it.qty + 1) else it }
            else lines + CartLine("p${p.id}", p.id, p.name, p.priceFor(activeTariff.value), 1, catName)
        }
        if (_sumup.value.loggedIn) SumUpGateway.prepareForCheckout()
        return null
    }

    /** Article d'une gamme de prix : les scans successifs du même QR s'additionnent. */
    private fun addPriceLine(cents: Long, label: String, categoryName: String?) {
        val key = "tag:$cents:$label"
        _cart.update { lines ->
            if (lines.any { it.key == key }) lines.map { if (it.key == key) it.copy(qty = it.qty + 1) else it }
            else lines + CartLine(key, null, label, cents, 1, categoryName)
        }
    }

    // ── Scan QR / code-barres ──────────────────────────────────────────────
    fun handleScan(raw: String): ScanFeedback {
        val target = QrPayload.parse(raw) ?: return ScanFeedback(false, "Code non reconnu")
        return when (target) {
            is ScanTarget.ProductRef -> {
                val p = products.value.firstOrNull { it.id == target.id }
                    ?: return ScanFeedback(false, "Article introuvable (étiquette d'une autre tablette ou article supprimé)")
                feedbackFor(p)
            }
            is ScanTarget.Reference -> {
                val p = products.value.firstOrNull { it.sku.isNotBlank() && it.sku.equals(target.code, ignoreCase = true) }
                    ?: return ScanFeedback(false, "Aucun article avec la référence ${target.code}")
                feedbackFor(p)
            }
            is ScanTarget.TagRef -> {
                val t = priceTags.value.firstOrNull { it.id == target.id }
                    ?: return ScanFeedback(false, "Gamme de prix introuvable (supprimée ou autre tablette)")
                val catName = t.categoryId?.let { id -> categories.value.firstOrNull { it.id == id }?.name }
                val price = t.priceFor(activeTariff.value)
                addPriceLine(price, t.label, catName)
                ScanFeedback(true, "+1 ${t.label} — ${Money.fmt(price)}")
            }
            is ScanTarget.PriceRef -> {
                val catName = target.categoryId?.let { id -> categories.value.firstOrNull { it.id == id }?.name }
                addPriceLine(target.priceCents, target.label, catName)
                ScanFeedback(true, "+1 ${target.label} — ${Money.fmt(target.priceCents)}")
            }
        }
    }

    private fun feedbackFor(p: Product): ScanFeedback =
        tryAddProduct(p)?.let { ScanFeedback(false, it) }
            ?: ScanFeedback(true, "+1 ${p.name} — ${Money.fmt(p.priceFor(activeTariff.value))}")

    fun addFreeAmount(label: String, cents: Long) {
        if (cents <= 0) return
        _cart.update { it + CartLine("free-${UUID.randomUUID()}", null, label.ifBlank { "Article divers" }, cents, 1, null) }
    }

    fun changeQty(key: String, delta: Int) {
        val line = _cart.value.firstOrNull { it.key == key } ?: return
        val newQty = line.qty + delta
        if (delta > 0 && line.productId != null) {
            val stock = products.value.firstOrNull { it.id == line.productId }?.stock ?: 0
            if (newQty > stock) { toast("Stock insuffisant ($stock disponible" + (if (stock > 1) "s" else "") + ")"); return }
        }
        _cart.update { lines ->
            if (newQty <= 0) lines.filterNot { it.key == key }
            else lines.map { if (it.key == key) it.copy(qty = newQty) else it }
        }
        clampDiscount()
    }

    fun removeLine(key: String) { _cart.update { it.filterNot { l -> l.key == key } }; clampDiscount() }

    fun clearCart() { _cart.value = emptyList(); _discount.value = 0 }

    fun setDiscount(cents: Long) { _discount.value = cents.coerceIn(0, subtotal) }
    private fun clampDiscount() { _discount.update { it.coerceIn(0, subtotal) } }

    // ── Encaissement ───────────────────────────────────────────────────────
    fun payCash(receivedCents: Long?) {
        if (_cart.value.isEmpty()) return
        val totalNow = total
        val lines = _cart.value
        val disc = _discount.value
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                repo.recordSale(lines, disc, PayMethod.CASH, null, "CASH-${UUID.randomUUID()}", _activeEventId.value)
            }
            clearCart()
            _saleDone.value = SaleDone(totalNow, PayMethod.CASH, receivedCents?.let { (it - totalNow).coerceAtLeast(0) }, id.takeIf { it > 0 })
        }
    }

    fun payOther() {
        if (_cart.value.isEmpty()) return
        val totalNow = total
        val lines = _cart.value
        val disc = _discount.value
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                repo.recordSale(lines, disc, PayMethod.OTHER, null, "OTHER-${UUID.randomUUID()}", _activeEventId.value)
            }
            clearCart()
            _saleDone.value = SaleDone(totalNow, PayMethod.OTHER, saleId = id.takeIf { it > 0 })
        }
    }

    /** Envoie le panier au terminal SumUp. Le stock n'est retiré qu'en cas de succès. */
    fun startCardPayment(activity: Activity) {
        val lines = _cart.value
        if (lines.isEmpty()) return
        val amount = total
        if (amount < 100) { toast("SumUp accepte les paiements carte à partir de 1,00 €"); return }

        val state = _sumup.value
        if (!state.demoMode && !state.loggedIn) {
            toast("Connecte d'abord le compte SumUp (Réglages → Paiement)")
            return
        }
        val foreignId = "SS-${UUID.randomUUID()}"
        prefs.pending = PendingPayment(foreignId, lines, _discount.value, _activeEventId.value)

        if (state.demoMode) { _demoCheckout.value = amount; return }

        val title = if (lines.size == 1) lines.first().name else "${lines.sumOf { it.qty }} articles"
        runCatching { SumUpGateway.checkout(activity, amount, title, foreignId) }
            .onFailure {
                prefs.pending = null
                toast("Impossible d'ouvrir SumUp : ${it.message}")
            }
    }

    /** Réponse du simulateur (mode démo). */
    fun finishDemo(success: Boolean) {
        _demoCheckout.value = null
        onCardPaymentResult(
            if (success) PaymentResult(PaymentStatus.SUCCESS, "DEMO-" + System.currentTimeMillis().toString().takeLast(6))
            else PaymentResult(PaymentStatus.FAILED, message = "Paiement refusé (simulation)")
        )
    }

    fun onCardPaymentResult(result: PaymentResult) {
        when (result.status) {
            PaymentStatus.SUCCESS -> finalizeCardSale(result.transactionCode)
            PaymentStatus.UNKNOWN -> _unknownPayment.value = result
            PaymentStatus.FAILED -> {
                prefs.pending = null
                toast(result.message ?: "Paiement non abouti — le panier est conservé")
            }
        }
    }

    /** Statut inconnu : la vendeuse a vérifié dans l'app SumUp. */
    fun resolveUnknownPayment(paid: Boolean) {
        val r = _unknownPayment.value
        _unknownPayment.value = null
        if (paid) finalizeCardSale(r?.transactionCode)
        else { prefs.pending = null; toast("Vente non enregistrée — le panier est conservé") }
    }

    private fun finalizeCardSale(txCode: String?) {
        val pending = prefs.pending ?: return
        val totalNow = (pending.lines.sumOf { it.lineTotal } - pending.discountCents).coerceAtLeast(0)
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                repo.recordSale(pending.lines, pending.discountCents, PayMethod.CARD, txCode, pending.foreignId, pending.eventId)
            }
            prefs.pending = null
            clearCart()
            _saleDone.value = SaleDone(totalNow, PayMethod.CARD, saleId = id.takeIf { it > 0 })
        }
    }

    // ── SumUp ──────────────────────────────────────────────────────────────
    fun refreshSumUpStatus(showLoginMessage: Boolean = false) {
        val logged = SumUpGateway.isLoggedIn()
        _sumup.update { it.copy(loggedIn = logged, merchantCode = if (logged) SumUpGateway.merchantCode() else null) }
        if (showLoginMessage) toast(if (logged) "Compte SumUp connecté ✓" else "Connexion SumUp annulée")
    }

    fun setAffiliateKey(key: String) { prefs.affiliateKey = key; _sumup.update { it.copy(affiliateKey = key.trim()) } }
    fun setDemoMode(on: Boolean) { prefs.demoMode = on; _sumup.update { it.copy(demoMode = on) } }

    fun sumUpLogin(activity: Activity) {
        val key = _sumup.value.affiliateKey
        if (key.isBlank()) { toast("Renseigne d'abord la clé affiliée SumUp"); return }
        runCatching { SumUpGateway.login(activity, key) }.onFailure { toast("Erreur SumUp : ${it.message}") }
    }

    fun sumUpLogout() { SumUpGateway.logout(); refreshSumUpStatus(); toast("Compte SumUp déconnecté") }

    fun openCardReader(activity: Activity) {
        if (!_sumup.value.loggedIn) { toast("Connecte d'abord le compte SumUp"); return }
        runCatching { SumUpGateway.openCardReaderPage(activity) }.onFailure { toast("Erreur SumUp : ${it.message}") }
    }

    fun prepareReader() { SumUpGateway.prepareForCheckout(); toast("Réveil du terminal…") }

    // ── Articles / catégories / marchés ────────────────────────────────────
    fun saveProduct(p: Product) = io { repo.saveProduct(p) }
    fun deleteProduct(p: Product) = io { repo.deleteProduct(p) }
    fun adjustStock(id: Long, delta: Int) = io { repo.adjustStock(id, delta, if (delta > 0) "RESTOCK" else "ADJUST") }
    suspend fun importImage(uri: Uri): String? = withContext(Dispatchers.IO) { ImageStore.import(ctx, uri) }

    fun savePriceTag(t: PriceTag) = io { repo.savePriceTag(t) }
    fun deletePriceTag(id: Long) = io { repo.deletePriceTag(id) }

    var scannerFrontCamera: Boolean
        get() = prefs.scannerFrontCamera
        set(v) { prefs.scannerFrontCamera = v }

    var labelSize: String
        get() = prefs.labelSize
        set(v) { prefs.labelSize = v }

    fun saveCategory(c: Category) = io { repo.saveCategory(c) }
    fun deleteCategory(id: Long) = io { repo.deleteCategory(id) }

    fun saveEvent(e: MarketEvent, makeActive: Boolean) = viewModelScope.launch {
        val id = withContext(Dispatchers.IO) { repo.saveEvent(e) }
        if (makeActive) setActiveEvent(id)
    }
    fun deleteEvent(id: Long) {
        if (_activeEventId.value == id) setActiveEvent(null)
        io { repo.deleteEvent(id) }
    }
    fun setActiveEvent(id: Long?) {
        prefs.activeEventId = id; _activeEventId.value = id
        // Le panier en cours suit le tarif du nouvel événement
        val tariff = events.value.firstOrNull { it.id == id }?.tariff ?: Tariff.STANDARD
        _cart.update { lines ->
            lines.map { l ->
                val p = l.productId?.let { pid -> products.value.firstOrNull { it.id == pid } }
                if (p != null) l.copy(unitPriceCents = p.priceFor(tariff)) else l
            }
        }
        clampDiscount()
    }

    // ── Boutique, tarifs, reçus ────────────────────────────────────────────
    fun saveShopInfo(s: ShopInfo) = viewModelScope.launch {
        withContext(Dispatchers.IO) { repo.saveShopInfo(s) }
        toast("Infos de la boutique enregistrées")
    }

    fun applyMarketDiscount(percent: Double, roundUp: Boolean, overwrite: Boolean) = viewModelScope.launch {
        val n = withContext(Dispatchers.IO) { repo.applyMarketDiscount(percent, roundUp, overwrite) }
        toast("Prix marché calculés pour $n article(s) et gamme(s)")
    }

    fun clearMarketPrices() = viewModelScope.launch {
        withContext(Dispatchers.IO) { repo.clearMarketPrices() }
        toast("Prix marché effacés : le prix salon s'applique partout")
    }

    /** Rapport PDF A4 paysage des ventes filtrées (jour par jour sur toute la durée du marché sélectionné). */
    suspend fun buildSalesReport(): File = withContext(Dispatchers.IO) {
        val f = _filter.value
        val event = f.eventId?.let { id -> events.value.firstOrNull { it.id == id } }
        // Pour un marché, on prend toutes ses ventes, quelle que soit la période affichée
        val sales = if (event != null) repo.sales(0, Long.MAX_VALUE, event.id) else filteredSales.value
        SalesReportPdf.write(ctx, sales, event, f.period.label, repo.shopInfo())
    }

    suspend fun loadSale(id: Long): Sale? = withContext(Dispatchers.IO) { repo.sale(id) }

    /** Génère le PDF (reçu/facture + certificats éventuels) dans le cache de l'app. */
    suspend fun buildReceipt(sale: Sale, options: ReceiptOptions): File = withContext(Dispatchers.IO) {
        val eventName = sale.eventId?.let { id -> events.value.firstOrNull { it.id == id }?.name }
        ReceiptPdf.write(ctx, sale, repo.shopInfo(), eventName, products.value, options)
    }

    fun setFilter(f: SalesFilter) { _filter.value = f }
    fun cancelSale(s: Sale) = io { repo.cancelSale(s) }.also { toast("Vente annulée, articles remis en stock") }

    // ── Sauvegarde / import / export ───────────────────────────────────────
    fun exportBackup(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { BackupManager.export(ctx, repo, uri) } }
            .onSuccess {
                prefs.lastBackupAt = System.currentTimeMillis(); _lastBackupAt.value = prefs.lastBackupAt
                toast("Sauvegarde OK : ${it.products} articles, ${it.sales} ventes, ${it.images} photos")
            }
            .onFailure { toast("Échec de la sauvegarde : ${it.message}") }
    }

    fun restoreBackup(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { BackupManager.restore(ctx, repo, uri) } }
            .onSuccess {
                clearCart(); setActiveEvent(null)
                toast("Restauration OK : ${it.products} articles, ${it.sales} ventes")
            }
            .onFailure { toast("Échec de la restauration : ${it.message}") }
    }

    fun importCatalog(uri: Uri, updateStock: Boolean) = viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val items = JsonFileCatalogSource(ctx, uri).fetch()
                CatalogImporter.merge(repo, items, updateStock)
            }
        }.onSuccess { toast("Catalogue : ${it.created} créés, ${it.updated} mis à jour, ${it.skipped} ignorés") }
            .onFailure { toast("Import impossible : ${it.message}") }
    }

    fun exportCsv(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { CsvExport.exportSales(
                ctx, uri, filteredSales.value, events.value,
                _filter.value.period.label + (_filter.value.eventId?.let { id -> " · " + (events.value.firstOrNull { it.id == id }?.name ?: "") } ?: ""),
            ) } }
            .onSuccess { toast("$it ventes exportées") }
            .onFailure { toast("Export impossible : ${it.message}") }
    }

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    companion object {
        fun fmt(c: Long) = Money.fmt(c)
    }
}
