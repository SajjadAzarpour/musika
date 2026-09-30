package ir.musika.app.resolver

import android.annotation.SuppressLint
import android.webkit.*
import android.widget.FrameLayout
import android.net.http.SslError
import ir.musika.engine.NetworkScope
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

sealed interface BrowserResolution {
    data class Link(val url: String,val sourcePage: String): BrowserResolution
    data class NeedsUser(val reason: String): BrowserResolution
}

/** Foreground-only, visible helper. NOT a general browser, captcha solver or JS plugin loader. */
class BrowserButtonResolver {
    companion object { private val oneBrowser=Mutex() }
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun resolve(host: FrameLayout,page: String,scope: NetworkScope,clickSelector: String,resultSelector: String): BrowserResolution =
        oneBrowser.withLock { withContext(Dispatchers.Main.immediate) {
            require(clickSelector.length in 1..256 && resultSelector.length in 1..256)
            scope.requireAllowed(page)
            val result=CompletableDeferred<BrowserResolution>()
            val web=WebView(host.context)
            fun accept(raw: String) {
                if(result.isCompleted) return
                if(raw.startsWith("blob:")) { result.complete(BrowserResolution.NeedsUser("BLOB_NOT_SUPPORTED"));return }
                val target=runCatching { page.toHttpUrl().resolve(raw)?.toString() }.getOrNull() ?: return
                if(runCatching { scope.requireAllowed(target,media=true) }.isSuccess)
                    result.complete(BrowserResolution.Link(target,page))
            }
            fun denied()=WebResourceResponse("text/plain","UTF-8",ByteArrayInputStream(byteArrayOf()))
            try {
                web.settings.apply {
                    javaScriptEnabled=true
                    domStorageEnabled=false
                    allowFileAccess=false;allowContentAccess=false
                    mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically=false
                    mediaPlaybackRequiresUserGesture=true
                    safeBrowsingEnabled=true
                }
                // This app does not use authenticated WebViews. Avoid a shared cross-source session.
                suspendCancellableCoroutine<Unit> { c -> CookieManager.getInstance().removeAllCookies { if(c.isActive)c.resume(Unit) } }
                CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
                web.webViewClient=object: WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView,request: WebResourceRequest): Boolean {
                        val address=request.url.toString()
                        if(runCatching { scope.requireAllowed(address,media=true) }.isFailure) return true
                        if(request.url.path?.endsWith(".mp3")==true) { accept(address);return true }
                        return false
                    }
                    override fun shouldInterceptRequest(view: WebView,request: WebResourceRequest): WebResourceResponse? =
                        if(runCatching { scope.requireAllowed(request.url.toString(),media=true) }.isSuccess) null else denied()
                    override fun onReceivedSslError(view: WebView,handler: SslErrorHandler,error: SslError) { handler.cancel() }
                    override fun onRenderProcessGone(view: WebView,detail: RenderProcessGoneDetail): Boolean {
                        result.complete(BrowserResolution.NeedsUser("RENDERER_STOPPED"));return true
                    }
                }
                web.webChromeClient=object: WebChromeClient() {
                    override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
                    override fun onGeolocationPermissionsShowPrompt(origin: String,callback: GeolocationPermissions.Callback) { callback.invoke(origin,false,false) }
                }
                web.setDownloadListener { url,_,_,_,_->accept(url) }
                host.addView(web,FrameLayout.LayoutParams(-1,-1))
                web.loadUrl(page)
                withTimeoutOrNull(10_000) {
                    while(!result.isCompleted) {
                        delay(300)
                        val script="""(() => {
                            if (document.querySelector('iframe[src*="recaptcha"],iframe[src*="hcaptcha"],.cf-turnstile')) return '__USER_REQUIRED__';
                            const button=document.querySelector(${JSONObject.quote(clickSelector)});
                            if(button && !window.__musikaClicked) { window.__musikaClicked=true; button.click(); }
                            const link=document.querySelector(${JSONObject.quote(resultSelector)});
                            return link ? (link.href || link.getAttribute('data-url') || link.src || null) : null;
                        })();"""
                        val raw=suspendCancellableCoroutine<String> { c -> web.evaluateJavascript(script) { if(c.isActive)c.resume(it) } }
                        val value=runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                        if(value=="__USER_REQUIRED__") result.complete(BrowserResolution.NeedsUser("CHALLENGE_REQUIRES_USER"))
                        else if(!value.isNullOrBlank()) accept(value)
                    }
                    result.await()
                } ?: BrowserResolution.NeedsUser("LINK_TIMEOUT")
            } finally {
                web.stopLoading();host.removeView(web);web.clearHistory();web.clearCache(true);web.destroy()
                CookieManager.getInstance().removeAllCookies(null)
            }
        } }
}
