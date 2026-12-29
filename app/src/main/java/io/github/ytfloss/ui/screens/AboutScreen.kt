package io.github.ytfloss.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ytfloss.BuildConfig
import io.github.ytfloss.security.SignatureVerifier

private const val REPO_URL = "https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-"
private const val RELEASES_URL = "$REPO_URL/releases"
private const val ISSUES_URL = "$REPO_URL/issues"

private data class OssCredit(val name: String, val role: String)

private val OSS_CREDITS = listOf(
    OssCredit("NewPipeExtractor", "Primary YouTube feed, search & stream extraction"),
    OssCredit("yt-dlp & FFmpeg", "Fallback extraction, adaptive merging & downloads"),
    OssCredit("Media3 / ExoPlayer", "HLS, DASH & progressive playback + MediaSession"),
    OssCredit("Jetpack Compose & Material 3", "Modern declarative Android UI"),
    OssCredit("Coil", "Memory & disk cached image loading"),
    OssCredit("Room & DataStore", "Local-only SQLite library & preferences"),
    OssCredit("OkHttp", "HTTPS-enforced networking & shared connection pool"),
    OssCredit("SponsorBlock, RYD & DeArrow", "Optional community video enhancements"),
    OssCredit("LRCLIB", "Synced lyrics for Music mode"),
)

@Composable
fun AboutScreen(
    crashReportsCount: Int,
    ytDlpVersion: String?,
    isCheckingUpdate: Boolean,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenChangelog: () -> Unit = {},
    onOpenCrashReports: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val formattedFingerprint = remember {
        SignatureVerifier.EXPECTED_CERT_SHA256
            .uppercase()
            .chunked(2)
            .joinToString(":")
    }
    val openUrl: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show() }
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
                text = "About YT Floss",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "hero") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "YT Floss",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • GPLv3",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Dual-engine: NewPipeExtractor ${BuildConfig.NEWPIPE_VERSION} • yt-dlp ${ytDlpVersion ?: BuildConfig.YOUTUBEDL_VERSION}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "integrity") {
                val isDebug = BuildConfig.DEBUG
                val verified = remember { SignatureVerifier.isOfficialBuild(context) }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isDebug) Icons.Outlined.Code else Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = if (isDebug || verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isDebug -> "Debug Build"
                                    verified -> "Verified Official Build"
                                    else -> "Unverified Build"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Official Release Signing Cert (SHA-256):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = formattedFingerprint,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(formattedFingerprint))
                                    Toast.makeText(context, "SHA-256 fingerprint copied", Toast.LENGTH_SHORT).show()
                                },
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy fingerprint", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item(key = "actions") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onCheckUpdates,
                                enabled = !isCheckingUpdate,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.SystemUpdateAlt, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isCheckingUpdate) "Checking…" else "Check Updates", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { openUrl(RELEASES_URL) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Releases", maxLines = 1)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { openUrl(REPO_URL) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("GitHub Repo", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { openUrl(ISSUES_URL) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Report Issue", maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        AboutActionRow(
                            icon = Icons.Outlined.History,
                            title = "Changelog",
                            subtitle = "Release history & what's new in v${BuildConfig.VERSION_NAME}",
                            onClick = onOpenChangelog,
                        )
                        AboutActionRow(
                            icon = Icons.Outlined.BugReport,
                            title = "Crash Reports",
                            subtitle = if (crashReportsCount == 0) "No local crash logs" else "$crashReportsCount local report(s)",
                            onClick = onOpenCrashReports,
                        )
                    }
                }
            }

            item(key = "privacy") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Privacy & Security Pledge", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "• No Google account required — optional encrypted WebView / cookies sign-in is strictly local-only (AES-256-GCM).\n" +
                                "• HTTPS enforced for all network traffic (loopback localhost preserved for local SponsorBlock).\n" +
                                "• Signing certificate verification blocks unofficial repackaged APKs.\n" +
                                "• Crash logs are strictly local-only and never uploaded automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp,
                        )
                    }
                }
            }

            item(key = "credits") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Open-Source Credits", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        OSS_CREDITS.forEachIndexed { idx, credit ->
                            Column(modifier = Modifier.padding(vertical = if (idx == 0) 0.dp else 5.dp)) {
                                Text(credit.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    credit.role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AboutActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
