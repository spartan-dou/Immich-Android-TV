package nl.giejay.android.tv.immich.auth

/** Texts of the sign-in page, resolved by the screen that starts the server. */
data class LocalLoginPageTexts(
    val title: String,
    val serverUrl: String,
    val ssoButton: String,
    val orPassword: String,
    val email: String,
    val password: String,
    val submit: String,
    val localNetworkNotice: String,
    val ssoRedirectNotice: String,
    val tooManyAttempts: String
)

/** HTML of the page the phone signs in with. Everything shown is escaped. */
internal class LocalLoginPages(
    private val texts: LocalLoginPageTexts,
    private val signInPath: String,
) {
    fun form(hostName: String, callbackUrl: String, error: String?): String = page(
        """
        <h1>${escape(texts.title)}</h1>
        ${error?.let { "<p class=\"error\">${escape(it)}</p>" } ?: ""}
        <label>${escape(texts.serverUrl)}<input id="host" type="url" required
          value="${escape(hostName)}" placeholder="https://immich.example.com"></label>
        <form method="get" action="$signInPath/sso"
          onsubmit="this.host.value = document.getElementById('host').value">
          <input type="hidden" name="host">
          <button type="submit">${escape(texts.ssoButton)}</button>
        </form>
        <h2>${escape(texts.orPassword)}</h2>
        <form method="post" action="$signInPath" autocomplete="on"
          onsubmit="this.host.value = document.getElementById('host').value">
          <input type="hidden" name="host">
          <label>${escape(texts.email)}<input name="email" type="email" required autocomplete="username"></label>
          <label>${escape(texts.password)}
            <input name="password" type="password" required autocomplete="current-password"></label>
          <button type="submit" class="secondary">${escape(texts.submit)}</button>
        </form>
        <p class="notice">${escape(texts.localNetworkNotice)}</p>
        <p class="notice">${escape(texts.ssoRedirectNotice)}<br>
          <code>${escape(callbackUrl)}</code></p>
        """
    )

    fun tooManyAttempts(): String = message(texts.tooManyAttempts)

    fun message(message: String): String =
        page("<h1>${escape(texts.title)}</h1><p>${escape(message)}</p>")

    private fun page(body: String): String = """
        <!doctype html>
        <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <title>${escape(texts.title)}</title>
        <style>
          body { font-family: sans-serif; max-width: 420px; margin: 0 auto; padding: 24px 16px;
            background: #f5f5f5; color: #222; }
          h2 { font-size: 16px; margin-top: 32px; color: #555; }
          label { display: block; margin: 16px 0 4px; font-weight: bold; }
          input { display: block; width: 100%; box-sizing: border-box; margin-top: 4px; padding: 12px;
            font-size: 16px; border: 1px solid #bbb; border-radius: 8px; }
          button { margin-top: 16px; width: 100%; padding: 14px; font-size: 16px; border: 0; border-radius: 8px;
            background: #4250af; color: #fff; }
          button.secondary { background: #666; }
          code { word-break: break-all; }
          .error { color: #b00020; }
          .notice { margin-top: 24px; font-size: 13px; color: #666; }
        </style></head><body>$body</body></html>
    """.trimIndent()

    private fun escape(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}
