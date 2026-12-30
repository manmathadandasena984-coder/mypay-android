package com.mypay.app.payments

import com.mypay.app.data.PaymentTransaction
import com.mypay.app.data.Recipient

data class PaymentRequest(val recipient: Recipient, val amountPaise: Long, val idempotencyKey: String)

sealed interface ProviderPaymentResult {
    data class Confirmed(val transaction: PaymentTransaction) : ProviderPaymentResult
    data class Rejected(val message: String) : ProviderPaymentResult
}

interface AuthorizedUpiProvider {
    val onboardingApproved: Boolean
    suspend fun pay(request: PaymentRequest): ProviderPaymentResult
}

interface BankAccountLinkProvider {
    val onboardingApproved: Boolean
    suspend fun linkAccount(userId: String): Result<String>
}

class PaymentProviderNotConfiguredException : IllegalStateException(
    "UPI payments are unavailable until an approved provider is configured."
)

class PaymentCoordinator(private val provider: AuthorizedUpiProvider?) {
    val paymentsAvailable: Boolean
        get() = provider?.onboardingApproved == true

    suspend fun pay(request: PaymentRequest): ProviderPaymentResult {
        val approvedProvider = provider?.takeIf { it.onboardingApproved }
            ?: throw PaymentProviderNotConfiguredException()
        require(request.amountPaise > 0) { "Enter an amount greater than zero." }
        return approvedProvider.pay(request)
    }
}

class BankLinkCoordinator(private val provider: BankAccountLinkProvider?) {
    val linkingAvailable: Boolean
        get() = provider?.onboardingApproved == true

    suspend fun linkAccount(userId: String): Result<String> {
        val approvedProvider = provider?.takeIf { it.onboardingApproved }
            ?: return Result.failure(IllegalStateException("Bank linking requires an approved provider."))
        return approvedProvider.linkAccount(userId)
    }
}
