package io.github.ytfloss.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.ytfloss.security.YouTubeAccountState
import io.github.ytfloss.security.YouTubeCookieStore
import io.github.ytfloss.ui.viewmodel.AccountSyncState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val YOUTUBE_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F"

private val ALLOWED_WEBVIEW_BASE_HOSTS = setOf(
    "google.com",
    "youtube.com",
    "gstatic.com",
    "googleapis.com",
    "googleusercontent.com",
    "youtu.be",
)

private fun isAllowedAuthUrl(uri: Uri?): Boolean {
    if (uri == null) return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    return ALLOWED_WEBVIEW_BASE_HOSTS.any { base -> host == base || host.endsWith(".$base") }
}

private fun extractWebViewYouTubeCookieHeader(): String {
    val cm = CookieManager.getInstance()
    cm.flush()
    val rootYtCookies = cm.getCookie("https://youtube.com").orEmpty()
    val mYtCookies = cm.getCookie("https://m.youtube.com").orEmpty()
    val ytCookies = cm.getCookie("https://www.youtube.com").orEmpty()
    val byName = linkedMapOf<String, String>()
    fun merge(raw: String) {
        raw.split(";").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = pair.substring(0, eq).trim()
                val v = pair.substring(eq + 1).trim()
                if (k.isNotBlank() && v.isNotBlank()) byName[k] = v
            }
        }
    }
    merge(rootYtCookies)
    merge(mYtCookies)
    merge(ytCookies)
    return byName.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

private fun extractWebViewNetscapeCookies(): String {
    val cm = CookieManager.getInstance()
    cm.flush()
    val domains = listOf(
        "https://www.youtube.com" to ".youtube.com",
        "https://m.youtube.com" to ".youtube.com",
        "https://youtube.com" to ".youtube.com",
        "https://accounts.google.com" to ".google.com",
    )
    val seen = linkedSetOf<String>()
    return buildString {
        appendLine("# Netscape HTTP Cookie File")
        appendLine("# Exported locally from YT Floss WebView")
        for ((url, domain) in domains) {
            val raw = cm.getCookie(url).orEmpty()
            raw.split(";").forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val name = pair.substring(0, eq).trim()
                    val value = pair.substring(eq + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        val key = "$domain|$name"
                        if (seen.add(key)) {
                            appendLine("$domain\tTRUE\t/\tTRUE\t0\t$name\t$value")
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AccountSignInScreen(
    accountState: YouTubeAccountState,
    accountSyncState: AccountSyncState = AccountSyncState(),
    accountSyncEnabled: Boolean = true,
    onAccountSyncEnabledChanged: (Boolean) -> Unit = {},
    onSyncNow: () -> Unit = {},
    onBack: () -> Unit,
    onSaveCookiesRaw: (raw: String, methodLabel: String) -> Boolean,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(if (accountState.isSignedIn) 1 else 0) }
    var cookiesDraft by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoadingPage by remember { mutableStateOf(true) }
    var sessionDetected by remember { mutableStateOf(false) }

    val importFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                cookiesDraft = content
                val ok = onSaveCookiesRaw(content, "Cookies File")
                if (ok) cookiesDraft = ""
            } else {
                Toast.makeText(context, "Could not read cookie file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "YouTube Account",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (selectedTab == 0) {
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Reload login page")
                }
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Google Sign-In") },
                icon = { Icon(Icons.Outlined.AccountCircle, null, modifier = Modifier.size(18.dp)) },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Cookies") },
                icon = { Icon(Icons.Outlined.Cookie, null, modifier = Modifier.size(18.dp)) },
            )
        }

        if (selectedTab == 0) {
            if (isLoadingPage) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Surface(
                color = if (sessionDetected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (sessionDetected) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (sessionDetected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (sessionDetected) {
                            "Signed in detected! Tap Save Session."
                        } else {
                            "Sign in below, then tap Save Session."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val netscape = extractWebViewNetscapeCookies()
                            val saved = onSaveCookiesRaw(netscape, "Google WebView")
                            if (saved) {
                                onBack()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("Save Session")
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        WebView(ctx).apply {
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                allowFileAccess = false
                                allowContentAccess = false
                                setSupportMultipleWindows(false)
                                @Suppress("DEPRECATION")
                                savePassword = false
                                @Suppress("DEPRECATION")
                                saveFormData = false
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    return !isAllowedAuthUrl(request?.url)
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoadingPage = true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoadingPage = false
                                    val header = extractWebViewYouTubeCookieHeader()
                                    val parsed = YouTubeCookieStore.parseCookieHeader(header)
                                    sessionDetected = YouTubeCookieStore.hasYouTubeAuthCookies(parsed)
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    val header = extractWebViewYouTubeCookieHeader()
                                    val parsed = YouTubeCookieStore.parseCookieHeader(header)
                                    sessionDetected = YouTubeCookieStore.hasYouTubeAuthCookies(parsed)
                                }
                            }
                            loadUrl(YOUTUBE_LOGIN_URL)
                            webViewRef = this
                        }
                    },
                )
            }

            DisposableEffect(Unit) {
                onDispose {
                    webViewRef?.apply {
                        stopLoading()
                        destroy()
                    }
                    webViewRef = null
                }
            }
        } else {
            val dateFmt = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "status") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (accountState.isSignedIn) Icons.Outlined.CheckCircle else Icons.Outlined.AccountCircle,
                                    contentDescription = null,
                                    tint = if (accountState.isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        accountState.isSignedIn && accountSyncState.accountName.isNotBlank() -> {
                                            val h = if (accountSyncState.accountHandle.isNotBlank()) " (${accountSyncState.accountHandle})" else ""
                                            "${accountSyncState.accountName}$h"
                                        }
                                        accountState.isSignedIn -> "Signed In"
                                        else -> "Not Signed In"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            if (accountState.isSignedIn) {
                                val updated = if (accountState.updatedAtMs > 0L) dateFmt.format(Date(accountState.updatedAtMs)) else "Saved"
                                Text(
                                    text = "Method: ${accountState.methodLabel} • ${accountState.cookieCount} cookies • $updated",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (accountState.hasAuthCookies) {
                                        "Authenticated session cookies active (NewPipe & yt-dlp)."
                                    } else {
                                        "Cookie list saved (no SID/SAPISID session cookie detected)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (accountState.hasAuthCookies) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(10.dp))
                                if (accountState.hasAuthCookies) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Sync recommendations, history & playlists",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Switch(
                                            checked = accountSyncEnabled,
                                            onCheckedChange = onAccountSyncEnabledChanged,
                                        )
                                    }
                                    if (accountSyncState.lastSummary.isNotBlank() || accountSyncState.lastSyncedAtMs > 0L) {
                                        val syncTime = if (accountSyncState.lastSyncedAtMs > 0L) {
                                            " (${dateFmt.format(Date(accountSyncState.lastSyncedAtMs))})"
                                        } else ""
                                        Text(
                                            text = "Last sync: ${accountSyncState.lastSummary.ifBlank { "Done" }}$syncTime",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!accountSyncState.errorMessage.isNullOrBlank()) {
                                        Text(
                                            text = accountSyncState.errorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = onSyncNow,
                                        enabled = !accountSyncState.isSyncing,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        if (accountSyncState.isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Syncing YouTube Data…")
                                        } else {
                                            Icon(Icons.Outlined.Sync, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Sync Playlists, History & Recs")
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                OutlinedButton(
                                    onClick = onSignOut,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Logout, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign Out & Wipe Cookies")
                                }
                            } else {
                                Text(
                                    text = "Optional: sign in via Google WebView or import cookies.txt to access age-restricted videos, member content, and higher yt-dlp reliability.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item(key = "privacy_notice") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Security & Privacy Notice", style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "• Encrypted on-device with Android Keystore (AES-256-GCM) in no-backup storage.\n" +
                                    "• Never logged, never included in crash reports or backups, and only sent over HTTPS to YouTube/yt-dlp.\n" +
                                    "• Automated extraction with a personal account carries a small risk of temporary rate-limits — consider using a secondary account if preferred.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }

                item(key = "cookie_input") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Import or Paste Cookies", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Supports Netscape cookies.txt, JSON export (Cookie-Editor / EditThisCookie), or raw HTTP Cookie header.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = cookiesDraft,
                                onValueChange = { cookiesDraft = it },
                                label = { Text("Paste cookies here") },
                                placeholder = { Text("# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t0\tSAPISID\t...") },
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                minLines = 5,
                                maxLines = 10,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text.orEmpty()
                                        if (pasted.isNotBlank()) {
                                            cookiesDraft = pasted
                                        } else {
                                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.ContentPaste, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Paste", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        importFileLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import File", maxLines = 1)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (onSaveCookiesRaw(cookiesDraft, "Cookies Paste")) {
                                        cookiesDraft = ""
                                    }
                                },
                                enabled = cookiesDraft.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Save & Encrypt Cookies")
                            }
                        }
                    }
                }
            }
        }
    }
}
