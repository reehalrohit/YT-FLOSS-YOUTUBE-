package io.github.ytfloss.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class ParsedCookie(
    val domain: String,
    val includeSubdomains: Boolean,
    val path: String = "/",
    val secure: Boolean = true,
    val expires: Long = 0L,
    val name: String,
    val value: String,
) {
    override fun toString(): String = "ParsedCookie(domain=$domain, name=$name, value=<redacted>)"
}

data class YouTubeAccountState(
    val isSignedIn: Boolean = false,
    val cookieCount: Int = 0,
    val hasAuthCookies: Boolean = false,
    val methodLabel: String = "",
    val updatedAtMs: Long = 0L,
)

@Serializable
private data class PersistedCookiePayload(
    val cookies: List<ParsedCookie> = emptyList(),
    val methodLabel: String = "",
    val updatedAtMs: Long = 0L,
)

/**
 * Local-only, Android Keystore (AES-256-GCM) encrypted cookie store for optional
 * YouTube/Google account sign-in via WebView or imported cookies.txt / JSON / header.
 *
 * Cookies are never logged, never backed up (stored in noBackupFilesDir), never included
 * in crash reports, and only sent over HTTPS to YouTube domains (or passed internally
 * to yt-dlp via a chmod-0600 runtime file).
 */
class YouTubeCookieStore(private val context: Context) {
    private val encFile = File(context.noBackupFilesDir, ENC_FILE_NAME)
    private val runtimeNetscapeFile = File(context.noBackupFilesDir, RUNTIME_COOKIES_FILE)

    private val lock = Any()

    @Volatile
    private var cachedCookies: List<ParsedCookie> = emptyList()

    @Volatile
    private var cachedYouTubeHeader: String = ""

    private val _accountState = MutableStateFlow(YouTubeAccountState())
    val accountState: StateFlow<YouTubeAccountState> = _accountState.asStateFlow()

    fun loadFromDisk() {
        synchronized(lock) {
            if (!encFile.exists()) {
                clearInMemoryLocked()
                return
            }
            val payload = runCatching {
                val rawBytes = encFile.readBytes()
                val plaintext = decryptBytes(rawBytes)
                json.decodeFromString<PersistedCookiePayload>(plaintext.toString(Charsets.UTF_8))
            }.getOrNull()

            if (payload == null || payload.cookies.isEmpty()) {
                clearInMemoryLocked()
                return
            }
            applyCookiesLocked(payload.cookies, payload.methodLabel, payload.updatedAtMs, persist = false)
        }
    }

    fun saveFromRawInput(raw: String, methodLabel: String): Result<YouTubeAccountState> {
        val parsed = parseAnyCookieInput(raw)
        if (parsed.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    "No valid YouTube/Google cookies found. Paste Netscape cookies.txt, JSON array, or Cookie header.",
                ),
            )
        }
        return saveParsedCookies(parsed, methodLabel)
    }

    fun saveParsedCookies(cookies: List<ParsedCookie>, methodLabel: String): Result<YouTubeAccountState> {
        val filtered = cookies
            .filter { isAllowedCookieDomain(it.domain) && it.name.isNotBlank() && it.value.isNotBlank() }
            .distinctBy { "${it.domain.lowercase(Locale.ROOT)}|${it.path}|${it.name}" }
        if (filtered.isEmpty()) {
            return Result.failure(IllegalArgumentException("No YouTube or Google cookies matched allowed domains."))
        }
        return synchronized(lock) {
            runCatching {
                val now = System.currentTimeMillis()
                applyCookiesLocked(filtered, methodLabel, now, persist = true)
                _accountState.value
            }
        }
    }

    fun signOut() {
        synchronized(lock) {
            clearInMemoryLocked()
            runCatching { if (encFile.exists()) encFile.delete() }
            runCatching { if (runtimeNetscapeFile.exists()) runtimeNetscapeFile.delete() }
        }
    }

    fun cookieHeaderForUrl(url: String): String? {
        val header = cachedYouTubeHeader
        if (header.isBlank()) return null
        return if (shouldAttachCookiesToUrl(url)) header else null
    }

    fun getCookieValue(name: String): String? {
        val snapshot = cachedCookies
        return snapshot.firstOrNull {
            it.name == name && it.domain.lowercase(Locale.ROOT).removePrefix(".").let { d ->
                d == "youtube.com" || d.endsWith(".youtube.com")
            }
        }?.value ?: snapshot.firstOrNull { it.name == name }?.value
    }

    fun getSapisid(): String? =
        getCookieValue("SAPISID")
            ?: getCookieValue("__Secure-3PAPISID")
            ?: getCookieValue("__Secure-1PAPISID")

    fun buildAuthorizationHeader(
        origin: String = "https://www.youtube.com",
        timestampSec: Long = System.currentTimeMillis() / 1000L,
    ): String? = buildMultiSchemeAuthorizationHeader(
        sapisid = getCookieValue("SAPISID"),
        secure1pSapisid = getCookieValue("__Secure-1PAPISID"),
        secure3pSapisid = getCookieValue("__Secure-3PAPISID"),
        origin = origin,
        timestampSec = timestampSec,
    )

    fun getRuntimeNetscapeFile(): File? {
        synchronized(lock) {
            if (cachedCookies.isEmpty()) return null
            if (!runtimeNetscapeFile.exists() || runtimeNetscapeFile.length() == 0L) {
                writeRuntimeNetscapeFileLocked(cachedCookies)
            }
            return runtimeNetscapeFile.takeIf { it.exists() && it.length() > 0L }
        }
    }

    private fun applyCookiesLocked(
        cookies: List<ParsedCookie>,
        methodLabel: String,
        updatedAtMs: Long,
        persist: Boolean,
    ) {
        cachedCookies = cookies
        cachedYouTubeHeader = buildYouTubeCookieHeader(cookies)
        if (persist) {
            val payload = PersistedCookiePayload(
                cookies = cookies,
                methodLabel = methodLabel,
                updatedAtMs = updatedAtMs,
            )
            val encrypted = encryptBytes(json.encodeToString(payload).toByteArray(Charsets.UTF_8))
            encFile.parentFile?.mkdirs()
            encFile.writeBytes(encrypted)
            lockDownFilePermissions(encFile)
        }
        writeRuntimeNetscapeFileLocked(cookies)
        _accountState.value = YouTubeAccountState(
            isSignedIn = true,
            cookieCount = cookies.size,
            hasAuthCookies = hasYouTubeAuthCookies(cookies),
            methodLabel = methodLabel,
            updatedAtMs = updatedAtMs,
        )
    }

    private fun clearInMemoryLocked() {
        cachedCookies = emptyList()
        cachedYouTubeHeader = ""
        _accountState.value = YouTubeAccountState()
    }

    private fun writeRuntimeNetscapeFileLocked(cookies: List<ParsedCookie>) {
        runCatching {
            runtimeNetscapeFile.parentFile?.mkdirs()
            runtimeNetscapeFile.writeText(toNetscapeCookiesTxt(cookies))
            lockDownFilePermissions(runtimeNetscapeFile)
        }
    }

    private fun lockDownFilePermissions(file: File) {
        runCatching {
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encryptBytes(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        // Layout: [1 byte ivLen][iv][ciphertext+tag]
        return ByteArray(1 + iv.size + ciphertext.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ciphertext, 0, this, 1 + iv.size, ciphertext.size)
        }
    }

    private fun decryptBytes(blob: ByteArray): ByteArray {
        require(blob.size > 13) { "Corrupted encrypted cookie blob" }
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen in 12..16 && blob.size > 1 + ivLen) { "Invalid IV length" }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ciphertext = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "yt_floss_cookie_aes_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENC_FILE_NAME = "yt_cookies.enc"
        private const val RUNTIME_COOKIES_FILE = "yt_cookies_runtime.txt"

        private val json = Json { ignoreUnknownKeys = true }

        private val ALLOWED_BASE_DOMAINS = setOf(
            "youtube.com",
            "google.com",
            "youtu.be",
            "googlevideo.com",
            "googleusercontent.com",
        )

        private val AUTH_COOKIE_NAMES = setOf(
            "SAPISID",
            "__Secure-3PAPISID",
            "__Secure-1PAPISID",
            "SID",
            "__Secure-1PSID",
            "__Secure-3PSID",
            "LOGIN_INFO",
        )

        fun isAllowedCookieDomain(domain: String): Boolean {
            val clean = domain.trim().lowercase(Locale.ROOT).removePrefix(".")
            if (clean.isBlank()) return false
            return ALLOWED_BASE_DOMAINS.any { base ->
                clean == base || clean.endsWith(".$base")
            }
        }

        fun shouldAttachCookiesToUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return false
            val host = runCatching { URI(trimmed).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
            return host == "youtube.com" ||
                host.endsWith(".youtube.com") ||
                host == "youtu.be"
        }

        fun hasYouTubeAuthCookies(cookies: List<ParsedCookie>): Boolean =
            cookies.any { it.name in AUTH_COOKIE_NAMES && it.value.isNotBlank() }

        /**
         * Builds the standard YouTube Web InnerTube Authorization header:
         * `SAPISIDHASH <unix_sec>_<sha1("<unix_sec> <sapisid> <origin>")>`
         */
        fun buildSapisidHashHeader(
            sapisid: String,
            origin: String = "https://www.youtube.com",
            timestampSec: Long = System.currentTimeMillis() / 1000L,
        ): String = buildSapisidHashToken("SAPISIDHASH", sapisid, origin, timestampSec)

        private fun buildSapisidHashToken(
            scheme: String,
            sapisid: String,
            origin: String,
            timestampSec: Long,
        ): String {
            val clean = sapisid.trim()
            val payload = "$timestampSec $clean $origin"
            val digest = MessageDigest.getInstance("SHA-1").digest(payload.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(it) }
            return "$scheme ${timestampSec}_$hex"
        }

        fun buildMultiSchemeAuthorizationHeader(
            sapisid: String?,
            secure1pSapisid: String?,
            secure3pSapisid: String?,
            origin: String = "https://www.youtube.com",
            timestampSec: Long = System.currentTimeMillis() / 1000L,
        ): String? {
            val parts = buildList {
                sapisid?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    add(buildSapisidHashToken("SAPISIDHASH", it, origin, timestampSec))
                }
                secure1pSapisid?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    add(buildSapisidHashToken("SAPISID1PHASH", it, origin, timestampSec))
                }
                secure3pSapisid?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    add(buildSapisidHashToken("SAPISID3PHASH", it, origin, timestampSec))
                }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
        }

        /**
         * Parses Netscape cookies.txt, Cookie-Editor/EditThisCookie JSON array,
         * or raw HTTP `Cookie:` header string, keeping only valid YouTube/Google domains.
         */
        fun parseAnyCookieInput(raw: String): List<ParsedCookie> {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return emptyList()
            val parsed = when {
                trimmed.startsWith("[") -> parseJsonCookies(trimmed)
                trimmed.contains("\t") || trimmed.contains("# Netscape") -> parseNetscapeCookies(trimmed)
                else -> parseCookieHeader(trimmed, defaultDomain = ".youtube.com")
            }
            return parsed
                .filter { isAllowedCookieDomain(it.domain) && it.name.isNotBlank() && it.value.isNotBlank() }
                .distinctBy { "${it.domain.lowercase(Locale.ROOT)}|${it.path}|${it.name}" }
        }

        fun parseNetscapeCookies(raw: String): List<ParsedCookie> {
            val out = mutableListOf<ParsedCookie>()
            raw.lineSequence().forEach { line ->
                val l = line.trim()
                if (l.isEmpty()) return@forEach
                val cleanLine = when {
                    l.startsWith("#HttpOnly_") -> l.removePrefix("#HttpOnly_")
                    l.startsWith("#") -> return@forEach
                    else -> l
                }
                val parts = cleanLine.split("\t")
                if (parts.size < 7) return@forEach
                val domain = parts[0].trim()
                val includeSub = parts[1].trim().equals("TRUE", ignoreCase = true)
                val path = parts[2].trim().ifBlank { "/" }
                val secure = parts[3].trim().equals("TRUE", ignoreCase = true)
                val expires = parts[4].trim().toLongOrNull() ?: 0L
                val name = parts[5].trim()
                val value = parts[6].trim()
                if (domain.isNotBlank() && name.isNotBlank() && value.isNotBlank()) {
                    out.add(
                        ParsedCookie(
                            domain = domain,
                            includeSubdomains = includeSub,
                            path = path,
                            secure = secure,
                            expires = expires,
                            name = name,
                            value = value,
                        ),
                    )
                }
            }
            return out
        }

        fun parseJsonCookies(raw: String): List<ParsedCookie> {
            return runCatching {
                json.parseToJsonElement(raw).jsonArray.mapNotNull { elem ->
                    val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val domain = obj["domain"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val value = obj["value"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (domain.isBlank() || name.isBlank() || value.isBlank()) return@mapNotNull null
                    val path = obj["path"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "/" }
                    val secure = runCatching { obj["secure"]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: true
                    val hostOnly = runCatching { obj["hostOnly"]?.jsonPrimitive?.booleanOrNull }.getOrNull()
                    val includeSub = if (hostOnly != null) !hostOnly else domain.startsWith(".")
                    val expires = runCatching {
                        obj["expirationDate"]?.jsonPrimitive?.doubleOrNull?.toLong()
                            ?: obj["expires"]?.jsonPrimitive?.longOrNull
                    }.getOrNull() ?: 0L
                    ParsedCookie(
                        domain = domain,
                        includeSubdomains = includeSub,
                        path = path,
                        secure = secure,
                        expires = expires,
                        name = name,
                        value = value,
                    )
                }
            }.getOrDefault(emptyList())
        }

        fun parseCookieHeader(rawHeader: String, defaultDomain: String = ".youtube.com"): List<ParsedCookie> {
            val cleaned = rawHeader.trim()
                .removePrefix("Cookie:")
                .removePrefix("cookie:")
                .trim()
            if (cleaned.isBlank()) return emptyList()
            val cleanDomain = if (defaultDomain.startsWith(".")) defaultDomain else ".$defaultDomain"
            return cleaned.split(";")
                .mapNotNull { pair ->
                    val eqIdx = pair.indexOf('=')
                    if (eqIdx <= 0) return@mapNotNull null
                    val name = pair.substring(0, eqIdx).trim()
                    val value = pair.substring(eqIdx + 1).trim()
                    if (name.isBlank() || value.isBlank()) return@mapNotNull null
                    if (name.contains('\n') || name.contains('\r') || value.contains('\n') || value.contains('\r')) {
                        return@mapNotNull null
                    }
                    ParsedCookie(
                        domain = cleanDomain,
                        includeSubdomains = true,
                        path = "/",
                        secure = true,
                        expires = 0L,
                        name = name,
                        value = value,
                    )
                }
        }

        fun buildYouTubeCookieHeader(cookies: List<ParsedCookie>): String {
            val byName = linkedMapOf<String, String>()
            // Apply google.com cookies first, then youtube.com so youtube.com takes precedence on collision
            cookies.filter {
                val d = it.domain.lowercase(Locale.ROOT).removePrefix(".")
                d == "google.com" || d.endsWith(".google.com")
            }.forEach { byName[it.name] = it.value }
            cookies.filter {
                val d = it.domain.lowercase(Locale.ROOT).removePrefix(".")
                d == "youtube.com" || d.endsWith(".youtube.com") || d == "youtu.be"
            }.forEach { byName[it.name] = it.value }
            return byName.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }

        fun toNetscapeCookiesTxt(cookies: List<ParsedCookie>): String {
            return buildString {
                appendLine("# Netscape HTTP Cookie File")
                appendLine("# Generated locally by YT Floss (encrypted at rest)")
                cookies.filter { isAllowedCookieDomain(it.domain) }.forEach { c ->
                    val domain = if (c.includeSubdomains && !c.domain.startsWith(".")) ".${c.domain}" else c.domain
                    val flag = if (c.includeSubdomains || domain.startsWith(".")) "TRUE" else "FALSE"
                    val secure = if (c.secure) "TRUE" else "FALSE"
                    val exp = if (c.expires > 0L) c.expires else 0L
                    appendLine("$domain\t$flag\t${c.path.ifBlank { "/" }}\t$secure\t$exp\t${c.name}\t${c.value}")
                }
            }
        }
    }
}
