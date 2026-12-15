package com.privacyvault.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.privacyvault.app.R
import com.privacyvault.app.ui.components.VaultTopBar
import com.privacyvault.app.ui.util.armGuard

// =====================================================================================
//  APNI DETAILS YAHAN BADLO.
//  Jo value "" (khali) hogi, wo row About screen par dikhegi hi nahi.
// =====================================================================================
private const val DEVELOPER_NAME = "Mayank Soni"

// Developer section
private const val DEVELOPER_WEBSITE = "https://mayanksoni27.github.io/"  // poora link
private const val DEVELOPER_INSTAGRAM = ""                           // sirf username, jaise "mayank"
private const val DEVELOPER_X = "mayanksoni127"                      // sirf username, jaise "mayank"
private const val DEVELOPER_GITHUB = ""                                  // poora link
private const val DEVELOPER_TELEGRAM = ""           // poora link
private const val DEVELOPER_EMAIL = "hello.mayanksoni@gmail.com"               // sirf email

// Support section
private const val SUPPORT_BUYMEACOFFEE = ""                          // poora link, jaise "https://buymeacoffee.com/mayank"
private const val SUPPORT_PATREON = ""                               // poora link
private const val SUPPORT_UPI_ID = "mayanksoni27@upi"                        // sirf UPI ID
private const val SUPPORT_PAYPAL = "https://paypal.me/mayanksoni127"          // poora link

private class AboutLink(
    val icon: ImageVector?,
    val title: String,
    val subtitle: String,
    val uri: String,
    @DrawableRes val iconRes: Int = 0   // brand logo ho to yahan, tab icon null rakho
)

private fun String.shortLink(): String =
    removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    }
    val buildType = remember {
        if ((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) "DEBUG" else "RELEASE"
    }

    val developerLinks = buildList {
        if (DEVELOPER_WEBSITE.isNotBlank()) {
            add(AboutLink(Icons.Filled.Language, "Website", DEVELOPER_WEBSITE.shortLink(), DEVELOPER_WEBSITE))
        }
        if (DEVELOPER_INSTAGRAM.isNotBlank()) {
            add(AboutLink(Icons.Filled.CameraAlt, "Instagram", "@$DEVELOPER_INSTAGRAM", "https://instagram.com/$DEVELOPER_INSTAGRAM"))
        }
        if (DEVELOPER_GITHUB.isNotBlank()) {
            add(AboutLink(null, "GitHub", DEVELOPER_GITHUB.shortLink(), DEVELOPER_GITHUB, R.drawable.ic_brand_github))
        }
        if (DEVELOPER_X.isNotBlank()) {
            add(AboutLink(null, "X (Twitter)", "@$DEVELOPER_X", "https://x.com/$DEVELOPER_X", R.drawable.ic_brand_x))
        }
        if (DEVELOPER_TELEGRAM.isNotBlank()) {
            add(AboutLink(Icons.Filled.Send, "Telegram", DEVELOPER_TELEGRAM.shortLink(), DEVELOPER_TELEGRAM))
        }
        if (DEVELOPER_EMAIL.isNotBlank()) {
            add(AboutLink(Icons.Filled.Email, "Email", DEVELOPER_EMAIL, "mailto:$DEVELOPER_EMAIL"))
        }
    }
    val supportLinks = buildList {
        if (SUPPORT_BUYMEACOFFEE.isNotBlank()) {
            add(AboutLink(Icons.Filled.LocalCafe, "Buy Me a Coffee", SUPPORT_BUYMEACOFFEE.shortLink(), SUPPORT_BUYMEACOFFEE))
        }
        if (SUPPORT_PATREON.isNotBlank()) {
            add(AboutLink(Icons.Filled.Favorite, "Patreon", SUPPORT_PATREON.shortLink(), SUPPORT_PATREON))
        }
        if (SUPPORT_UPI_ID.isNotBlank()) {
            add(
                AboutLink(
                    Icons.Filled.AccountBalanceWallet, "UPI", SUPPORT_UPI_ID,
                    "upi://pay?pa=${Uri.encode(SUPPORT_UPI_ID)}&pn=${Uri.encode(DEVELOPER_NAME)}"
                )
            )
        }
        if (SUPPORT_PAYPAL.isNotBlank()) {
            add(AboutLink(null, "PayPal", SUPPORT_PAYPAL.shortLink(), SUPPORT_PAYPAL, R.drawable.ic_brand_paypal))
        }
    }
    val feedbackLinks = buildList {
        if (DEVELOPER_EMAIL.isNotBlank()) {
            val subject = Uri.encode("Privacy Vault feedback" + if (version.isNotBlank()) " (v$version)" else "")
            add(AboutLink(Icons.Filled.Feedback, "Send feedback", "Tell me what to improve", "mailto:$DEVELOPER_EMAIL?subject=$subject"))
        }
    }

    Scaffold(topBar = { VaultTopBar("About", onBack) }) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))

            // Avatar (naam ka pehla akshar)
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    DEVELOPER_NAME.trim().take(1).uppercase(),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "Developed by $DEVELOPER_NAME",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoChip(version)
                InfoChip(buildType)
            }

            Spacer(Modifier.height(32.dp))

            Column(Modifier.fillMaxWidth()) {
                if (developerLinks.isNotEmpty()) {
                    AboutSection("DEVELOPER", developerLinks)
                    Spacer(Modifier.height(24.dp))
                }
                if (supportLinks.isNotEmpty()) {
                    AboutSection("SUPPORT", supportLinks)
                    Spacer(Modifier.height(24.dp))
                }
                if (feedbackLinks.isNotEmpty()) {
                    AboutSection("FEEDBACK", feedbackLinks)
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun InfoChip(text: String) {
    if (text.isBlank()) return
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun AboutSection(title: String, links: List<AboutLink>) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        links.forEachIndexed { i, link ->
            AboutLinkCard(link, groupShape(i, links.size))
        }
    }
}

/** Pehla aur aakhri card bahar se bade gol, beech wale chhote gol. */
private fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val big = 22.dp
    val small = 4.dp
    val first = index == 0
    val last = index == count - 1
    return RoundedCornerShape(
        topStart = if (first) big else small,
        topEnd = if (first) big else small,
        bottomStart = if (last) big else small,
        bottomEnd = if (last) big else small
    )
}

@Composable
private fun AboutLinkCard(link: AboutLink, shape: RoundedCornerShape) {
    val ctx = LocalContext.current
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                Box(Modifier.padding(start = 14.dp, end = 6.dp)) {
                    if (link.iconRes != 0) {
                        Icon(
                            painterResource(link.iconRes), contentDescription = null,
                            modifier = Modifier.size(24.dp).padding(2.dp)
                        )
                    } else if (link.icon != null) {
                        Icon(link.icon, contentDescription = null)
                    }
                }
            },
            headlineContent = {
                Text(link.title, fontWeight = FontWeight.SemiBold)
            },
            supportingContent = { Text(link.subtitle) },
            modifier = Modifier.clickable {
                val action = if (link.uri.startsWith("mailto:", ignoreCase = true)) {
                    Intent.ACTION_SENDTO
                } else {
                    Intent.ACTION_VIEW
                }
                ctx.armGuard() // bahar jaane par vault turant lock na ho
                try {
                    ctx.startActivity(Intent(action, Uri.parse(link.uri)))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(ctx, "No app found to open ${link.title}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}
