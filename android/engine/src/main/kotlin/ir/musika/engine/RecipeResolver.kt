package ir.musika.engine

import org.jsoup.Jsoup

/**
 * No executable plugins. These recipes are reviewed Kotlin data, not arbitrary JS.
 * POST only implements a site's ordinary public link-generation form, never ads/payments/login.
 */
sealed interface ResolveStep {
    data class FollowLink(val selector: String) : ResolveStep
    data class SubmitForm(val formSelector: String, val allowedFields: Set<String>, val constants: Map<String,String> = emptyMap()) : ResolveStep
    data class ReadAudio(val selector: String = "audio[src], audio source[src], a[href]") : ResolveStep
}
class RecipeResolver(private val http: SafeHttp) {
    suspend fun resolve(track: TrackCandidate, steps: List<ResolveStep>): List<ResolvedAudio> {
        require(steps.size in 1..5)
        var response = http.get(track.pageUrl)
        for (step in steps) {
            require(response.status == 200) { "Recipe request failed" }
            val doc = Jsoup.parse(response.text(), response.finalUrl)
            when (step) {
                is ResolveStep.FollowLink -> {
                    require(step.selector.length <= 256)
                    val url = doc.selectFirst(step.selector)?.absUrl("href") ?: error("Link missing")
                    response = http.get(url)
                }
                is ResolveStep.SubmitForm -> {
                    val form = doc.selectFirst(step.formSelector) ?: error("Form missing")
                    val endpoint = form.absUrl("action").ifBlank { response.finalUrl }
                    require(java.net.URI(endpoint).host == java.net.URI(response.finalUrl).host) { "Form must stay on origin" }
                    require(form.attr("method").equals("post", ignoreCase = true)) { "Only reviewed POST forms" }
                    require(form.select("input[type=password], input[type=file]").isEmpty()) { "Sensitive forms forbidden" }
                    val fields = form.select("input[name]").filter { it.attr("name") in step.allowedFields }
                        .associate { it.attr("name") to it.attr("value") } + step.constants
                    require(fields.keys.all { it in step.allowedFields })
                    response = http.postForm(endpoint, fields, mapOf("Referer" to response.finalUrl))
                }
                is ResolveStep.ReadAudio -> return HtmlMusicSource.extractAudio(doc, track, step.selector, http.scope.allHosts)
            }
        }
        return emptyList()
    }
}
