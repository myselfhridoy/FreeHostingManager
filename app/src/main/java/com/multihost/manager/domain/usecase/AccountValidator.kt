package com.multihost.manager.domain.usecase

/** Pure Kotlin input rules, unit tested without Android. */
object AccountValidator {

    enum class Field { NAME, HOSTNAME, PORT, USERNAME, PASSWORD, ROOT }

    private val hostLabel = Regex("^[A-Za-z0-9]([A-Za-z0-9_-]{0,61}[A-Za-z0-9])?$")

    fun isValidHost(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        val labels = host.split('.')
        return labels.all { hostLabel.matches(it) }
    }

    fun normalizeDirectory(path: String): String {
        val parts = path.trim().split('/').filter { it.isNotEmpty() && it != "." }
        return "/" + parts.joinToString("/")
    }

    /**
     * A new password is required for new accounts, and whenever the server address, username or
     * protocol changes, so a saved password is never sent somewhere it was not entered for.
     */
    fun validate(
        name: String,
        hostname: String,
        port: String,
        username: String,
        password: String,
        rootDirectory: String,
        passwordRequired: Boolean,
    ): Map<Field, String> = buildMap {
        if (name.isBlank()) put(Field.NAME, "Enter a name")
        if (!isValidHost(hostname.trim())) {
            put(Field.HOSTNAME, "Enter a host name only, e.g. ftpupload.net")
        }
        if (port.toIntOrNull() !in 1..65535) put(Field.PORT, "Port must be 1-65535")
        if (username.isBlank()) put(Field.USERNAME, "Enter the username")
        if (username.any { it == '\r' || it == '\n' }) put(Field.USERNAME, "Line breaks are not allowed")
        if (passwordRequired && password.isEmpty()) put(Field.PASSWORD, "Enter the password")
        if (password.any { it == '\r' || it == '\n' }) put(Field.PASSWORD, "Line breaks are not allowed")
        if (rootDirectory.split('/').any { it == ".." }) put(Field.ROOT, "'..' is not allowed")
    }
}
