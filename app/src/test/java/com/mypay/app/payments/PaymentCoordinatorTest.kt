package com.mypay.app.payments

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PaymentCoordinatorTest {
    @Test
    fun paymentIsDisabledWhenProviderIsNotConfigured() = runBlocking {
        val coordinator = PaymentCoordinator(provider = null)

        assertFalse(coordinator.paymentsAvailable)
        assertThrows(PaymentProviderNotConfiguredException::class.java) {
            runBlocking {
                coordinator.pay(
                    PaymentRequest(
                        recipient = com.mypay.app.data.Recipient("id", "Name", "name@example.com"),
                        amountPaise = 100,
                        idempotencyKey = "test"
                    )
                )
            }
        }

        @Test
        fun paymentIsDisabledUntilProviderOnboardingIsApproved() = runBlocking {
            val unapproved = object : AuthorizedUpiProvider {
                override val onboardingApproved = false
                override suspend fun pay(request: PaymentRequest): ProviderPaymentResult =
                    error("An unapproved provider must never be called.")
            }
            val coordinator = PaymentCoordinator(unapproved)

            assertFalse(coordinator.paymentsAvailable)
            assertThrows(PaymentProviderNotConfiguredException::class.java) {
                runBlocking {
                    coordinator.pay(
                        PaymentRequest(
                            recipient = com.mypay.app.data.Recipient("id", "Name", "name@example.com"),
                            amountPaise = 100,
                            idempotencyKey = "test"
                        )
                    )
                }
            }
        }
    }
}
