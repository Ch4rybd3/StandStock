package fr.standstock.payment

enum class PaymentStatus { SUCCESS, FAILED, UNKNOWN }

data class PaymentResult(
    val status: PaymentStatus,
    val transactionCode: String? = null,
    val message: String? = null,
)
