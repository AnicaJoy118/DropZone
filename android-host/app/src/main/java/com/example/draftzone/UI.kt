package com.example.draftzone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URI


// =====================================================================
// This file is UI only. It never calls the backend.
// DropZoneHost.kt fills DropZoneUiState and handles DropZoneActions.
// =====================================================================

const val DEFAULT_SESSION_NAME = "DropZone Session"

// =====================================================================
// Colors
// =====================================================================
object DZ {
    val Navy = Color(0xFF14284B)       // main text
    val Blue = Color(0xFF1566D2)       // buttons, selected items
    val BlueDark = Color(0xFF0B4FB3)   // headings
    val BlueSoft = Color(0xFF86B6F0)   // link pills
    val Sky = Color(0xFFC9E4FB)        // panels
    val BgTop = Color(0xFF9CC9F2)      // screen background gradient
    val BgBottom = Color(0xFFE0F0FF)
    val Red = Color(0xFFE5484D)        // delete / warnings

    // Server card states
    val OffCard = Color(0xFFF4A3A3)
    val OffChip = Color(0xFFF2604F)
    val OffIcon = Color(0xFFD65A5A)
    val OnCard = Color(0xFFA9E2BA)
    val OnChip = Color(0xFF2B7A4B)
    val OnIcon = Color(0xFF1E6B3C)
}

// =====================================================================
// What the UI shows (DropZoneHost builds these from the backend)
// =====================================================================
data class UiFile(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val link: String = "",
    val savedId: String = id,
    val mimeType: String = "",
    val timestamp: String = "",
    val storagePath: String = ""
) {
    val sizeLabel: String get() = formatSize(sizeBytes)
}

data class UiLink(
    val id: String,
    val title: String,
    val url: String,
    val savedId: String = id
)

data class DropZoneUiState(
    val serverOn: Boolean = false,
    val busy: Boolean = false,                 // starting or stopping
    val serverLink: String? = null,            // null when off or no network address
    val port: Int = 8080,
    val sessionName: String = DEFAULT_SESSION_NAME,
    val sessionPassword: String = "",
    val connectedDevices: Int? = null,         // null = the backend can't tell, so it's hidden
    val files: List<UiFile> = emptyList(),     // Current Session
    val links: List<UiLink> = emptyList(),
    val savedFiles: List<UiFile> = emptyList(),
    val savedLinks: List<UiLink> = emptyList(),
    val hostUploadedFiles: List<UiFile> = emptyList(),
    val hostUploadedLinks: List<UiLink> = emptyList()
)

class DropZoneActions(
    val onStart: (name: String, password: String) -> Unit = { _, _ -> },
    val onStop: () -> Unit = {},
    val onSessionNameChange: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onFilesPicked: (List<Uri>) -> Unit = {},
    val onDownloadFile: (String, Uri) -> Unit = { _, _ -> },
    val onAddLink: (
        title: String,
        url: String,
        onResult: (String?) -> Unit
    ) -> Unit = { _, _, onResult ->
        onResult("Link sharing is unavailable.")
    },
    val onRemoveFile: (UiFile) -> Unit = {},
    val onRemoveLink: (UiLink) -> Unit = {},
    val onClearFiles: () -> Unit = {},
    val onClearLinks: () -> Unit = {},
    val onReshareFile: (UiFile) -> Unit = {},
    val onReshareLink: (UiLink) -> Unit = {},
    val onDeleteSavedFile: (UiFile) -> Unit = {},
    val onDeleteSavedLink: (UiLink) -> Unit = {},
    val onDeleteAllSavedFiles: () -> Unit = {},
    val onDeleteAllSavedLinks: () -> Unit = {}
)

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.1f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

private fun formatFileType(name: String, mimeType: String): String {
    return name.substringAfterLast(".", "")
        .uppercase()
        .ifBlank {
            mimeType.substringBefore("/").uppercase().ifBlank { "FILE" }
        }
}

private fun formatFileTimestamp(timestamp: String): String {
    if (timestamp.isBlank()) return ""

    return runCatching {
        val parser = java.text.SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss",
            java.util.Locale.US
        ).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }

        val date = parser.parse(timestamp) ?: return timestamp

        java.text.SimpleDateFormat(
            "M/d/yyyy, h:mm a",
            java.util.Locale.US
        ).format(date)
    }.getOrDefault(timestamp)
}

// =====================================================================
// Root
// =====================================================================
enum class AppScreen { Splash, Main }

@Composable
fun DropZoneApp(
    state: DropZoneUiState = DropZoneUiState(),
    actions: DropZoneActions = DropZoneActions()
) {
    var screen by rememberSaveable { mutableStateOf(AppScreen.Splash) }
    when (screen) {
        AppScreen.Splash -> SplashScreen(onFinished = { screen = AppScreen.Main })
        AppScreen.Main -> MainScaffold(state, actions)
    }
}

// =====================================================================
// Small helpers
// =====================================================================
private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share link"))
}

@Composable
private fun rememberLinkCopier(): (String) -> Unit {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    return { text ->
        if (text.isBlank()) {
            Toast.makeText(context, "Turn on sharing to get a link", Toast.LENGTH_SHORT).show()
        } else {
            clipboard.setText(AnnotatedString(text))
            Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun rememberFileDownloader(
    onDownloadFile: (String, Uri) -> Unit
): (UiFile) -> Unit {

    val context = LocalContext.current

    var pendingSavedId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/octet-stream"
        )
    ) { destinationUri ->

        val savedId = pendingSavedId
        pendingSavedId = null

        if (destinationUri != null && savedId != null) {
            onDownloadFile(savedId, destinationUri)
        }
    }

    return { file ->
        if (pendingSavedId == null) {
            pendingSavedId = file.savedId

            try {
                launcher.launch(file.name)
            } catch (e: Exception) {
                pendingSavedId = null

                Toast.makeText(
                    context,
                    "Couldn't open the file-saving dialog.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

private fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = this.drawBehind {
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
        )
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = DZ.Navy,
    unfocusedTextColor = DZ.Navy,
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedBorderColor = DZ.Blue,
    unfocusedBorderColor = DZ.Blue.copy(alpha = 0.3f),
    focusedLabelColor = DZ.Blue,
    unfocusedLabelColor = Color(0xFF64748B),
    focusedPlaceholderColor = Color(0xFF64748B),
    unfocusedPlaceholderColor = Color(0xFF64748B),
    cursorColor = DZ.Blue
)

// =====================================================================
// Shared building blocks
// =====================================================================
@Composable
fun AppBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DZ.BgTop, DZ.BgBottom))),
        content = content
    )
}

@Composable
fun AppLogo(width: Dp = 190.dp) {
    // res/drawable/logo_horizontal.png
    Image(
        painter = painterResource(R.drawable.logo_horizontal),
        contentDescription = "DropZone",
        modifier = Modifier.width(width)
    )
}

@Composable
fun AppHeader() {
    Box(Modifier.fillMaxWidth().background(Color.White)) {
        Box(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) { AppLogo() }
    }
}

@Composable
fun PageTitle(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = DZ.Navy, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, fontSize = 15.sp, color = DZ.Navy, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DZ.Navy)
}

@Composable
fun Segmented(options: List<Pair<String, ImageVector?>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(DZ.Sky, RoundedCornerShape(50))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) DZ.Blue else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (icon != null) {
                    Icon(icon, null, tint = if (on) Color.White else DZ.Blue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(label, color = if (on) Color.White else DZ.Blue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun CardBox(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE3E8EF))), shape)
            .border(1.dp, Color.White.copy(alpha = 0.7f), shape)
            .padding(14.dp),
        content = content
    )
}

@Composable
fun EmptyState(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = DZ.Navy, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, fontSize = 13.sp, color = DZ.Navy, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SharePill(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Text(
        label,
        color = if (enabled) Color.White else DZ.Navy.copy(alpha = 0.5f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (enabled) DZ.Blue
                else DZ.Sky
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

// =====================================================================
// Splash
// =====================================================================
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 1800, easing = LinearEasing))
        onFinished()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color.White, Color(0xFF6DB8F8)),
                    start = Offset.Zero,
                    end = Offset.Infinite
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // res/drawable/logo_stacked.png (cloud, DROPZONE and the tagline)
            Image(
                painter = painterResource(R.drawable.logo_stacked),
                contentDescription = "DropZone",
                modifier = Modifier.width(240.dp)
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .width(150.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFD6E9FB))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.value)
                        .fillMaxHeight()
                        .background(DZ.Blue)
                )
            }
        }
    }
}

// =====================================================================
// Main (header + tabs + bottom bar)
// =====================================================================
enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Upload("Upload", Icons.Filled.CloudUpload),
    Shared("Shared", Icons.Filled.Folder),
    Settings("Settings", Icons.Filled.Settings)
}

@Composable
fun MainScaffold(state: DropZoneUiState, actions: DropZoneActions) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var askSetup by remember { mutableStateOf(false) }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = { BottomBar(tab) { tab = it } }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                AppHeader()
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        Tab.Home -> HomeScreen(
                            state = state,
                            actions = actions,
                            onToggle = { on ->
                                if (!on) {
                                    actions.onStop()
                                } else {
                                    askSetup = true
                                }
                            },
                            onViewAll = { tab = Tab.Shared }
                        )
                        Tab.Upload -> UploadScreen(state, actions)
                        Tab.Shared -> SharedScreen(state, actions)
                        Tab.Settings -> SettingsScreen(state, actions)
                    }
                }
            }
        }

        if (askSetup) {
            SessionSetupDialog(
                name = state.sessionName,
                password = state.sessionPassword,
                intro = "Set a session password before you start sharing. Joiners must enter it to open your files and links.",
                onDismiss = { askSetup = false },
                onConfirm = { name, password ->
                    askSetup = false
                    actions.onSessionNameChange(name)
                    actions.onPasswordChange(password)
                    actions.onStart(name, password)
                }
            )
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .navigationBarsPadding()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Tab.values().forEach { t ->
            val tint = if (t == selected) DZ.Blue else DZ.Navy
            Column(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(t) }
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(30.dp))
                Text(t.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tint)
            }
        }
    }
}

// =====================================================================
// Home
// =====================================================================
@Composable
fun HomeScreen(
    state: DropZoneUiState,
    actions: DropZoneActions,
    onToggle: (Boolean) -> Unit,
    onViewAll: () -> Unit
) {
    var showQr by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ServerCard(state.serverOn, state.busy, state.sessionName, onToggle)
        QrPanel(state, onExpand = { showQr = true })
        SharedPreviewCard(state, actions, onViewAll)
    }

    if (showQr) QrDialog(state, onDismiss = { showQr = false })
}

@Composable
fun ServerCard(on: Boolean, busy: Boolean, sessionName: String, onToggle: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (on) DZ.OnCard else DZ.OffCard, shape)
            .border(1.dp, Color.White.copy(alpha = 0.6f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            if (on) "SERVER ON" else "SERVER OFF",
            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .background(if (on) DZ.OnChip else DZ.OffChip, RoundedCornerShape(50))
                .padding(vertical = 4.dp)
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (on) "You're Live!" else "Sharing is Off",
                    fontSize = 26.sp, fontWeight = FontWeight.Bold, color = DZ.Navy
                )
                Text(
                    if (on) "Your server is ready for joiners." else "Start the server to share files and links with others.",
                    fontSize = 12.sp, color = DZ.Navy
                )
                if (on) {
                    Text(
                        "Session: $sessionName",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DZ.Navy,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                if (on) Icons.Filled.Wifi else Icons.Filled.WifiOff, null,
                tint = if (on) DZ.OnIcon else DZ.OffIcon,
                modifier = Modifier.size(76.dp)
            )
        }
        Button(
            onClick = { onToggle(!on) },
            enabled = !busy,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DZ.Blue,
                disabledContainerColor = DZ.Blue.copy(alpha = 0.6f),
                disabledContentColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text("PLEASE WAIT...", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            } else {
                Icon(if (on) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(if (on) "TURN OFF" else "TURN ON", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            }
        }
    }
}

@Composable
private fun InfoPill(icon: ImageVector, text: String, onCopy: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(DZ.BlueSoft, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text, fontSize = 12.sp, color = DZ.Navy,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (onCopy != null) {
            Icon(
                Icons.Filled.ContentCopy, "Copy link", tint = Color.White,
                modifier = Modifier.size(20.dp).clickable { onCopy() }
            )
        }
    }
}

@Composable
fun QrPanel(state: DropZoneUiState, onExpand: () -> Unit) {
    val copyLink = rememberLinkCopier()
    val link = state.serverLink

    Column(
        Modifier
            .fillMaxWidth()
            .background(DZ.Sky, RoundedCornerShape(20.dp))
            .dashedBorder(DZ.Blue.copy(alpha = 0.6f), 20.dp)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.serverOn && link != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .padding(4.dp)
                        .clickable { onExpand() }
                ) { QrCode(link, Modifier.size(96.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoPill(Icons.Filled.Link, link, onCopy = { copyLink(link) })
                    state.connectedDevices?.let { InfoPill(Icons.Filled.Groups, "$it connected") }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = DZ.Blue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Join the same Wi-Fi or hotspot, then scan the QR code or enter the link.",
                    fontSize = 12.sp, color = DZ.Navy, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onExpand) {
                    Icon(Icons.Filled.OpenInFull, "Enlarge QR code", tint = DZ.Navy)
                }
            }
        } else if (state.serverOn) {
            // sharing is on, but the phone has no usable Wi-Fi / hotspot address yet
            Icon(Icons.Filled.WifiOff, null, tint = DZ.Navy, modifier = Modifier.size(64.dp))
            Text(
                "Sharing is on, but no network address was found. Connect to Wi-Fi or turn on your hotspot.",
                fontSize = 14.sp, color = DZ.Navy, textAlign = TextAlign.Center
            )
        } else {
            Icon(Icons.Filled.QrCodeScanner, null, tint = DZ.Navy, modifier = Modifier.size(84.dp))
            Text(
                "Turn on sharing to display your QR code and link.",
                fontSize = 14.sp, color = DZ.Navy, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun QrDialog(state: DropZoneUiState, onDismiss: () -> Unit) {
    val copyLink = rememberLinkCopier()
    var reveal by remember { mutableStateOf(false) }
    val link = state.serverLink

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(24.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Connect to DropZone", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = DZ.BlueDark)
            Text(
                "Scan the QR code or use the link below to join ${state.sessionName}.",
                fontSize = 12.sp, color = DZ.Navy, textAlign = TextAlign.Center
            )
            if (state.serverOn && link != null) {
                QrCode(link, Modifier.size(230.dp))
                InfoPill(Icons.Filled.Link, link, onCopy = { copyLink(link) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, tint = DZ.Blue)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Password: " + if (reveal) state.sessionPassword
                        else "\u2022".repeat(state.sessionPassword.length.coerceAtLeast(6)),
                        fontSize = 14.sp, color = DZ.Navy
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (reveal) "Hide" else "Show",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DZ.Blue,
                        modifier = Modifier.clickable { reveal = !reveal }
                    )
                }
            } else {
                Text(
                    if (state.serverOn) "No network address found. Connect to Wi-Fi or turn on your hotspot."
                    else "Your server is off. Close this and tap TURN ON to get your QR code.",
                    fontSize = 14.sp, color = DZ.Navy, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
            state.connectedDevices?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Groups, null, tint = DZ.Blue)
                    Spacer(Modifier.width(8.dp))
                    Text("$it connected", fontSize = 15.sp, color = DZ.Navy)
                }
            }
        }
    }
}

@Composable
fun SharedPreviewCard(state: DropZoneUiState, actions: DropZoneActions, onViewAll: () -> Unit) {
    val downloadFile = rememberFileDownloader(actions.onDownloadFile)
    CardBox {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Folder, null, tint = DZ.Blue, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Shared Files & Links", fontWeight = FontWeight.Bold, fontSize = 17.sp,
                color = DZ.Navy, modifier = Modifier.weight(1f)
            )
            Row(Modifier.clickable { onViewAll() }, verticalAlignment = Alignment.CenterVertically) {
                Text("View All", fontSize = 12.sp, color = DZ.Navy)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.ArrowForward, null, tint = DZ.Navy, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = DZ.Navy.copy(alpha = 0.3f))
        if (state.files.isEmpty() && state.links.isEmpty()) {
            EmptyState("No shared content yet.", "Files and links from this session will appear here.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.files.reversed().take(3).forEach { file ->
                    FileCard(
                        file = file,
                        onRemove = { actions.onRemoveFile(file) },
                        onDownload = { downloadFile(file) }
                    )
                }
                state.links.reversed().take(3 - minOf(3, state.files.size)).forEach { link ->
                    LinkCard(link, onRemove = { actions.onRemoveLink(link) })
                }
            }
        }
    }
}

// =====================================================================
// QR code drawn from the server link
// =====================================================================
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier, color: Color = Color.Black) {
    val matrix = remember(text) {
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)
    }
    Canvas(modifier) {
        val cells = matrix.width
        val cell = size.minDimension / cells
        for (x in 0 until cells) {
            for (y in 0 until cells) {
                if (matrix.get(x, y)) {
                    drawRect(
                        color = color,
                        topLeft = Offset(x * cell, y * cell),
                        size = Size(cell + 0.5f, cell + 0.5f)
                    )
                }
            }
        }
    }
}

// =====================================================================
// File and link cards (Home, Upload and Shared)
// "saved = true" is for the Saved tab: Share again + Delete.
// =====================================================================
@Composable
private fun FileTypeIcon(name: String) {
    val ext = name.substringAfterLast('.', "").lowercase()
    when (ext) {
        "pdf" -> Icon(Icons.Filled.PictureAsPdf, null, tint = DZ.Red, modifier = Modifier.size(44.dp))
        "png", "jpg", "jpeg", "gif", "webp", "heic" -> Box(
            Modifier.size(52.dp, 40.dp).background(Color(0xFF6DB8F8), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Image, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        "mp4", "mkv", "mov", "avi", "webm" -> Box(
            Modifier.size(52.dp, 40.dp).background(Color(0xFF6E8CB5), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Movie, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        else -> Icon(Icons.Filled.Description, null, tint = DZ.Blue, modifier = Modifier.size(44.dp))
    }
}

@Composable
private fun ItemMenu(
    linkText: String,
    showLinkActions: Boolean,
    removeLabel: String,
    onRemove: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null
) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val copyLink = rememberLinkCopier()

    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Filled.MoreVert,
                "More",
                tint = DZ.Navy
            )
        }

        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false }
        ) {
            if (onDownload != null) {
                DropdownMenuItem(
                    text = { Text("Download") },
                    leadingIcon = {
                        Icon(Icons.Filled.Download, null)
                    },
                    onClick = {
                        open = false
                        onDownload()
                    }
                )
            }

            if (onOpen != null) {
                DropdownMenuItem(
                    text = { Text("Open link") },
                    leadingIcon = {
                        Icon(Icons.Filled.OpenInNew, null)
                    },
                    onClick = {
                        open = false
                        onOpen()
                    }
                )
            }

            if (showLinkActions) {
                DropdownMenuItem(
                    text = { Text("Copy link") },
                    leadingIcon = {
                        Icon(Icons.Filled.ContentCopy, null)
                    },
                    onClick = {
                        open = false
                        copyLink(linkText)
                    }
                )

                DropdownMenuItem(
                    text = { Text("Share link") },
                    enabled = linkText.isNotBlank(),
                    leadingIcon = {
                        Icon(Icons.Filled.Share, null)
                    },
                    onClick = {
                        open = false
                        shareText(context, linkText)
                    }
                )
            }

            DropdownMenuItem(
                text = { Text(removeLabel) },
                leadingIcon = {
                    Icon(Icons.Filled.Delete, null)
                },
                onClick = {
                    open = false
                    onRemove()
                }
            )
        }
    }
}

@Composable
private fun StoredFileThumbnail(file: UiFile) {
    val context = LocalContext.current

    val thumbnail by produceState<ImageBitmap?>(
        initialValue = null,
        file.storagePath,
        file.mimeType
    ) {
        value = null

        if (
            file.mimeType.startsWith("image/") &&
            file.storagePath.isNotBlank()
        ) {
            value = withContext(Dispatchers.IO) {
                loadFileThumbnail(
                    context,
                    Uri.fromFile(java.io.File(file.storagePath))
                )
            }
        }
    }

    val bitmap = thumbnail

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = file.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 52.dp, height = 48.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        FileTypeIcon(file.name)
    }
}

@Composable
fun FileCard(
    file: UiFile,
    saved: Boolean = false,
    onRemove: () -> Unit,
    onReshare: () -> Unit = {},
    onDownload: () -> Unit,
    canReshare: Boolean = true
) {
    val shape = RoundedCornerShape(14.dp)
    var confirmDelete by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .background(
                Color.White.copy(alpha = 0.85f),
                shape
            )
            .border(
                1.dp,
                DZ.Blue.copy(alpha = 0.25f),
                shape
            )
            .padding(
                horizontal = 10.dp,
                vertical = 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StoredFileThumbnail(file)

        Spacer(Modifier.width(10.dp))

        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = DZ.Navy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                "${file.sizeLabel} · ${formatFileType(file.name, file.mimeType)}",
                fontSize = 11.sp,
                color = Color(0xFF475569)
            )

            if (file.timestamp.isNotBlank()) {
                Text(
                    formatFileTimestamp(file.timestamp),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = Color(0xFF475569)
                )
            }
        }

        if (saved) {
            SharePill(
                label = "Share again",
                onClick = onReshare,
                enabled = canReshare
            )

            ItemMenu(
                linkText = "",
                showLinkActions = false,
                removeLabel = "Delete Permanently",
                onRemove = { confirmDelete = true },
                onDownload = onDownload
            )
        } else {
            IconButton(onClick = onDownload) {
                Icon(
                    Icons.Filled.Download,
                    "Download file",
                    tint = DZ.Blue
                )
            }

            ItemMenu(
                linkText = "",
                showLinkActions = false,
                removeLabel = "Remove from Session",
                onRemove = onRemove,
                onDownload = onDownload
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete File Permanently?") },
            text = {
                Text(
                    "\"${file.name}\" will be permanently deleted from Saved and removed from the current session, if shared. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onRemove()
                    }
                ) {
                    Text("Delete", color = DZ.Red)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false }
                ) {
                    Text("Cancel", color = DZ.Blue)
                }
            }
        )
    }
}

@Composable
fun LinkCard(
    link: UiLink,
    saved: Boolean = false,
    onRemove: () -> Unit,
    onReshare: () -> Unit = {},
    canReshare: Boolean = true
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    var confirmDelete by remember { mutableStateOf(false) }
    val openLink = {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Can't open this link", Toast.LENGTH_SHORT).show()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.85f), shape)
            .border(1.dp, DZ.Blue.copy(alpha = 0.25f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Link, null, tint = DZ.Blue, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                link.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DZ.Navy,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                link.url, fontSize = 11.sp, color = DZ.BlueDark, textDecoration = TextDecoration.Underline,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (saved) {
            SharePill(
                label = "Share again",
                onClick = onReshare,
                enabled = canReshare
            )

            ItemMenu(
                linkText = link.url,
                showLinkActions = true,
                removeLabel = "Delete Permanently",
                onRemove = { confirmDelete = true },
                onOpen = { openLink() }
            )
        } else {
            IconButton(onClick = { openLink() }) {
                Icon(
                    Icons.Filled.OpenInNew,
                    "Open link",
                    tint = DZ.Blue
                )
            }

            ItemMenu(
                linkText = link.url,
                showLinkActions = true,
                removeLabel = "Remove from Session",
                onRemove = onRemove
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete Link Permanently?") },
            text = {
                Text(
                    "\"${link.title}\" will be permanently deleted from Saved and removed from the current session, if shared. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onRemove()
                    }
                ) {
                    Text("Delete", color = DZ.Red)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false }
                ) {
                    Text("Cancel", color = DZ.Blue)
                }
            }
        )
    }
}

// =====================================================================
// Upload (files and links)
// =====================================================================
@Composable
fun UploadScreen(state: DropZoneUiState, actions: DropZoneActions) {
    val downloadFile = rememberFileDownloader(actions.onDownloadFile)
    var mode by rememberSaveable { mutableStateOf(0) }   // 0 = files, 1 = links
    var pendingFiles by remember {
        mutableStateOf<List<Uri>>(emptyList())
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty() && state.serverOn && !state.busy) {
            pendingFiles = (pendingFiles + uris).distinct()
        }
    }

    if (pendingFiles.isNotEmpty()) {
        ShareFilesDialog(
            uris = pendingFiles,
            enabled = state.serverOn && !state.busy,
            onRemove = { uri ->
                pendingFiles = pendingFiles.filterNot { it == uri }
            },
            onAddMore = {
                picker.launch("*/*")
            },
            onConfirm = {
                val selectedFiles = pendingFiles
                pendingFiles = emptyList()

                if (state.serverOn && !state.busy) {
                    actions.onFilesPicked(selectedFiles)
                }
            },
            onDismiss = {
                pendingFiles = emptyList()
            }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageTitle("Upload Files and Links", "Add files or links to share with connected devices.")

        if (!state.serverOn) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Info, null, tint = DZ.Blue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Turn on sharing in the Home tab first, so your files and links can be shared.",
                    fontSize = 12.sp, color = DZ.Navy
                )
            }
        }

        Segmented(
            listOf("Upload Files" to Icons.Filled.Description, "Upload Links" to Icons.Filled.Link),
            selected = mode, onSelect = { mode = it }
        )

        if (mode == 0) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(DZ.Sky, RoundedCornerShape(20.dp))
                    .dashedBorder(DZ.Blue.copy(alpha = 0.6f), 20.dp)
                    .clickable(enabled = state.serverOn && !state.busy) {
                        picker.launch("*/*")
                    }
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.CloudUpload, null, tint = DZ.Navy, modifier = Modifier.size(52.dp))
                Text("Tap to Select Files", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = DZ.Navy)
                Text(
                    "Choose one or more files from your device.",
                    fontSize = 12.sp, color = DZ.Navy, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { picker.launch("*/*") },
                    enabled = state.serverOn && !state.busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DZ.Blue,
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFFB0C8DF),
                        disabledContentColor = DZ.Navy.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Filled.Upload, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Choose Files", fontWeight = FontWeight.Bold)
                }
            }

            SectionLabel("Uploaded (${state.hostUploadedFiles.size})")
            state.hostUploadedFiles.forEach { file ->
                FileCard(
                    file = file,
                    onRemove = { actions.onRemoveFile(file) },
                    onDownload = { downloadFile(file) }
                )
            }
        } else {
            AddLinkPanel(
                enabled = state.serverOn && !state.busy,
                onAddLink = actions.onAddLink
            )
            SectionLabel("Uploaded (${state.hostUploadedLinks.size})")
            state.hostUploadedLinks.forEach { link ->
                LinkCard(link, onRemove = { actions.onRemoveLink(link) })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LinkField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    icon: ImageVector,
    keyboard: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(icon, null, tint = DZ.Blue) },
        shape = RoundedCornerShape(10.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun normalizeLinkUrl(input: String): String? {
    val value = input.trim()

    if (value.isBlank()) return null

    val fullUrl = when {
        value.startsWith("https://", ignoreCase = true) ->
            "https://" + value.substring(8)

        value.startsWith("http://", ignoreCase = true) ->
            "http://" + value.substring(7)

        value.contains("://") -> return null

        else -> "https://$value"
    }

    return try {
        val uri = URI(fullUrl)

        if (
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            !uri.rawAuthority.endsWith(":") &&
            (uri.port == -1 || uri.port in 1..65535)
        ) {
            fullUrl
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }
}

@Composable
fun AddLinkPanel(
    enabled: Boolean,
    onAddLink: (String, String, (String?) -> Unit) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Color.White.copy(alpha = 0.6f),
                RoundedCornerShape(16.dp)
            )
            .border(2.dp, DZ.Blue, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Paste the link (URL):",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = DZ.Navy
        )

        LinkField(
            url,
            {
                if (!submitting) {
                    url = it
                    error = null
                }
            },
            "https://example.com",
            Icons.Filled.Link,
            KeyboardType.Uri
        )

        Text(
            "Link Title (Optional):",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = DZ.Navy
        )

        LinkField(
            title,
            { if (!submitting) title = it },
            "e.g. Research Project",
            Icons.Filled.LocalOffer
        )

        error?.let {
            Text(
                it,
                color = DZ.Red,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    url = ""
                    title = ""
                    error = null
                },
                enabled = !submitting,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DZ.Sky,
                    contentColor = DZ.Blue
                ),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Text("Clear", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = {
                    val normalizedUrl = normalizeLinkUrl(url)

                    if (url.isBlank()) {
                        error = "Please enter a URL."
                    } else if (normalizedUrl == null) {
                        error = "Please enter a valid HTTP or HTTPS URL."
                    } else {
                        submitting = true
                        error = null

                        onAddLink(
                            title.trim(),
                            normalizedUrl
                        ) { result ->
                            submitting = false

                            if (result == null) {
                                url = ""
                                title = ""
                                error = null
                            } else {
                                error = result
                            }
                        }
                    }
                },
                enabled = enabled && !submitting,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DZ.Blue,
                    contentColor = Color.White,
                    disabledContainerColor = DZ.Sky,
                    disabledContentColor = DZ.Navy.copy(alpha = 0.5f)
                ),
                modifier = Modifier.weight(1.4f).height(46.dp)
            ) {
                if (submitting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Adding...")
                } else {
                    Icon(
                        Icons.Filled.Add,
                        null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Add Link",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// =====================================================================
// Shared (Current Session / Saved, Files / Links)
// =====================================================================
@Composable
fun SharedScreen(state: DropZoneUiState, actions: DropZoneActions) {
    val downloadFile = rememberFileDownloader(actions.onDownloadFile)
    var scope by rememberSaveable { mutableStateOf(0) }   // 0 = current session, 1 = saved
    var kind by rememberSaveable { mutableStateOf(0) }    // 0 = files, 1 = links
    val saved = scope == 1
    val shownFiles = if (saved) state.savedFiles else state.files.reversed()
    val shownLinks = if (saved) state.savedLinks else state.links.reversed()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageTitle("Shared Files & Links", "Manage files and links for sharing.")
        Segmented(listOf("Current Session" to null, "Saved" to null), scope) { scope = it }

        Row(Modifier.fillMaxWidth()) {
            listOf("Files" to Icons.Filled.Description, "Links" to Icons.Filled.Link).forEachIndexed { i, (label, icon) ->
                val on = kind == i
                Column(
                    Modifier.weight(1f).clickable { kind = i },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = if (on) DZ.Blue else DZ.Navy.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            label, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            color = if (on) DZ.Blue else DZ.Navy.copy(alpha = 0.55f)
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (on) DZ.Blue else Color.White.copy(alpha = 0.6f))
                    )
                }
            }
        }

        if (kind == 0) {
            if (shownFiles.isEmpty()) {
                EmptyState(
                    if (saved) "Nothing saved yet." else "No files yet.",
                    if (saved) "Files from earlier sessions will appear here." else "Files you share in this session will appear here."
                )
            } else {
                shownFiles.forEach { file ->
                    if (saved) {
                        FileCard(
                            file = file,
                            saved = true,
                            onRemove = { actions.onDeleteSavedFile(file) },
                            onReshare = { actions.onReshareFile(file) },
                            onDownload = { downloadFile(file) },
                            canReshare = state.serverOn && !state.busy
                        )
                    } else {
                        FileCard(
                            file = file,
                            onRemove = { actions.onRemoveFile(file) },
                            onDownload = { downloadFile(file) }
                        )
                    }
                }
            }
        } else {
            if (shownLinks.isEmpty()) {
                EmptyState(
                    if (saved) "Nothing saved yet." else "No links yet.",
                    if (saved) "Links from earlier sessions will appear here." else "Links you share in this session will appear here."
                )
            } else {
                shownLinks.forEach { link ->
                    if (saved) {
                        LinkCard(
                            link = link,
                            saved = true,
                            onRemove = { actions.onDeleteSavedLink(link) },
                            onReshare = { actions.onReshareLink(link) },
                            canReshare = state.serverOn && !state.busy
                        )
                    } else {
                        LinkCard(link, onRemove = { actions.onRemoveLink(link) })
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// =====================================================================
// Settings
// =====================================================================
private enum class SettingsDialog {
    ClearFiles, ClearLinks, DeleteAllSavedFiles, DeleteAllSavedLinks, Team, Help
}

private val teamMembers = listOf(
    "Diane G. Cleofe\nAndroid Host App",
    "Angelica Joy G. Bautista\nBackend & HTTP Server",
    "Rheigne Ysabel M. Abril\nJoiner Website"
)

@Composable
fun SettingsScreen(state: DropZoneUiState, actions: DropZoneActions) {
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val usedBytes = state.savedFiles.sumOf { it.sizeBytes }
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PageTitle("Settings", "Manage your storage and app information.")

        // ---------- Storage ----------
        SettingsCard("Storage", Icons.Filled.Storage) {
            SettingsRow(
                Icons.Filled.Folder, "Saved file storage",
                "${formatSize(usedBytes)}  \u00B7  ${state.savedFiles.size} ${if (state.savedFiles.size == 1) "file" else "files"}"
            )
            SettingsRow(
                Icons.Filled.Info, "Saved items",
                "${state.savedFiles.size} files  \u00B7  ${state.savedLinks.size} links"
            )
            SettingsRow(
                Icons.Filled.Delete, "Remove all shared files",
                enabled = state.serverOn && !state.busy && state.files.isNotEmpty(),
                titleColor = DZ.Red,
                onClick = { dialog = SettingsDialog.ClearFiles }
            )
            SettingsRow(
                Icons.Filled.Delete, "Remove all shared links",
                enabled = state.serverOn && !state.busy && state.links.isNotEmpty(),
                titleColor = DZ.Red,
                onClick = { dialog = SettingsDialog.ClearLinks }
            )
            SettingsRow(
                Icons.Filled.Delete, "Delete all saved files",
                "Permanently delete from storage",
                enabled = !state.busy && state.savedFiles.isNotEmpty(),
                titleColor = DZ.Red,
                onClick = { dialog = SettingsDialog.DeleteAllSavedFiles }
            )
            SettingsRow(
                Icons.Filled.Delete, "Delete all saved links",
                "Permanently delete from storage",
                enabled = !state.busy && state.savedLinks.isNotEmpty(),
                titleColor = DZ.Red,
                onClick = { dialog = SettingsDialog.DeleteAllSavedLinks }
            )
        }

        // ---------- About ----------
        SettingsCard("About", Icons.Filled.Info) {
            SettingsRow(Icons.Filled.Info, "App version", "DropZone v$version")
            SettingsRow(Icons.Filled.Groups, "Team", "See who made DropZone", onClick = { dialog = SettingsDialog.Team })
            SettingsRow(Icons.Filled.Link, "Help", "How to use DropZone", onClick = { dialog = SettingsDialog.Help })
        }
        Spacer(Modifier.height(8.dp))
    }

    when (dialog) {
        SettingsDialog.ClearFiles -> ConfirmDialog(
            title = "Remove all shared files?",
            message = "This removes ${state.files.size} ${if (state.files.size == 1) "file" else "files"} from the current session. Your saved files will be kept.",
            confirmText = "Remove",
            onConfirm = {
                actions.onClearFiles()
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.ClearLinks -> ConfirmDialog(
            title = "Remove all shared links?",
            message = "This removes ${state.links.size} ${if (state.links.size == 1) "link" else "links"} from the current session. Your saved links will be kept.",
            confirmText = "Remove",
            onConfirm = {
                actions.onClearLinks()
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.DeleteAllSavedFiles -> ConfirmDialog(
            title = "Delete all saved files?",
            message = "This permanently deletes ${state.savedFiles.size} ${if (state.savedFiles.size == 1) "file" else "files"} from DropZone storage and removes their copies from the current session. This action cannot be undone.",
            confirmText = "Delete",
            onConfirm = {
                actions.onDeleteAllSavedFiles()
                dialog = null
            },
            onDismiss = { dialog = null }
        )

        SettingsDialog.DeleteAllSavedLinks -> ConfirmDialog(
            title = "Delete all saved links?",
            message = "This permanently deletes ${state.savedLinks.size} ${if (state.savedLinks.size == 1) "link" else "links"} from DropZone storage and removes their copies from the current session. This action cannot be undone.",
            confirmText = "Delete",
            onConfirm = {
                actions.onDeleteAllSavedLinks()
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.Team -> InfoDialog(
            title = "Team",
            lines = teamMembers,
            onDismiss = { dialog = null }
        )
        SettingsDialog.Help -> InfoDialog(
            title = "How to use DropZone",
            lines = listOf(
                "1. Turn on sharing in the Home tab and set a session password.",
                "2. Add files or links in the Upload tab.",
                "3. Connect other devices to the same Wi-Fi network or hotspot.",
                "4. Share the QR code or session link and password with Joiners.",
                "5. Joiners can upload and access files and links through their web browsers.",
                "6. Turn off sharing when the session is finished."
            ),
            onDismiss = { dialog = null }
        )
        null -> {}
    }
}

@Composable
private fun SettingsCard(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.9f), shape)
            .border(1.dp, Color.White, shape)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = DZ.Blue, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = DZ.Navy)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = DZ.Blue.copy(alpha = 0.25f))
        content()
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    titleColor: Color = DZ.Navy,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tone = if (enabled) 1f else 0.45f
        Icon(icon, null, tint = titleColor.copy(alpha = tone), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = titleColor.copy(alpha = tone))
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = DZ.Navy.copy(alpha = tone))
        }
        if (onClick != null) {
            Text("\u203A", fontSize = 22.sp, color = DZ.Navy.copy(alpha = tone))
        }
    }
}

@Composable
private fun SessionSetupDialog(
    name: String,
    password: String,
    intro: String?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, password: String) -> Unit
) {
    var nameText by remember { mutableStateOf(if (name == DEFAULT_SESSION_NAME) "" else name) }
    var passwordText by remember { mutableStateOf(password) }
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Session details", fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    intro ?: "Joiners must enter the password to open your files and links.",
                    fontSize = 12.sp,
                    color = DZ.Navy
                )
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Session name (optional)") },
                    placeholder = { Text(DEFAULT_SESSION_NAME) },
                    singleLine = true,
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passwordText,
                    onValueChange = { passwordText = it },
                    label = { Text("Session password") },
                    singleLine = true,
                    colors = fieldColors(),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (show) "Hide" else "Show",
                        color = DZ.Blue, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clickable { show = !show }
                    )
                    Text(
                        "Generate",
                        color = DZ.Blue, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            passwordText = (100000..999999).random().toString()
                            show = true
                        }
                    )
                }
                error?.let { Text(it, color = DZ.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (passwordText.length < 4) {
                    error = "Use at least 4 characters for the password"
                } else {
                    onConfirm(nameText.trim().ifBlank { DEFAULT_SESSION_NAME }, passwordText)
                }
            }) { Text("Save", color = DZ.Blue, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Navy) } }
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text(title, fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText, color = DZ.Red, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Navy) } }
    )
}

@Composable
private fun InfoDialog(title: String, lines: List<String>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                color = DZ.Navy
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                lines.forEach { line ->
                    if (title == "Team") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = line.substringBefore("\n"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = DZ.Navy
                            )
                            Text(
                                text = line.substringAfter("\n", ""),
                                fontSize = 13.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    } else {
                        Text(
                            text = line,
                            fontSize = 14.sp,
                            color = DZ.Navy
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    "OK",
                    color = DZ.Blue,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

private data class SelectedFileInfo(
    val name: String,
    val size: Long?,
    val type: String,
    val mimeType: String
)

private fun readSelectedFileInfo(
    context: Context,
    uri: Uri
): SelectedFileInfo {
    var name = uri.lastPathSegment ?: "Selected file"
    var size: Long? = null

    val resolver = context.contentResolver

    runCatching {
        resolver.query(
            uri,
            arrayOf(
                OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE
            ),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(
                    OpenableColumns.DISPLAY_NAME
                )

                val sizeIndex = cursor.getColumnIndex(
                    OpenableColumns.SIZE
                )

                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    name = cursor.getString(nameIndex)
                }

                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                        .takeIf { it >= 0 }
                }
            }
        }
    }

    val mimeType = runCatching {
        resolver.getType(uri)
    }.getOrNull() ?: "application/octet-stream"

    val type = name.substringAfterLast(".", "")
        .uppercase()
        .ifBlank {
            mimeType.substringBefore("/")
                .uppercase()
        }

    return SelectedFileInfo(
        name = name,
        size = size,
        type = type,
        mimeType = mimeType
    )
}

private fun loadFileThumbnail(
    context: Context,
    uri: Uri
): ImageBitmap? {
    return runCatching {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }

        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return@runCatching null
        }

        var sampleSize = 1

        while (
            bounds.outWidth / sampleSize > 256 ||
            bounds.outHeight / sampleSize > 256
        ) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }

        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
                ?.asImageBitmap()
        }
    }.getOrNull()
}

@Composable
private fun SelectedFileCard(
    uri: Uri,
    onRemove: () -> Unit
) {
    val context = LocalContext.current

    val info by produceState<SelectedFileInfo?>(
        initialValue = null,
        key1 = uri
    ) {
        value = withContext(Dispatchers.IO) {
            readSelectedFileInfo(context, uri)
        }
    }

    val thumbnail by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = uri,
        key2 = info?.mimeType
    ) {
        value = if (
            info?.mimeType?.startsWith("image/") == true
        ) {
            withContext(Dispatchers.IO) {
                loadFileThumbnail(context, uri)
            }
        } else {
            null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Color(0xFFF6F8FB),
                RoundedCornerShape(12.dp)
            )
            .border(
                1.dp,
                Color(0xFFD3E2F2),
                RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DZ.Sky),
            contentAlignment = Alignment.Center
        ) {
            val image = thumbnail

            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = when {
                        info?.mimeType?.startsWith("image/") == true ->
                            Icons.Filled.Image

                        info?.mimeType?.startsWith("video/") == true ->
                            Icons.Filled.VideoFile

                        info?.mimeType?.startsWith("audio/") == true ->
                            Icons.Filled.AudioFile

                        else -> Icons.Filled.Description
                    },
                    contentDescription = null,
                    tint = DZ.Blue,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = info?.name ?: "Loading file...",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = DZ.Navy,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = info?.let {
                    val sizeText = it.size?.let { bytes ->
                        formatSize(bytes)
                    } ?: "Unknown size"

                    "$sizeText · ${it.type}"
                } ?: "Loading details...",
                fontSize = 11.sp,
                color = Color(0xFF475569)
            )
        }

        IconButton(onClick = onRemove) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Remove selected file",
                tint = DZ.BlueDark
            )
        }
    }
}

@Composable
private fun ShareFilesDialog(
    uris: List<Uri>,
    enabled: Boolean,
    onRemove: (Uri) -> Unit,
    onAddMore: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .border(
                    2.dp,
                    Color(0xFFD3E2F2),
                    RoundedCornerShape(20.dp)
                )
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Review Selected Files",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = DZ.Navy
                    )

                    Text(
                        "Check your files before uploading.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = DZ.BlueDark
                    )
                }
            }

            // Selected files
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 360.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                DZ.BgBottom,
                                DZ.BgTop
                            )
                        )
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uris.forEach { uri ->
                    key(uri) {
                        SelectedFileCard(
                            uri = uri,
                            onRemove = { onRemove(uri) }
                        )
                    }
                }
            }

            // Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddMore,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DZ.BgBottom,
                        contentColor = DZ.BlueDark
                    )
                ) {
                    Text(
                        "+ Add More Files",
                        fontWeight = FontWeight.Bold,
                        color = DZ.BlueDark
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE8EDF3)
                        )
                    ) {
                        Text(
                            "Cancel",
                            color = DZ.Navy,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onConfirm,
                        enabled = enabled && uris.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DZ.Blue
                        )
                    ) {
                        Text(
                            "Upload Files (${uris.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}