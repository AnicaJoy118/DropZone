package com.example.draftzone   // <-- must match your project's package

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

// =====================================================================
// Colors (Canva palette) + tints
// =====================================================================
object DZ {
    val Navy = Color(0xFF172A39)     // #172a39
    val Beige = Color(0xFFE9E4E0)    // #e9e4e0
    val Orange = Color(0xFFFC563C)   // #fc563c
    val Slate = Color(0xFF6E7575)    // #6e7575

    // Light fills used in the Canva design
    val Field = Color(0xFFCBD2DC)
    val Panel = Color(0xFFD9DCDF)

    // Server ON / OFF card colors, kept exactly as in the mockup
    val Green = Color(0xFF00B85C)
    val GreenLight = Color(0xFFA8DE8C)
    val PinkLight = Color(0xFFF9B5AE)
}

// =====================================================================
// Data the UI needs. The backend team fills these in.
// progress: 0f..1f while uploading, 1f = finished and shared.
// =====================================================================
data class SharedFile(
    val id: Long,
    val name: String,
    val sizeBytes: Long,     // file size in bytes
    val progress: Float = 1f,
    val link: String = ""    // TODO (backend): download link for this file
) {
    val sizeLabel: String get() = formatSize(sizeBytes)   // e.g. "25.5 MB"
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.1f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

// Server options chosen in Settings. TODO (backend): apply these when the server starts.
data class ServerSettings(
    val port: Int = 8080,
    val requirePassword: Boolean = false,
    val joinPassword: String = "",
    val allowUploads: Boolean = true
)

// The list starts empty. Files you pick on the Upload tab appear here.
// TODO (backend): pass the real shared files (with their links) into the app instead.
private val sampleFiles = emptyList<SharedFile>()

// =====================================================================
// Root. Backend hook points are the parameters of DropZoneApp.
// =====================================================================
enum class AuthScreen { Login, SignUp, Main }

@Composable
fun DropZoneApp(
    // TODO (backend): real address of the hosted server, e.g. "http://192.168.1.5:8080"
    serverLink: String = "https://192.168.1.1:8080",
    // TODO (backend): number of devices currently connected
    connectedDevices: Int = 0,
    // TODO (backend): login / sign up logic
    onLogin: (username: String, password: String) -> Unit = { _, _ -> },
    onSignUp: (username: String, email: String, password: String) -> Unit = { _, _, _ -> },
    // TODO (backend): start or stop the server
    onServerToggle: (on: Boolean) -> Unit = {},
    // TODO (backend): save / export a file
    onDownload: (SharedFile) -> Unit = {},
    // TODO (backend): change the account password
    onChangePassword: (oldPassword: String, newPassword: String) -> Unit = { _, _ -> },
    // TODO (backend): apply port / join password / upload permission
    onServerSettingsChange: (ServerSettings) -> Unit = {},
    // TODO (backend): end the session
    onLogout: () -> Unit = {},

    // ---- Files ----
    // TODO (backend): the real shared files, with upload progress and links.
    // Leave it null and the app keeps its own list (demo mode).
    files: List<SharedFile>? = null,
    // TODO (backend): the files the user picked on the Upload tab. Upload these.
    onFilesPicked: (List<Uri>) -> Unit = {},
    // TODO (backend): the user removed one file from the list
    onRemoveFile: (SharedFile) -> Unit = {},
    // TODO (backend): the user confirmed "Clear all shared files"
    onClearFiles: () -> Unit = {}
) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(AuthScreen.Login) }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf(8080) }
    var requirePassword by rememberSaveable { mutableStateOf(false) }
    var joinPassword by rememberSaveable { mutableStateOf("") }
    var allowUploads by rememberSaveable { mutableStateOf(true) }

    // Files: the backend's list if it gives one, otherwise a local list (demo mode)
    val localFiles = remember { mutableStateListOf<SharedFile>().apply { addAll(sampleFiles) } }
    val shownFiles: List<SharedFile> = files ?: localFiles
    val backendControlsFiles = files != null

    val settings = ServerSettings(port, requirePassword, joinPassword, allowUploads)
    val updateSettings: (ServerSettings) -> Unit = { s ->
        port = s.port
        requirePassword = s.requirePassword
        joinPassword = s.joinPassword
        allowUploads = s.allowUploads
        onServerSettingsChange(s)
    }

    when (screen) {
        AuthScreen.Login -> LoginScreen(
            onLogin = { u, p ->
                username = u
                onLogin(u, p)
                screen = AuthScreen.Main
            },
            onSignUp = { screen = AuthScreen.SignUp }
        )
        AuthScreen.SignUp -> SignUpScreen(
            onDone = { u, e, p ->
                username = u
                email = e
                onSignUp(u, e, p)
                screen = AuthScreen.Main
            },
            onBackToLogin = { screen = AuthScreen.Login }
        )
        AuthScreen.Main -> MainScaffold(
            files = shownFiles,
            onPickFiles = { uris ->
                onFilesPicked(uris)
                if (!backendControlsFiles) uris.forEach { localFiles.add(readFileInfo(context, it)) }
            },
            onRemoveFile = { file ->
                onRemoveFile(file)
                if (!backendControlsFiles) localFiles.remove(file)
            },
            serverLink = serverLink,
            connectedDevices = connectedDevices,
            username = username,
            email = email,
            settings = settings,
            onSettingsChange = updateSettings,
            onServerToggle = onServerToggle,
            onDownload = onDownload,
            onChangePassword = onChangePassword,
            onClearFiles = {
                onClearFiles()
                if (!backendControlsFiles) localFiles.clear()
            },
            onLogout = {
                onLogout()
                screen = AuthScreen.Login
            }
        )
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Upload("Upload", Icons.Filled.CloudUpload),
    Files("Files", Icons.Filled.Folder),
    Settings("Setting", Icons.Filled.Settings)
}

@Composable
fun MainScaffold(
    files: List<SharedFile>,
    onPickFiles: (List<Uri>) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    serverLink: String,
    connectedDevices: Int,
    username: String,
    email: String,
    settings: ServerSettings,
    onSettingsChange: (ServerSettings) -> Unit,
    onServerToggle: (Boolean) -> Unit,
    onDownload: (SharedFile) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onClearFiles: () -> Unit,
    onLogout: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var serverOn by rememberSaveable { mutableStateOf(false) }
    var showQr by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showQr) { showQr = false }

    Scaffold(
        containerColor = DZ.Beige,
        bottomBar = {
            // Floating rounded bar, like the Canva design
            Box(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(DZ.Slate, RoundedCornerShape(28.dp))
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Tab.values().forEach { t ->
                        val selected = tab == t && !showQr
                        val tint = if (selected) Color.White else Color.Black
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { tab = t; showQr = false }
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(32.dp))
                            Text(t.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tint)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).statusBarsPadding()) {
            if (showQr) {
                QrScreen(serverLink, serverOn, onBack = { showQr = false })
            } else {
                when (tab) {
                    Tab.Home -> HomeScreen(
                        serverOn = serverOn,
                        onToggle = { serverOn = it; onServerToggle(it) },
                        link = serverLink,
                        connected = connectedDevices,
                        files = files.filter { it.progress >= 1f },
                        onQrClick = { showQr = true },
                        onViewAll = { tab = Tab.Files },
                        onRemove = onRemoveFile,
                        onDownload = onDownload
                    )
                    Tab.Upload -> UploadScreen(
                        files = files,
                        onPicked = onPickFiles
                    )
                    Tab.Files -> FilesScreen(
                        files = files.filter { it.progress >= 1f },
                        onRemove = onRemoveFile,
                        onDownload = onDownload
                    )
                    Tab.Settings -> SettingsScreen(
                        username = username,
                        email = email,
                        serverOn = serverOn,
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        files = files,
                        onChangePassword = onChangePassword,
                        onClearFiles = onClearFiles,
                        onLogout = {
                            if (serverOn) onServerToggle(false)
                            onLogout()
                        }
                    )
                }
            }
        }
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

@Composable
fun PlaceholderScreen(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, fontSize = 24.sp, color = DZ.Navy, fontWeight = FontWeight.Bold)
    }
}

// =====================================================================
// Shared bits
// =====================================================================
@Composable
fun Logo() {
    // res/drawable/logo_dropzone.png
    Image(
        painter = painterResource(R.drawable.logo_dropzone),
        contentDescription = "DropZone",
        contentScale = ContentScale.Fit,
        modifier = Modifier.width(220.dp)
    )
}

// Titles ("LOG IN", "SIGN UP", ...). To use Bisdak:
//   1. put the font file in res/font and name it exactly: bisdak.ttf
//   2. delete the line below and un-comment the one under it
private val titleFont = FontFamily.Monospace
// private val titleFont = FontFamily(Font(R.font.bisdak))

@Composable
fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    password: Boolean = false
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Color.White, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            shape = RoundedCornerShape(50),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = DZ.Field,
                unfocusedContainerColor = DZ.Field,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ---------- Login / Sign up background (shapes from the Canva design) ----------
@Composable
fun BackgroundShapes(modifier: Modifier = Modifier) {
    val orange = DZ.Orange
    val salmon = DZ.Orange.copy(alpha = 0.5f)
    val grey = DZ.Slate.copy(alpha = 0.55f)

    Canvas(modifier) {
        val w = size.width
        val h = size.height

        fun poly(color: Color, vararg pts: Pair<Float, Float>) {
            val path = Path().apply {
                moveTo(pts[0].first * w, pts[0].second * h)
                for (i in 1 until pts.size) lineTo(pts[i].first * w, pts[i].second * h)
                close()
            }
            drawPath(path, color)
        }

        fun box(color: Color, x: Float, y: Float, wd: Float, ht: Float, radiusDp: Float) {
            drawRoundRect(
                color = color,
                topLeft = Offset(x * w, y * h),
                size = Size(wd * w, ht * h),
                cornerRadius = CornerRadius(radiusDp.dp.toPx())
            )
        }

        // big orange shapes
        poly(orange, 0.02f to 0.015f, 0.21f to 0.015f, 0.32f to 0.175f, 0.02f to 0.175f)
        poly(orange, 1.0f to 0.31f, 1.0f to 0.52f, 0.69f to 0.44f)
        poly(orange, 0.10f to 0.885f, 0.40f to 0.77f, 0.62f to 1.0f, 0.12f to 1.0f)

        // salmon circle + rings
        drawCircle(salmon, radius = 0.15f * w, center = Offset(0.835f * w, 0.17f * h))
        drawCircle(salmon, radius = 0.105f * w, center = Offset(0.03f * w, 0.54f * h), style = Stroke(width = 0.07f * w))
        drawCircle(salmon, radius = 0.12f * w, center = Offset(0.84f * w, 0.955f * h), style = Stroke(width = 0.07f * w))

        // grey rounded squares
        box(grey, 0.02f, 0.175f, 0.24f, 0.195f, 40f)
        box(grey, 0.77f, 0.59f, 0.23f, 0.20f, 30f)
        box(grey, 0.02f, 0.60f, 0.11f, 0.20f, 20f)

        // dotted connector lines
        val dotted = Stroke(
            width = 3.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 12f))
        )
        val lineColor = DZ.Navy.copy(alpha = 0.7f)
        val docToCloud = Path().apply {
            moveTo(0.88f * w, 0.168f * h)
            lineTo(0.70f * w, 0.150f * h)
        }
        drawPath(docToCloud, lineColor, style = dotted)
        val imageToMail = Path().apply {
            moveTo(0.14f * w, 0.272f * h)
            quadraticBezierTo(0.30f * w, 0.285f * h, 0.36f * w, 0.238f * h)
        }
        drawPath(imageToMail, lineColor, style = dotted)
    }
}

@Composable
private fun DecorIcon(icon: ImageVector, x: Dp, y: Dp) {
    Icon(
        icon, null, tint = DZ.Slate,
        modifier = Modifier.offset(x - 12.dp, y - 12.dp).size(24.dp)
    )
}

@Composable
fun AuthLayout(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(DZ.Beige)) {
        val w = maxWidth
        val h = maxHeight

        BackgroundShapes(Modifier.fillMaxSize())
        DecorIcon(Icons.Filled.Cloud, w * 0.64f, h * 0.15f)
        DecorIcon(Icons.Filled.Description, w * 0.92f, h * 0.168f)
        DecorIcon(Icons.Filled.Image, w * 0.09f, h * 0.272f)
        DecorIcon(Icons.Filled.Email, w * 0.41f, h * 0.238f)

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            Logo()
            Spacer(Modifier.height(h * 0.13f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(DZ.Slate.copy(alpha = 0.92f), RoundedCornerShape(32.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// Login
// =====================================================================
@Composable
fun LoginScreen(onLogin: (String, String) -> Unit, onSignUp: () -> Unit) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    AuthLayout {
        Text(
            "LOG IN", color = Color.White, fontSize = 34.sp,
            fontFamily = titleFont, fontWeight = FontWeight.Black, letterSpacing = 2.sp
        )
        Text(
            "Welcome back! Please sign in to continue",
            color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        LabeledField("Username", user, { user = it })
        Spacer(Modifier.height(12.dp))
        LabeledField("Password", pass, { pass = it }, password = true)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onLogin(user, pass) },
            shape = RoundedCornerShape(2.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DZ.Navy),
            modifier = Modifier.fillMaxWidth().height(40.dp)
        ) { Text("Log In", fontSize = 12.sp) }

        HorizontalDivider(Modifier.padding(vertical = 16.dp), color = DZ.Navy)
        Row {
            Text("Don't have an account?  ", color = Color.White, fontSize = 12.sp)
            Text(
                "Sign Up", color = Color.White, fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onSignUp() }
            )
        }
    }
}

// =====================================================================
// Sign up
// =====================================================================
@Composable
fun SignUpScreen(onDone: (String, String, String) -> Unit, onBackToLogin: () -> Unit) {
    var user by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    BackHandler { onBackToLogin() }

    AuthLayout {
        Text(
            "SIGN UP", color = Color.White, fontSize = 34.sp,
            fontFamily = titleFont, fontWeight = FontWeight.Black, letterSpacing = 2.sp
        )
        Text(
            "Create an account to start sharing files",
            color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        LabeledField("Username", user, { user = it })
        Spacer(Modifier.height(12.dp))
        LabeledField("Email", email, { email = it })
        Spacer(Modifier.height(12.dp))
        LabeledField("Password", pass, { pass = it }, password = true)
        Spacer(Modifier.height(12.dp))
        LabeledField("Confirm Password", confirm, { confirm = it }, password = true)

        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Color(0xFFFFC2B8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                error = when {
                    user.isBlank() || email.isBlank() || pass.isBlank() -> "Please fill in all fields"
                    !email.contains("@") -> "Enter a valid email"
                    pass.length < 6 -> "Password must be at least 6 characters"
                    pass != confirm -> "Passwords do not match"
                    else -> null
                }
                if (error == null) onDone(user, email, pass)
            },
            shape = RoundedCornerShape(2.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DZ.Navy),
            modifier = Modifier.fillMaxWidth().height(40.dp)
        ) { Text("Create Account", fontSize = 12.sp) }

        HorizontalDivider(Modifier.padding(vertical = 16.dp), color = DZ.Navy)
        Row {
            Text("Already have an account?  ", color = Color.White, fontSize = 12.sp)
            Text(
                "Log In", color = Color.White, fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onBackToLogin() }
            )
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
    files: List<SharedFile>,
    onQrClick: () -> Unit,
    onViewAll: () -> Unit,
    onRemove: (SharedFile) -> Unit,
    onDownload: (SharedFile) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo() }

        // One card that switches between OFF and ON
        Crossfade(targetState = serverOn, label = "server") { on ->
            ServerCard(on = on, onClick = { onToggle(!on) }, modifier = Modifier.fillMaxWidth())
        }

        // QR + link + devices
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(DZ.Slate, RoundedCornerShape(28.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onQrClick() }   // opens the QR page
            ) {
                Icon(Icons.Filled.QrCodeScanner, "Show QR code", tint = DZ.Green, modifier = Modifier.size(96.dp))
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .background(DZ.Panel, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Description, null, tint = DZ.Slate, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open QR", color = DZ.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Box(
                Modifier
                    .padding(horizontal = 12.dp)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Color.White)
            )

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Link, null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Website Link", color = Color.White, fontSize = 13.sp)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(DZ.Field, RoundedCornerShape(50))
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        link, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(link))
                            Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(38.dp)
                    ) { Icon(Icons.Filled.ContentCopy, "Copy link", tint = DZ.Navy) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Groups, null, tint = DZ.Navy)
                    Spacer(Modifier.width(8.dp))
                    Text("Connected Devices", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(26.dp).background(DZ.Navy, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text("$connected", color = Color.White, fontSize = 12.sp) }
                }
            }
        }

        // Shared files
        SharedFilesCard(
            files = files,
            limit = 4,
            onViewAll = onViewAll,
            onRemove = onRemove,
            onDownload = onDownload
        )
    }
}

@Composable
fun ServerCard(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = if (on) DZ.GreenLight else DZ.PinkLight
    val chipBg = if (on) Color(0xFF86D96A) else Color(0xFFF0A8A0)
    val btn = if (on) DZ.Green else DZ.Orange

    Column(
        modifier
            .background(bg, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (on) "SERVER ON" else "SERVER OFF",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(chipBg, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
                Text(
                    if (on) "YOU'RE LIVE" else "NOT SHARING",
                    fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.Black
                )
                Text(
                    if (on) "Your server is ready for joiners" else "Your server currently stopped",
                    fontSize = 12.sp
                )
            }
            Icon(
                if (on) Icons.Filled.Wifi else Icons.Filled.WifiOff, null,
                modifier = Modifier.size(64.dp)
            )
        }
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = btn),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (on) "TURN OFF" else "TURN ON", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
    }
}

@Composable
fun SharedFilesCard(
    files: List<SharedFile>,
    limit: Int?,
    onViewAll: (() -> Unit)?,
    onRemove: (SharedFile) -> Unit,
    onDownload: (SharedFile) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(DZ.Panel, RoundedCornerShape(20.dp))
            .padding(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Folder, null, tint = DZ.Navy, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text("Shared Files", fontWeight = FontWeight.Bold, color = DZ.Navy, modifier = Modifier.weight(1f))
            if (onViewAll != null) {
                Text(
                    "View All  →", fontSize = 12.sp, color = DZ.Navy,
                    modifier = Modifier.clickable { onViewAll() }
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = DZ.Navy)
        if (files.isEmpty()) {
            Text(
                "No files shared yet. Go to Upload to add some.",
                fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            val shown = if (limit != null) files.take(limit) else files
            shown.forEach { file ->
                FileRow(file, onRemove = { onRemove(file) }, onDownload = { onDownload(file) })
            }
        }
    }
}

@Composable
fun FileRow(file: SharedFile, onRemove: () -> Unit, onDownload: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Description, null, tint = DZ.Navy, modifier = Modifier.size(44.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = DZ.Navy,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(file.sizeLabel, fontSize = 11.sp)
        }
        IconButton(onClick = onDownload) { Icon(Icons.Filled.Download, "Download", tint = DZ.Navy) }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = DZ.Navy) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Copy link") },
                    enabled = file.link.isNotBlank(),
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                    onClick = {
                        menu = false
                        clipboard.setText(AnnotatedString(file.link))
                        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Share link") },
                    enabled = file.link.isNotBlank(),
                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                    onClick = {
                        menu = false
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, file.link)
                        }
                        context.startActivity(Intent.createChooser(send, "Share link"))
                    }
                )
                DropdownMenuItem(
                    text = { Text("Remove") },
                    leadingIcon = { Icon(Icons.Filled.Delete, null) },
                    onClick = { menu = false; onRemove() }
                )
            }
        }
    }
}

// =====================================================================
// QR page: QR code generated from the server link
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

@Composable
fun QrScreen(link: String, serverOn: Boolean, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("← Back", color = DZ.Navy) }
        }
        Logo()
        Text(
            "SCAN TO JOIN", fontSize = 26.sp, fontWeight = FontWeight.Black,
            fontFamily = titleFont, color = DZ.Navy
        )
        Text(
            "Connect to the same Wi-Fi, then scan this code",
            fontSize = 13.sp, textAlign = TextAlign.Center
        )

        if (serverOn) {
            Box(
                Modifier
                    .background(Color.White, RoundedCornerShape(24.dp))
                    .padding(16.dp)
            ) {
                QrCode(link, Modifier.size(260.dp))
            }
            Text(
                link,
                modifier = Modifier
                    .background(DZ.Field, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                fontSize = 14.sp
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(DZ.PinkLight, RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.WifiOff, null, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    "Your server is off. Go back and tap TURN ON to get your QR code.",
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// =====================================================================
// Upload
// =====================================================================
@Composable
fun UploadScreen(files: List<SharedFile>, onPicked: (List<Uri>) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        onPicked(uris)
    }
    val blue = Color(0xFF1B4F9C)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Logo()

        // Dashed drop area
        Box(
            Modifier
                .fillMaxWidth(0.7f)
                .aspectRatio(1f)
                .drawBehind {
                    drawRoundRect(
                        color = DZ.Navy,
                        cornerRadius = CornerRadius(32.dp.toPx()),
                        style = Stroke(
                            width = 4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 16f))
                        )
                    )
                }
                .padding(4.dp)
                .background(DZ.Field, RoundedCornerShape(30.dp))
                .clickable { picker.launch("*/*") },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(80.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = blue)) { append("DRAG") }
                        append(" and ")
                        withStyle(SpanStyle(color = blue)) { append("DROP") }
                        append(" files here\nor  click to ")
                        withStyle(SpanStyle(color = blue)) { append("browse") }
                    },
                    fontSize = 11.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text("Support images, documents and more...", fontSize = 9.sp)
            }
        }

        // Upload queue
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(DZ.Navy, RoundedCornerShape(28.dp))
                .padding(16.dp)
        ) {
            Text("UPLOADING FILES", color = DZ.Orange, fontWeight = FontWeight.Black, fontFamily = titleFont)
            Spacer(Modifier.height(10.dp))
            if (files.isEmpty()) {
                Text("No files yet. Tap the box above to add some.", color = Color.White, fontSize = 13.sp)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(files.reversed(), key = { it.id }) { UploadRow(it) }
                }
            }
        }
    }
}

@Composable
fun UploadRow(file: SharedFile) {
    var paused by remember { mutableStateOf(false) } // TODO (backend): pause / resume the upload

    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(52.dp)
                .background(Color(0xFF4CA6D9), RoundedCornerShape(8.dp))
                .border(2.dp, DZ.Navy, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Image, null, tint = Color.White, modifier = Modifier.size(32.dp)) }

        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name, fontWeight = FontWeight.Bold, color = DZ.Navy,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("File Size: ${file.sizeLabel}", fontSize = 10.sp)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFE3E6E8))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(file.progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFFB7D68D), Color(0xFF7DB35A)))
                        )
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (file.progress >= 1f) {
            Icon(Icons.Filled.Check, "Done", tint = DZ.Green)
        } else {
            Button(
                onClick = { paused = !paused },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = DZ.Orange),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) { Text(if (paused) "RESUME" else "PAUSE", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
    }
}

// =====================================================================
// Files tab
// =====================================================================
@Composable
fun FilesScreen(
    files: List<SharedFile>,
    onRemove: (SharedFile) -> Unit,
    onDownload: (SharedFile) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo() }
        SharedFilesCard(
            files = files.reversed(),
            limit = null,
            onViewAll = null,
            onRemove = onRemove,
            onDownload = onDownload
        )
    }
}

// =====================================================================
// Settings
// =====================================================================
private enum class SettingsDialog { Password, Port, JoinPassword, ClearFiles, Logout, Team, Help }

// TODO: put your real names here
private val teamMembers = listOf(
    "Android Host App (feature/android-host): Diane G. Cleofe",
    "HTTP Server (feature/backend): Angelica Bautista",
    "Joiner Website (feature/joiner-web): Rheigne Ysabel Abril"
)

@Composable
fun SettingsScreen(
    username: String,
    email: String,
    serverOn: Boolean,
    settings: ServerSettings,
    onSettingsChange: (ServerSettings) -> Unit,
    files: List<SharedFile>,
    onChangePassword: (String, String) -> Unit,
    onClearFiles: () -> Unit,
    onLogout: () -> Unit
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
        checkedTrackColor = DZ.Green,
        checkedThumbColor = Color.White
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo() }
        Text("SETTINGS", fontSize = 26.sp, fontWeight = FontWeight.Black, fontFamily = titleFont, color = DZ.Navy)

        // ---------- Account ----------
        SettingsCard("Account", Icons.Filled.Person) {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).background(DZ.Navy, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        username.take(1).uppercase().ifBlank { "?" },
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(username.ifBlank { "User" }, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = DZ.Navy)
                    Text(email.ifBlank { "No email added" }, fontSize = 12.sp)
                }
            }
            SettingsRow(Icons.Filled.Lock, "Change password", onClick = { dialog = SettingsDialog.Password })
            SettingsRow(
                Icons.Filled.PowerSettingsNew, "Log out",
                titleColor = DZ.Orange, onClick = { dialog = SettingsDialog.Logout }
            )
        }

        // ---------- Server ----------
        SettingsCard("Server", Icons.Filled.Wifi) {
            if (serverOn) {
                Text(
                    "Turn the server off to change the port or password.",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DZ.Orange,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            SettingsRow(
                Icons.Filled.Wifi, "Port", "${settings.port}",
                enabled = !serverOn, onClick = { dialog = SettingsDialog.Port }
            )
            SettingsRow(
                Icons.Filled.Lock, "Require password to join", "Joiners must enter a password",
                enabled = !serverOn,
                trailing = {
                    Switch(
                        checked = settings.requirePassword,
                        enabled = !serverOn,
                        colors = switchColors,
                        onCheckedChange = { on ->
                            if (on && settings.joinPassword.isBlank()) {
                                dialog = SettingsDialog.JoinPassword
                            } else {
                                onSettingsChange(settings.copy(requirePassword = on))
                            }
                        }
                    )
                }
            )
            if (settings.requirePassword) {
                SettingsRow(
                    Icons.Filled.Edit, "Join password",
                    if (settings.joinPassword.isBlank()) "Not set" else "\u2022\u2022\u2022\u2022\u2022\u2022",
                    enabled = !serverOn, onClick = { dialog = SettingsDialog.JoinPassword }
                )
            }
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
                enabled = shared.isNotEmpty(), titleColor = DZ.Orange,
                onClick = { dialog = SettingsDialog.ClearFiles }
            )
        }

        // ---------- About ----------
        SettingsCard("About", Icons.Filled.Info) {
            SettingsRow(Icons.Filled.Info, "App version", "DropZone v$version")
            SettingsRow(Icons.Filled.Groups, "Team", "See who made DropZone", onClick = { dialog = SettingsDialog.Team })
            SettingsRow(Icons.Filled.Link, "Help", "How to share files", onClick = { dialog = SettingsDialog.Help })
        }
    }

    // ---------- Dialogs ----------
    when (dialog) {
        SettingsDialog.Password -> PasswordDialog(
            onDismiss = { dialog = null },
            onConfirm = { old, new ->
                onChangePassword(old, new)
                dialog = null
                Toast.makeText(context, "Password changed", Toast.LENGTH_SHORT).show()
            }
        )
        SettingsDialog.Port -> PortDialog(
            current = settings.port,
            onDismiss = { dialog = null },
            onConfirm = { onSettingsChange(settings.copy(port = it)); dialog = null }
        )
        SettingsDialog.JoinPassword -> JoinPasswordDialog(
            current = settings.joinPassword,
            onDismiss = { dialog = null },
            onConfirm = {
                onSettingsChange(settings.copy(requirePassword = true, joinPassword = it))
                dialog = null
            }
        )
        SettingsDialog.ClearFiles -> ConfirmDialog(
            title = "Clear all shared files?",
            message = "This removes ${shared.size} ${if (shared.size == 1) "file" else "files"} from your shared list.",
            confirmText = "Clear",
            onConfirm = { onClearFiles(); dialog = null },
            onDismiss = { dialog = null }
        )
        SettingsDialog.Logout -> ConfirmDialog(
            title = "Log out?",
            message = if (serverOn) "Your server will be turned off." else "You will return to the login screen.",
            confirmText = "Log out",
            onConfirm = { dialog = null; onLogout() },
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
                "1. Add files in the Upload tab.",
                "2. Turn the server ON in the Home tab.",
                "3. Share the link or QR code with other devices.",
                "4. They open it on the same Wi-Fi to download your files."
            ),
            onDismiss = { dialog = null }
        )
        null -> {}
    }
}

@Composable
private fun SettingsCard(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(DZ.Panel, RoundedCornerShape(20.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = DZ.Navy, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, fontWeight = FontWeight.Bold, color = DZ.Navy)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = DZ.Navy)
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
            .alpha(if (enabled) 1f else 0.5f)
            .then(if (onClick != null && enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = titleColor, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = titleColor)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp)
        }
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Text("\u203A", fontSize = 22.sp, color = DZ.Navy)
        }
    }
}

@Composable
private fun DialogField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    password: Boolean = false,
    number: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                number -> KeyboardType.Number
                password -> KeyboardType.Password
                else -> KeyboardType.Text
            }
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PasswordDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var old by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DZ.Beige,
        title = { Text("Change password", fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogField("Current password", old, { old = it }, password = true)
                DialogField("New password", newPass, { newPass = it }, password = true)
                DialogField("Confirm new password", confirm, { confirm = it }, password = true)
                error?.let { Text(it, color = DZ.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = when {
                    old.isBlank() || newPass.isBlank() -> "Please fill in all fields"
                    newPass.length < 6 -> "Password must be at least 6 characters"
                    newPass != confirm -> "Passwords do not match"
                    else -> null
                }
                if (error == null) onConfirm(old, newPass)
            }) { Text("Save", color = DZ.Navy, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Slate) } }
    )
}

@Composable
private fun PortDialog(current: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DZ.Beige,
        title = { Text("Server port", fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogField("Port (1024 - 65535)", text, { text = it.filter(Char::isDigit).take(5) }, number = true)
                error?.let { Text(it, color = DZ.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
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
            }) { Text("Save", color = DZ.Navy, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Slate) } }
    )
}

@Composable
private fun JoinPasswordDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DZ.Beige,
        title = { Text("Join password", fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Devices must enter this to open your link.", fontSize = 12.sp)
                DialogField("Password", text, { text = it }, password = true)
                error?.let { Text(it, color = DZ.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.length < 4) error = "Use at least 4 characters" else onConfirm(text)
            }) { Text("Save", color = DZ.Navy, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Slate) } }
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
        containerColor = DZ.Beige,
        title = { Text(title, fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText, color = DZ.Orange, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DZ.Slate) } }
    )
}

@Composable
private fun InfoDialog(title: String, lines: List<String>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DZ.Beige,
        title = { Text(title, fontWeight = FontWeight.Bold, color = DZ.Navy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach { Text(it, fontSize = 14.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = DZ.Navy, fontWeight = FontWeight.Bold) } }
    )
}
