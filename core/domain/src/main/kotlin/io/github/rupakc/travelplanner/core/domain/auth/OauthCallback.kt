package io.github.rupakc.travelplanner.core.domain.auth

import io.github.rupakc.travelplanner.core.model.auth.OauthCallbackErrors
import java.net.URI

/** What the browser handed back at the end of a social sign-in. */
sealed interface OauthCallback {
    /** The single-use handoff code to exchange. */
    data class Code(val code: String) : OauthCallback

    /** One of [OauthCallbackErrors.ALL] (anything else is folded into `bad_request`). */
    data class Error(val error: String) : OauthCallback
}

/**
 * Strict parser for the OAuth return link, carrying a bounded `code` or `error`: `https://<web host>/auth/app` (Android
 * opens it here because the site's assetlinks.json names this app) or `voyager://auth/callback` (from that page's button).
 */
object OauthCallbackLink {
    const val SCHEME = "voyager"
    const val HOST = "auth"
    const val PATH = "/callback"
    const val WEB_PATH = "/auth/app"

    /** What a sign-in asks for. The server ends it at the web address; older servers used this one directly. */
    const val REDIRECT_URI = "voyager://auth/callback"
    const val MAX_PARAM_LENGTH = 512
    private val SAFE = Regex("^[A-Za-z0-9_\\-.~]+$")

    /** The callback in [uri], or null for anything else (wrong scheme/host/path, no or oversized params, odd characters). */
    fun parse(uri: String?, webHost: String = ""): OauthCallback? {
        val parsed = parseUri(uri, webHost) ?: return null
        val params =
            parsed.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate { part ->
                part.substringBefore('=') to part.substringAfter('=', "")
            }
        val code = params["code"]
        val error = params["error"]
        return when {
            code != null -> code.takeIf { it.length <= MAX_PARAM_LENGTH && SAFE.matches(it) }?.let(OauthCallback::Code)
            error != null -> error.takeIf { it.length <= MAX_PARAM_LENGTH && SAFE.matches(it) }?.let { OauthCallback.Error(normalise(it)) }
            else -> null
        }
    }

    private fun normalise(error: String): String = if (error in OauthCallbackErrors.ALL) error else "bad_request"

    private fun parseUri(uri: String?, webHost: String): URI? {
        if (uri == null || uri.length > MAX_URI_LENGTH) return null
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
        // The whole authority is compared, so a port or user info never passes.
        val app = parsed.scheme == SCHEME && parsed.rawAuthority == HOST && parsed.rawPath == PATH
        val web =
            webHost.isNotBlank() && parsed.scheme == "https" &&
                parsed.rawAuthority.equals(webHost, ignoreCase = true) && parsed.rawPath == WEB_PATH
        return parsed.takeIf { (app || web) && it.rawFragment == null }
    }

    private const val MAX_URI_LENGTH = 1100
}
