package net.controlfix.cmptemplate.core.model

/**
 * The About sheet's content as the owner set it on the ControlFix RemoteConfig server (`GET /v1/about`), one
 * language. Every field is optional: a null field shows the text, link or logo built into the app, so the
 * sheet is complete offline, on the first start and when the owner set nothing. Only [sanitized] values are
 * ever shown: plain text of a bounded length, https links, an e-mail address, logos from the config host.
 */
data class AboutInfo(
    /** Replaces the app's name as the sheet's title. */
    val title: String? = null,
    val tagline: String? = null,
    val body: String? = null,
    /** The line above the logo ("Made by"). */
    val madeBy: String? = null,
    /** "Made by" logo for light and for dark screens (`https://<config host>/i/<sha256>`). */
    val logoLight: String? = null,
    val logoDark: String? = null,
    /** What a screen reader says for the logo. */
    val logoAlt: String? = null,
    val website: String? = null,
    val websiteLabel: String? = null,
    val email: String? = null,
    val emailLabel: String? = null,
    val privacy: String? = null,
    val privacyLabel: String? = null,
) {
    val isEmpty: Boolean get() = this == AboutInfo()

    /** The logo for the current theme, or null for the built-in one. */
    fun logo(dark: Boolean): String? = if (dark) logoDark ?: logoLight else logoLight ?: logoDark

    /**
     * Drops what must never be shown, field by field (a bad field falls back to the built-in one, the rest
     * stays): control characters and over-long texts, links that are not https (or carry a user, a password
     * or spaces), logos that are not this server's images, anything but an e-mail address as the contact.
     */
    fun sanitized(imageHost: String): AboutInfo = AboutInfo(
        title = title.text(80),
        tagline = tagline.text(120),
        body = body.text(1000, multiline = true),
        madeBy = madeBy.text(40),
        logoLight = logoLight.takeIf { it != null && isServerImage(it, imageHost) },
        logoDark = logoDark.takeIf { it != null && isServerImage(it, imageHost) },
        logoAlt = logoAlt.text(80),
        website = website.takeIf { it != null && isHttpsLink(it) },
        websiteLabel = websiteLabel.text(40),
        email = email.takeIf { it != null && EMAIL.matches(it) },
        emailLabel = emailLabel.text(40),
        privacy = privacy.takeIf { it != null && isHttpsLink(it) },
        privacyLabel = privacyLabel.text(40),
    )

    companion object {
        private val EMAIL = Regex("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]{1,63}(\\.[A-Za-z0-9-]{1,63}){0,4}\\.[A-Za-z]{2,24}$")
        private val HTTPS = Regex("^https://[A-Za-z0-9.-]{1,253}(:[0-9]{1,5})?(/[^\\s\\u0000-\\u001f\"<>\\\\^`{|}]*)?$")
        private val CONTROL = Regex("[\\u0000-\\u0008\\u000b-\\u001f\\u007f\\u202a-\\u202e\\u2066-\\u2069]")

        /** https, a host, no user or password, no spaces or control characters, at most 500 characters. */
        fun isHttpsLink(url: String): Boolean = url.length <= 500 && HTTPS.matches(url)

        /** Only the config server's own images: `https://<host>/i/<64 hex>`. */
        fun isServerImage(url: String, host: String): Boolean = Regex("^https://${Regex.escape(host)}/i/[0-9a-f]{64}$").matches(url)

        private fun String?.text(max: Int, multiline: Boolean = false): String? {
            if (this == null) return null
            val clean = replace(CONTROL, "").let { if (multiline) it else it.replace('\n', ' ') }.trim()
            return clean.takeIf { it.isNotEmpty() && it.length <= max }
        }
    }
}
