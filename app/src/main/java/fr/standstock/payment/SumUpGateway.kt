package fr.standstock.payment

import android.app.Activity
import android.app.Application
import android.content.Intent
import java.math.BigDecimal

// ─────────────────────────────────────────────────────────────────────────────
//  SEUL fichier qui dépend du SDK SumUp.
//  Si une future version du SDK déplace une classe, il suffit d'ajuster
//  les imports ci‑dessous (cf. https://github.com/sumup/sumup-android-sdk).
// ─────────────────────────────────────────────────────────────────────────────
import com.sumup.merchant.reader.api.SumUpAPI
import com.sumup.merchant.reader.api.SumUpLogin
import com.sumup.merchant.reader.api.SumUpPayment
import com.sumup.reader.sdk.api.SumUpState

object SumUpGateway {

    const val REQ_LOGIN = 4101
    const val REQ_CHECKOUT = 4102
    const val REQ_READER = 4103

    fun init(app: Application) {
        runCatching { SumUpState.init(app) }
    }

    fun isLoggedIn(): Boolean = runCatching { SumUpAPI.isLoggedIn() }.getOrDefault(false)

    fun merchantCode(): String? =
        runCatching { SumUpAPI.getCurrentMerchant()?.merchantCode }.getOrNull()

    /** Ouvre l'écran de connexion SumUp (identifiants du compte marchand). */
    fun login(activity: Activity, affiliateKey: String) {
        val login = SumUpLogin.builder(affiliateKey.trim()).build()
        SumUpAPI.openLoginActivity(activity, login, REQ_LOGIN)
    }

    fun logout() {
        runCatching { SumUpAPI.logout() }
    }

    /** Page du SDK pour appairer / vérifier le terminal (Solo, Air, Solo Lite…). */
    fun openCardReaderPage(activity: Activity) {
        SumUpAPI.openCardReaderPage(activity, REQ_READER)
    }

    /** Réveille / reconnecte le terminal avant l'encaissement pour gagner quelques secondes. */
    fun prepareForCheckout() {
        runCatching { SumUpAPI.prepareForCheckout() }
    }

    /**
     * Envoie le montant au terminal. Le résultat revient dans
     * MainActivity.onActivityResult(REQ_CHECKOUT).
     */
    fun checkout(activity: Activity, amountCents: Long, title: String, foreignId: String) {
        val payment = SumUpPayment.builder()
            .total(BigDecimal.valueOf(amountCents, 2))
            .currency(SumUpPayment.Currency.EUR)
            .title(title.take(60))
            .foreignTransactionId(foreignId) // unique, ≤ 128 caractères
            .skipSuccessScreen()             // StandStock affiche sa propre confirmation
            .build()
        SumUpAPI.checkout(activity, payment, REQ_CHECKOUT)
    }

    fun parseCheckoutResult(data: Intent?): PaymentResult {
        val extras = data?.extras
            ?: return PaymentResult(PaymentStatus.FAILED, message = "Paiement interrompu")
        val code = extras.getInt(SumUpAPI.Response.RESULT_CODE)
        val message = extras.getString(SumUpAPI.Response.MESSAGE)
        val txCode = extras.getString(SumUpAPI.Response.TX_CODE)
        return when (code) {
            SumUpAPI.Response.ResultCode.SUCCESSFUL ->
                PaymentResult(PaymentStatus.SUCCESS, txCode, message)
            SumUpAPI.Response.ResultCode.ERROR_UNKNOWN_TRANSACTION_STATUS ->
                PaymentResult(PaymentStatus.UNKNOWN, txCode, message)
            SumUpAPI.Response.ResultCode.ERROR_NOT_LOGGED_IN ->
                PaymentResult(PaymentStatus.FAILED, txCode, "Compte SumUp non connecté (voir Réglages)")
            else ->
                PaymentResult(PaymentStatus.FAILED, txCode, message ?: "Paiement refusé ou annulé")
        }
    }
}
