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
import ir.cafebazaar.poolakey.entity.SkuDetails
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

/** Bazaar's signed inventory is the only source of subscription ownership. */
class BazaarBillingProvider(context: Context) : BillingProvider {
    private val app = context.applicationContext
    private val productIds = BuildConfig.BAZAAR_SUBSCRIPTION_PRODUCT_IDS.split(',').map(String::trim).filter(String::isNotBlank).toSet()
    private val rsaKey = BuildConfig.BAZAAR_RSA_PUBLIC_KEY.filterNot(Char::isWhitespace)
    private val mutex = Mutex()
    private val policy = VerifiedSubscriptionPolicy(productIds, app.packageName)
    override val configured = productIds.isNotEmpty() && rsaKey.isNotBlank()

    override suspend fun restore(): Entitlement =
        if (!configured) Entitlement() else withPayment { policy.entitlement(querySubscriptions(it), System.currentTimeMillis()) }

    override suspend fun subscriptionPrices(): Map<String, String> {
        if (!configured) return emptyMap()
        return withPayment { payment ->
            withTimeout(15_000) {
                val details = await<List<SkuDetails>> { success, failure ->
                    payment.getSubscriptionSkuDetails(productIds.toList()) {
                        getSkuDetailsSucceed(success)
                        getSkuDetailsFailed(failure)
                    }
                }
                details.asSequence()
                    .filter { it.sku in productIds && it.type == "subs" && it.price.isNotBlank() }
                    .associate { it.sku to it.price }
            }
        }
    }

    override suspend fun purchaseSubscription(productId: String, registry: ActivityResultRegistry, upgradeFromProductId: String?): PurchaseResult {
        if (!configured) return PurchaseResult.NotConfigured
        if (productId !in productIds) return PurchaseResult.Failed("UNKNOWN_PRODUCT")
        val target = planForProduct(productId) ?: return PurchaseResult.Failed("UNKNOWN_PRODUCT")
        return try {
            withPayment { payment ->
                val now = System.currentTimeMillis()
                val existing = policy.entitlement(querySubscriptions(payment), now)
                val current = planForProduct(existing.productId).takeIf { existing.active(now) }
                if (!canPurchasePlan(target, current)) return@withPayment PurchaseResult.Failed("UPGRADE_REQUIRED")
                // Bind the user's separate-purchase confirmation to fresh, signed ownership.
                if (current?.productId != upgradeFromProductId) {
                    return@withPayment PurchaseResult.Failed("SUBSCRIPTION_CHANGED")
                }
                val listed = withTimeout(15_000) {
                    await<List<SkuDetails>> { success, failure ->
                        payment.getSubscriptionSkuDetails(listOf(productId)) {
                            getSkuDetailsSucceed(success)
                            getSkuDetailsFailed(failure)
                        }
                    }
                }.any { it.sku == productId && it.type == "subs" && it.price.isNotBlank() }
                if (!listed) return@withPayment PurchaseResult.Failed("PRODUCT_UNAVAILABLE")

                val payload = UUID.randomUUID().toString()
                val result = withTimeout(300_000) {
                    await<PurchaseResult> { success, _ ->
                        payment.subscribeProduct(registry, PurchaseRequest(productId, payload)) {
                            purchaseCanceled { success(PurchaseResult.Cancelled) }
                            failedToBeginFlow { success(PurchaseResult.Failed("PURCHASE_START_FAILED")) }
                            purchaseFailed { success(PurchaseResult.Failed("PURCHASE_FAILED")) }
                            purchaseSucceed { purchase ->
                                // Poolakey verifies RSA. Bind the signed response to this request as well.
                                success(if (policy.matches(purchase) && purchase.productId == productId && purchase.payload == payload) {
                                    PurchaseResult.Purchased(Entitlement())
                                } else PurchaseResult.Failed("INVALID_PURCHASE"))
                            }
                        }
                    }
                }
                if (result is PurchaseResult.Purchased) {
                    val restored = policy.entitlement(querySubscriptions(payment), System.currentTimeMillis())
                    if (restored.active(System.currentTimeMillis()) && restored.productId == productId) PurchaseResult.Purchased(restored)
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
