package com.example.draftzone   // <-- must match your project's package

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

// =====================================================================
// Colors (new blue design)
// =====================================================================
object DZ {
    val Navy = Color(0xFF14284B)       // main text
    val Blue = Color(0xFF1566D2)       // buttons, selected items
    val BlueDark = Color(0xFF0B4FB3)   // headings
    val BlueSoft = Color(0xFF86B6F0)   // link / connected pills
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
// Data the UI needs. The backend team fills these in.
// =====================================================================
data class SharedFile(
    val id: Long,
    val name: String,
    val sizeBytes: Long,     // file size in bytes
    val progress: Float = 1f, // 0f..1f while uploading, 1f = finished and shared
    val link: String = ""    // TODO (backend): download link for this file
) {
    val sizeLabel: String get() = formatSize(sizeBytes)   // e.g. "25.5 MB"
}

data class SharedLink(
    val id: Long,
    val title: String,
    val url: String
)

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.1f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

// Server options chosen in Settings. TODO (backend): apply these when the server starts.
data class ServerSettings(
    val port: Int = 8080,
    val sessionPassword: String = "",   // required: joiners must enter it to open the files and links
    val allowUploads: Boolean = true
)

// =====================================================================
// Root. Backend hook points are the parameters of DropZoneApp.
// =====================================================================
enum class AppScreen { Splash, Main }

@Composable
fun DropZoneApp(
    // TODO (backend): real address of the hosted server, e.g. "http://192.168.1.8:8080"
    serverLink: String = "https://192.168.1.8:8080",
    // TODO (backend): number of devices currently connected
    connectedDevices: Int = 0,
    // TODO (backend): start or stop the server. "settings" holds the session password,
    // the port and the upload permission chosen by the host.
    onServerToggle: (on: Boolean, settings: ServerSettings) -> Unit = { _, _ -> },
    // TODO (backend): save / export a file
    onDownload: (SharedFile) -> Unit = {},
    // TODO (backend): the host changed the port, session password or upload permission
    onServerSettingsChange: (ServerSettings) -> Unit = {},

    // ---- Files ----
    // TODO (backend): the real shared files, with upload progress and links.
    // Leave it null and the app keeps its own list (demo mode).
    files: List<SharedFile>? = null,
    // TODO (backend): the files the user picked on the Upload tab. Upload these.
    onFilesPicked: (List<Uri>) -> Unit = {},
    // TODO (backend): the user removed one file (or cancelled its upload)
    onRemoveFile: (SharedFile) -> Unit = {},
    // TODO (backend): the user confirmed "Clear all shared files"
    onClearFiles: () -> Unit = {},

    // ---- Links ----
    // TODO (backend): the real shared links. Leave it null for demo mode.
    links: List<SharedLink>? = null,
    // TODO (backend): the user added a link on the Upload tab
    onAddLink: (title: String, url: String) -> Unit = { _, _ -> },
    // TODO (backend): the user removed a link
    onRemoveLink: (SharedLink) -> Unit = {},

    // ---- Saved tab (Shared tab > Saved) ----
    // TODO (backend): items saved from earlier sessions
    savedFiles: List<SharedFile> = emptyList(),
    savedLinks: List<SharedLink> = emptyList()
) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(AppScreen.Splash) }
    var port by rememberSaveable { mutableStateOf(8080) }
    var sessionPassword by rememberSaveable { mutableStateOf("") }
    var allowUploads by rememberSaveable { mutableStateOf(true) }

    // Files and links: the backend's lists if given, otherwise local lists (demo mode)
    val localFiles = remember { mutableStateListOf<SharedFile>() }
    val localLinks = remember { mutableStateListOf<SharedLink>() }
    val shownFiles: List<SharedFile> = files ?: localFiles
    val shownLinks: List<SharedLink> = links ?: localLinks
    val backendControlsFiles = files != null
    val backendControlsLinks = links != null

    val settings = ServerSettings(port, sessionPassword, allowUploads)
    val updateSettings: (ServerSettings) -> Unit = { s ->
        port = s.port
        sessionPassword = s.sessionPassword
        allowUploads = s.allowUploads
        onServerSettingsChange(s)
    }

    when (screen) {
        AppScreen.Splash -> SplashScreen(onFinished = { screen = AppScreen.Main })
        AppScreen.Main -> MainScaffold(
            files = shownFiles,
            links = shownLinks,
            savedFiles = savedFiles,
            savedLinks = savedLinks,
            onPickFiles = { uris ->
                onFilesPicked(uris)
                if (!backendControlsFiles) uris.forEach { localFiles.add(readFileInfo(context, it)) }
            },
            onRemoveFile = { file ->
                onRemoveFile(file)
                if (!backendControlsFiles) localFiles.remove(file)
            },
            onAddLink = { title, url ->
                onAddLink(title, url)
                if (!backendControlsLinks) {
                    localLinks.add(SharedLink(System.nanoTime(), title.ifBlank { url }, url))
                }
            },
            onRemoveLink = { link ->
                onRemoveLink(link)
                if (!backendControlsLinks) localLinks.remove(link)
            },
            serverLink = serverLink,
            connectedDevices = connectedDevices,
            settings = settings,
            onSettingsChange = updateSettings,
            onServerToggle = onServerToggle,
            onDownload = onDownload,
            onClearFiles = {
                onClearFiles()
                if (!backendControlsFiles) localFiles.clear()
            }
        )
    }
}

private fun readFileInfo(context: Context, uri: Uri): SharedFile {
    var name = "file"
    var size = 0L
    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
        val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val s = c.getColumnIndex(OpenableColumns.SIZE)
        if (c.moveToFirst()) {
            if (n >= 0) name = c.getString(n)
            if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
        }
    }
    return SharedFile(System.nanoTime(), name, size, 1f)
}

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
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFD3E4F7))) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(DZ.Blue)
        )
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
// Text field colors
// =====================================================================
@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedBorderColor = DZ.Blue,
    unfocusedBorderColor = DZ.Blue.copy(alpha = 0.3f)
)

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
fun MainScaffold(
    files: List<SharedFile>,
    links: List<SharedLink>,
    savedFiles: List<SharedFile>,
    savedLinks: List<SharedLink>,
    onPickFiles: (List<Uri>) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    onAddLink: (String, String) -> Unit,
    onRemoveLink: (SharedLink) -> Unit,
    serverLink: String,
    connectedDevices: Int,
    settings: ServerSettings,
    onSettingsChange: (ServerSettings) -> Unit,
    onServerToggle: (Boolean, ServerSettings) -> Unit,
    onDownload: (SharedFile) -> Unit,
    onClearFiles: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var serverOn by rememberSaveable { mutableStateOf(false) }
    var askPassword by remember { mutableStateOf(false) }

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
                            serverOn = serverOn,
                            onToggle = { on ->
                                if (on && settings.sessionPassword.isBlank()) {
                                    // a session password is required before sharing starts
                                    askPassword = true
                                } else {
                                    serverOn = on
                                    onServerToggle(on, settings)
                                }
                            },
                            link = serverLink,
                            connected = connectedDevices,
                            sessionPassword = settings.sessionPassword,
                            files = files,
                            links = links,
                            onViewAll = { tab = Tab.Shared },
                            onDownload = onDownload,
                            onRemoveFile = onRemoveFile,
                            onRemoveLink = onRemoveLink
                        )
                        Tab.Upload -> UploadScreen(
                            files = files,
                            links = links,
                            onPicked = onPickFiles,
                            onRemoveFile = onRemoveFile,
                            onAddLink = onAddLink,
                            onRemoveLink = onRemoveLink,
                            onDownload = onDownload
                        )
                        Tab.Shared -> SharedScreen(
                            files = files,
                            links = links,
                            savedFiles = savedFiles,
                            savedLinks = savedLinks,
                            onDownload = onDownload,
                            onRemoveFile = onRemoveFile,
                            onRemoveLink = onRemoveLink
                        )
                        Tab.Settings -> SettingsScreen(
                            serverOn = serverOn,
                            settings = settings,
                            onSettingsChange = onSettingsChange,
                            files = files,
                            onClearFiles = onClearFiles
                        )
                    }
                }
            }
        }

        if (askPassword) {
            SessionPasswordDialog(
                current = settings.sessionPassword,
                intro = "Set a session password before you start sharing. Joiners must enter it to open your files and links.",
                onDismiss = { askPassword = false },
                onConfirm = { password ->
                    val updated = settings.copy(sessionPassword = password)
                    onSettingsChange(updated)
                    askPassword = false
                    serverOn = true
                    onServerToggle(true, updated)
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
    serverOn: Boolean,
    onToggle: (Boolean) -> Unit,
    link: String,
    connected: Int,
    sessionPassword: String,
    files: List<SharedFile>,
    links: List<SharedLink>,
    onViewAll: () -> Unit,
    onDownload: (SharedFile) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    onRemoveLink: (SharedLink) -> Unit
) {
    var showQr by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ServerCard(serverOn, onToggle)
        QrPanel(serverOn, link, connected, onExpand = { showQr = true })
        SharedPreviewCard(files, links, onViewAll, onDownload, onRemoveFile, onRemoveLink)
    }

    if (showQr) QrDialog(link, serverOn, connected, sessionPassword, onDismiss = { showQr = false })
}

@Composable
fun ServerCard(on: Boolean, onToggle: (Boolean) -> Unit) {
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
            }
            Icon(
                if (on) Icons.Filled.Wifi else Icons.Filled.WifiOff, null,
                tint = if (on) DZ.OnIcon else DZ.OffIcon,
                modifier = Modifier.size(76.dp)
            )
        }
        Button(
            onClick = { onToggle(!on) },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DZ.Blue),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(if (on) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text(if (on) "TURN OFF" else "TURN ON", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
fun QrPanel(serverOn: Boolean, link: String, connected: Int, onExpand: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        Modifier
            .fillMaxWidth()
            .background(DZ.Sky, RoundedCornerShape(20.dp))
            .dashedBorder(DZ.Blue.copy(alpha = 0.6f), 20.dp)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (serverOn) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .padding(4.dp)
                        .clickable { onExpand() }
                ) { QrCode(link, Modifier.size(96.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoPill(Icons.Filled.Link, link, onCopy = {
                        clipboard.setText(AnnotatedString(link))
                        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                    })
                    InfoPill(Icons.Filled.Groups, "$connected connected")
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = DZ.Blue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Connect to the hotspot, scan the QR code, or enter the link.",
                    fontSize = 12.sp, color = DZ.Navy, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onExpand) {
                    Icon(Icons.Filled.OpenInFull, "Enlarge QR code", tint = DZ.Navy)
                }
            }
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
fun QrDialog(link: String, serverOn: Boolean, connected: Int, sessionPassword: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var reveal by remember { mutableStateOf(false) }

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
                "Scan the QR code or use the link below to join this session.",
                fontSize = 12.sp, color = DZ.Navy, textAlign = TextAlign.Center
            )
            if (serverOn) {
                QrCode(link, Modifier.size(230.dp))
                InfoPill(Icons.Filled.Link, link, onCopy = {
                    clipboard.setText(AnnotatedString(link))
                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, tint = DZ.Blue)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Password: " + if (reveal) sessionPassword else "\u2022".repeat(sessionPassword.length.coerceAtLeast(6)),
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
                    "Your server is off. Close this and tap TURN ON to get your QR code.",
                    fontSize = 14.sp, color = DZ.Navy, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Groups, null, tint = DZ.Blue)
                Spacer(Modifier.width(8.dp))
                Text("$connected connected", fontSize = 15.sp, color = DZ.Navy)
            }
        }
    }
}

@Composable
fun SharedPreviewCard(
    files: List<SharedFile>,
    links: List<SharedLink>,
    onViewAll: () -> Unit,
    onDownload: (SharedFile) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    onRemoveLink: (SharedLink) -> Unit
) {
    val done = files.filter { it.progress >= 1f }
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
        if (done.isEmpty() && links.isEmpty()) {
            EmptyState("No shared content yet.", "Files and links from this session will appear here.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                done.take(3).forEach { file ->
                    FileCard(file, onDownload = { onDownload(file) }, onRemove = { onRemoveFile(file) })
                }
                links.take(3 - minOf(3, done.size)).forEach { link ->
                    LinkCard(link, onRemove = { onRemoveLink(link) })
                }
            }
        }
    }
}

// =====================================================================
// QR code drawn from the link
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
// File and link cards (used on Home, Upload and Shared)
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
private fun ItemMenu(text: String, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "More", tint = DZ.Navy) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Copy link") },
                enabled = text.isNotBlank(),
                leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                onClick = {
                    open = false
                    clipboard.setText(AnnotatedString(text))
                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                }
            )
            DropdownMenuItem(
                text = { Text("Share link") },
                enabled = text.isNotBlank(),
                leadingIcon = { Icon(Icons.Filled.Share, null) },
                onClick = {
                    open = false
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(send, "Share link"))
                }
            )
            DropdownMenuItem(
                text = { Text("Remove") },
                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                onClick = { open = false; onRemove() }
            )
        }
    }
}

@Composable
fun FileCard(file: SharedFile, onDownload: () -> Unit, onRemove: () -> Unit) {
    val uploading = file.progress < 1f
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.85f), shape)
            .border(1.dp, DZ.Blue.copy(alpha = 0.25f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileTypeIcon(file.name)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DZ.Navy,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(file.sizeLabel, fontSize = 11.sp, color = DZ.Navy)
            if (uploading) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressBar(file.progress, Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    Text("${(file.progress * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DZ.Navy)
                }
            }
        }
        if (uploading) {
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, "Cancel upload", tint = Color.Black) }
        } else {
            IconButton(onClick = onDownload) { Icon(Icons.Filled.Download, "Download", tint = DZ.Blue) }
            ItemMenu(file.link, onRemove)
        }
    }
}

@Composable
fun LinkCard(link: SharedLink, onRemove: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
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
        IconButton(onClick = { openLink() }) { Icon(Icons.Filled.OpenInNew, "Open link", tint = DZ.Blue) }
        ItemMenu(link.url, onRemove)
    }
}

// =====================================================================
// Upload (files and links)
// =====================================================================
@Composable
fun UploadScreen(
    files: List<SharedFile>,
    links: List<SharedLink>,
    onPicked: (List<Uri>) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    onAddLink: (String, String) -> Unit,
    onRemoveLink: (SharedLink) -> Unit,
    onDownload: (SharedFile) -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(0) }   // 0 = files, 1 = links
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        onPicked(uris)
    }
    val uploading = files.filter { it.progress < 1f }
    val uploaded = files.filter { it.progress >= 1f }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageTitle("Upload Files and Links", "Add files or links to share with connected devices.")
        Segmented(
            listOf("Upload Files" to Icons.Filled.Description, "Upload Links" to Icons.Filled.Link),
            selected = mode, onSelect = { mode = it }
        )

        if (mode == 0) {
            // Drop / choose area
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(DZ.Sky, RoundedCornerShape(20.dp))
                    .dashedBorder(DZ.Blue.copy(alpha = 0.6f), 20.dp)
                    .clickable { picker.launch("*/*") }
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DZ.Blue),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Filled.Upload, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Choose Files", fontWeight = FontWeight.Bold)
                }
            }

            SectionLabel("Uploading (${uploading.size})")
            uploading.forEach { file ->
                FileCard(file, onDownload = { onDownload(file) }, onRemove = { onRemoveFile(file) })
            }
            SectionLabel("Uploaded (${uploaded.size})")
            uploaded.reversed().forEach { file ->
                FileCard(file, onDownload = { onDownload(file) }, onRemove = { onRemoveFile(file) })
            }
        } else {
            AddLinkPanel(onAddLink)
            SectionLabel("Uploaded (${links.size})")
            links.reversed().forEach { link ->
                LinkCard(link, onRemove = { onRemoveLink(link) })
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

@Composable
fun AddLinkPanel(onAddLink: (String, String) -> Unit) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .border(2.dp, DZ.Blue, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Paste the link (URL):", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DZ.Navy)
        LinkField(url, { url = it }, "https://example.com", Icons.Filled.Link, KeyboardType.Uri)
        Text("Link Title (Optional):", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DZ.Navy)
        LinkField(title, { title = it }, "e.g. Research Project", Icons.Filled.LocalOffer)

        error?.let { Text(it, color = DZ.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { url = ""; title = ""; error = null },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DZ.Sky, contentColor = DZ.Blue),
                modifier = Modifier.weight(1f).height(46.dp)
            ) { Text("Clear", fontWeight = FontWeight.Bold) }
            Button(
                onClick = {
                    val u = url.trim()
                    if (u.isBlank()) {
                        error = "Please paste a link"
                    } else {
                        val full = if (u.startsWith("http://") || u.startsWith("https://")) u else "https://$u"
                        onAddLink(title.trim(), full)
                        url = ""
                        title = ""
                        error = null
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DZ.Blue),
                modifier = Modifier.weight(1.4f).height(46.dp)
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Link", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// =====================================================================
// Shared (Current Session / Saved, Files / Links)
// =====================================================================
@Composable
fun SharedScreen(
    files: List<SharedFile>,
    links: List<SharedLink>,
    savedFiles: List<SharedFile>,
    savedLinks: List<SharedLink>,
    onDownload: (SharedFile) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    onRemoveLink: (SharedLink) -> Unit
) {
    var scope by rememberSaveable { mutableStateOf(0) }   // 0 = current session, 1 = saved
    var kind by rememberSaveable { mutableStateOf(0) }    // 0 = files, 1 = links
    val shownFiles = if (scope == 0) files.reversed() else savedFiles
    val shownLinks = if (scope == 0) links.reversed() else savedLinks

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
                    if (scope == 0) "No files yet." else "Nothing saved yet.",
                    if (scope == 0) "Files you upload in this session will appear here." else "Saved files will appear here."
                )
            } else {
                shownFiles.forEach { file ->
                    FileCard(file, onDownload = { onDownload(file) }, onRemove = { onRemoveFile(file) })
                }
            }
        } else {
            if (shownLinks.isEmpty()) {
                EmptyState(
                    if (scope == 0) "No links yet." else "Nothing saved yet.",
                    if (scope == 0) "Links you add in this session will appear here." else "Saved links will appear here."
                )
            } else {
                shownLinks.forEach { link ->
                    LinkCard(link, onRemove = { onRemoveLink(link) })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// =====================================================================
// Settings
// =====================================================================
private enum class SettingsDialog { Port, SessionPassword, ClearFiles, Team, Help }

// TODO: put your real names here
private val teamMembers = listOf(
    "Android Host App (feature/android-host): Diane G. Cleofe",
    "HTTP Server (feature/backend): Angelica Bautista",
    "Joiner Website (feature/joiner-web): Rheigne Ysabel Abril"
)

@Composable
fun SettingsScreen(
    serverOn: Boolean,
    settings: ServerSettings,
    onSettingsChange: (ServerSettings) -> Unit,
    files: List<SharedFile>,
    onClearFiles: () -> Unit
) {
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val shared = files.filter { it.progress >= 1f }
    val usedBytes = shared.sumOf { it.sizeBytes }
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }
    val switchColors = SwitchDefaults.colors(
        checkedTrackColor = DZ.Blue,
        checkedThumbColor = Color.White
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PageTitle("Settings", "Manage your server and storage.")

        // ---------- Server ----------
        SettingsCard("Server", Icons.Filled.Wifi) {
            if (serverOn) {
                Text(
                    "Turn the server off to change the port or password.",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DZ.Red,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            SettingsRow(
                Icons.Filled.Wifi, "Port", "${settings.port}",
                enabled = !serverOn, onClick = { dialog = SettingsDialog.Port }
            )
            SettingsRow(
                Icons.Filled.Lock, "Session password",
                if (settings.sessionPassword.isBlank()) "Required. Tap to set one."
                else "\u2022\u2022\u2022\u2022\u2022\u2022  Joiners must enter this",
                enabled = !serverOn, onClick = { dialog = SettingsDialog.SessionPassword }
            )
            SettingsRow(
                Icons.Filled.CloudUpload, "Allow joiners to upload", "Let other devices send files to you",
                trailing = {
                    Switch(
                        checked = settings.allowUploads,
                        colors = switchColors,
                        onCheckedChange = { onSettingsChange(settings.copy(allowUploads = it)) }
                    )
                }
            )
        }

        // ---------- Storage ----------
        SettingsCard("Storage", Icons.Filled.Storage) {
            SettingsRow(
                Icons.Filled.Folder, "Space used",
                "${formatSize(usedBytes)}  \u00B7  ${shared.size} ${if (shared.size == 1) "file" else "files"}"
            )
            SettingsRow(
                Icons.Filled.Delete, "Clear all shared files",
                enabled = shared.isNotEmpty(), titleColor = DZ.Red,
                onClick = { dialog = SettingsDialog.ClearFiles }
            )
        }

        // ---------- About ----------
        SettingsCard("About", Icons.Filled.Info) {
            SettingsRow(Icons.Filled.Info, "App version", "DropZone v$version")
            SettingsRow(Icons.Filled.Groups, "Team", "See who made DropZone", onClick = { dialog = SettingsDialog.Team })
            SettingsRow(Icons.Filled.Link, "Help", "How to share files", onClick = { dialog = SettingsDialog.Help })
        }
        Spacer(Modifier.height(8.dp))
    }

    // ---------- Dialogs ----------
    when (dialog) {
        SettingsDialog.Port -> PortDialog(
            current = settings.port,
            onDismiss = { dialog = null },
            onConfirm = { onSettingsChange(settings.copy(port = it)); dialog = null }
        )
        SettingsDialog.SessionPassword -> SessionPasswordDialog(
            current = settings.sessionPassword,
            onDismiss = { dialog = null },
            onConfirm = {
                onSettingsChange(settings.copy(sessionPassword = it))
                dialog = null
                Toast.makeText(context, "Session password saved", Toast.LENGTH_SHORT).show()
            }
        )
        SettingsDialog.ClearFiles -> ConfirmDialog(
            title = "Clear all shared files?",
            message = "This removes ${shared.size} ${if (shared.size == 1) "file" else "files"} from your shared list.",
            confirmText = "Clear",
            onConfirm = { onClearFiles(); dialog = null },
            onDismiss = { dialog = null }
        )
        SettingsDialog.Team -> InfoDialog(
            title = "Team",
            lines = teamMembers,
            onDismiss = { dialog = null }
        )
        SettingsDialog.Help -> InfoDialog(
            title = "How to share files",
            lines = listOf(
                "1. Add files or links in the Upload tab.",
                "2. Turn the server ON in the Home tab and set a session password.",
                "3. Share the link or QR code, and the password, with other devices.",
                "4. They open it on the same Wi-Fi and enter the password to see your files."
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
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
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
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Text("\u203A", fontSize = 22.sp, color = DZ.Navy.copy(alpha = tone))
        }
    }
}

@Composable
private fun PortDialog(current: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Server port", fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port (1024 - 65535)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = DZ.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val port = text.toIntOrNull()
                if (port == null || port !in 1024..65535) {
                    error = "Enter a number from 1024 to 65535"
                } else {
                    onConfirm(port)
                }
            }) { Text("Save", color = DZ.Blue, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Navy) } }
    )
}

@Composable
private fun SessionPasswordDialog(
    current: String,
    intro: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(current) }
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Session password", fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    intro ?: "Joiners must enter this password to open your files and links.",
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Password") },
                    singleLine = true,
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
                            text = (100000..999999).random().toString()
                            show = true
                        }
                    )
                }
                error?.let { Text(it, color = DZ.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.length < 4) error = "Use at least 4 characters" else onConfirm(text)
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
        title = { Text(title, fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach { Text(it, fontSize = 14.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = DZ.Blue, fontWeight = FontWeight.Bold) } }
    )
}
