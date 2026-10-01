package ir.musika.app.billing

import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import androidx.activity.result.ActivityResultRegistry
import ir.cafebazaar.poolakey.Connection
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.request.PurchaseRequest
import ir.musika.app.BuildConfig
import ir.musika.engine.Entitlement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class BillingException(val code: String) : Exception(code)

/** No persistent premium flag or guessed billing period. Bazaar's signed subscription
 * inventory is checked on foreground entry, explicit restore, and before each download. */
class BazaarBillingProvider(context: Context) : BillingProvider {
    private val app = context.applicationContext
    private val productId = BuildConfig.BAZAAR_SUBSCRIPTION_PRODUCT_ID
    private val rsaKey = BuildConfig.BAZAAR_RSA_PUBLIC_KEY.filterNot(Char::isWhitespace)
    private val mutex = Mutex()
    private val policy = VerifiedSubscriptionPolicy(productId, app.packageName)
    override val configured = productId.isNotBlank() && rsaKey.isNotBlank()

    override suspend fun restore(): Entitlement =
        if (!configured) Entitlement() else withPayment { policy.entitlement(querySubscriptions(it), System.currentTimeMillis()) }

    override suspend fun subscriptionPrice(): String? {
        if (!configured) return null
        return withPayment { payment ->
            withTimeout(15_000) {
                await<List<ir.cafebazaar.poolakey.entity.SkuDetails>> { success, failure ->
                    payment.getSubscriptionSkuDetails(listOf(productId)) {
                        getSkuDetailsSucceed(success)
                        getSkuDetailsFailed(failure)
                    }
                }.firstOrNull { it.sku == productId && it.type == "subs" }?.price
            }
        }
    }

    override suspend fun purchaseSubscription(registry: ActivityResultRegistry): PurchaseResult {
        if (!configured) return PurchaseResult.NotConfigured
        return try {
            withPayment { payment ->
                val existing = policy.entitlement(querySubscriptions(payment), System.currentTimeMillis())
                if (existing.active(System.currentTimeMillis())) {
                    return@withPayment PurchaseResult.Purchased(existing)
                }
                val payload = UUID.randomUUID().toString()
                val result = withTimeout(300_000) {
                    await<PurchaseResult> { success, _ ->
                        payment.subscribeProduct(registry, PurchaseRequest(productId, payload)) {
                            purchaseCanceled { success(PurchaseResult.Cancelled) }
                            failedToBeginFlow { success(PurchaseResult.Failed("PURCHASE_START_FAILED")) }
                            purchaseFailed { success(PurchaseResult.Failed("PURCHASE_FAILED")) }
                            purchaseSucceed { purchase ->
                                // Poolakey verifies the RSA signature. Also bind the result to this request.
                                success(if (policy.matches(purchase) && purchase.payload == payload) {
                                    PurchaseResult.Purchased(Entitlement())
                                } else PurchaseResult.Failed("INVALID_PURCHASE"))
                            }
                        }
                    }
                }
                if (result is PurchaseResult.Purchased) {
                    val restored = policy.entitlement(querySubscriptions(payment), System.currentTimeMillis())
                    if (restored.active(System.currentTimeMillis())) PurchaseResult.Purchased(restored)
                    else PurchaseResult.Failed("SUBSCRIPTION_NOT_CONFIRMED")
                } else result
            }
        } catch (e: TimeoutCancellationException) {
            PurchaseResult.Failed("BILLING_TIMEOUT")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PurchaseResult.Failed((e as? BillingException)?.code ?: "BAZAAR_UNAVAILABLE")
        }
    }

    private suspend fun querySubscriptions(payment: Payment): List<PurchaseInfo> = withTimeout(15_000) {
        await { success, failure ->
            payment.getSubscribedProducts {
                querySucceed(success)
                queryFailed(failure)
            }
        }
    }

    private suspend fun <T> withPayment(block: suspend (Payment) -> T): T =
        withContext(Dispatchers.Main.immediate) {
            mutex.withLock {
                validateConfiguration()
                val payment = Payment(app, PaymentConfiguration(SecurityCheck.Enable(rsaKey), shouldSupportSubscription = true))
                var connection: Connection? = null
                try {
                    withTimeout(15_000) {
                        await<Unit> { success, failure ->
                            connection = payment.connect {
                                connectionSucceed { success(Unit) }
                                connectionFailed(failure)
                                disconnected { failure(BillingException("BAZAAR_UNAVAILABLE")) }
                            }
                        }
                    }
                    block(payment)
                } finally {
                    // Releases the service, activity-result callbacks and Poolakey's worker thread.
                    connection?.disconnect()
                }
            }
        }

    private fun validateConfiguration() {
        try {
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(rsaKey, Base64.DEFAULT)))
        } catch (e: Exception) {
            throw BillingException("INVALID_RSA_KEY")
        }
        try {
            app.packageManager.getPackageInfo("com.farsitel.bazaar", 0)
        } catch (e: PackageManager.NameNotFoundException) {
            throw BillingException("BAZAAR_NOT_INSTALLED")
        }
    }

    private suspend fun <T> await(register: (success: (T) -> Unit, failure: (Throwable) -> Unit) -> Unit): T =
        suspendCancellableCoroutine { continuation ->
            register(
                { if (continuation.isActive) continuation.resume(it) },
                { if (continuation.isActive) continuation.resumeWithException(it) },
            )
        }
}
