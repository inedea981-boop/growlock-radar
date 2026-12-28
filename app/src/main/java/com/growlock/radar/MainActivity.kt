package com.growlock.radar

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// Palet Warna Dark Futuristic (Hitam, Emerald, Cyan)
val BgDark = Color(0xFF070B0E)
val SurfaceDark = Color(0xFF0F171E)
val SurfaceBorder = Color(0xFF1E2D3A)
val Emerald = Color(0xFF10B981)
val Cyan = Color(0xFF06B6D4)
val Amber = Color(0xFFF59E0B)
val DangerRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFE2E8F0)
val TextMuted = Color(0xFF94A3B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = GrowLockDatabase.getInstance(applicationContext)
        val visionEngine = LockVisionAndOcrEngine()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Emerald,
                    secondary = Cyan,
                    background = BgDark,
                    surface = SurfaceDark,
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            ) {
                GrowLockRadarApp(db = db, visionEngine = visionEngine)
            }
        }
    }
}

@Composable
fun GrowLockRadarApp(db: GrowLockDatabase, visionEngine: LockVisionAndOcrEngine) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val allLocks by db.lockDao().getAllSortedByPriority().collectAsState(initial = emptyList())
    var selectedDetail by remember { mutableStateOf<ScannedLockEntity?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = BgDark,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Radar, contentDescription = null, tint = Cyan, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "GROWLOCK RADAR",
                        color = TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        letterSpacing = 1.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        "INACTIVE LOCK DETECTION SYSTEM",
                        color = Emerald,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, contentColor = TextPrimary) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = "Dashboard") },
                    label = { Text("Dashboard") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Emerald, selectedTextColor = Emerald, indicatorColor = BgDark)
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.DocumentScanner, contentDescription = "Scanner") },
                    label = { Text("Scanner") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = BgDark)
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Storage, contentDescription = "Database") },
                    label = { Text("Database") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Emerald, selectedTextColor = Emerald, indicatorColor = BgDark)
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Eco, contentDescription = "Profit") },
                    label = { Text("Profit") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = BgDark)
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    locks = allLocks,
                    onOpenScanner = { selectedTab = 1 },
                    onSelectLock = { selectedDetail = it }
                )
                1 -> ScannerScreen(
                    visionEngine = visionEngine,
                    onSaveLock = { entity ->
                        scope.launch(Dispatchers.IO) {
                            db.lockDao().insert(entity)
                        }
                        selectedTab = 2
                    }
                )
                2 -> DatabaseScreen(
                    locks = allLocks,
                    onSelectLock = { selectedDetail = it }
                )
                3 -> MassingProfitScreen()
            
           }
        }
    }

    selectedDetail?.let { item ->
        LockDetailDialog(
            item = item,
            onDismiss = { selectedDetail = null },
            onDelete = {
                scope.launch(Dispatchers.IO) {
                    db.lockDao().delete(item)
                }
                selectedDetail = null
            }
        )
    }
}

// ==========================================
// 1. DASHBOARD SCREEN
// ==========================================

@Composable
fun DashboardScreen(
    locks: List<ScannedLockEntity>,
    onOpenScanner: () -> Unit,
    onSelectLock: (ScannedLockEntity) -> Unit
) {
    val eligibleCount = locks.count { it.priorityLevel == PriorityLevel.POTENTIALLY_ELIGIBLE.name }
    val approachingCount = locks.count { it.priorityLevel == PriorityLevel.APPROACHING.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("TOTAL SCAN", locks.size.toString(), Cyan, Modifier.weight(1f))
                StatCard("180+ DAYS", eligibleCount.toString(), Emerald, Modifier.weight(1f))
                StatCard("150-179D", approachingCount.toString(), Amber, Modifier.weight(1f))
            }
        }

        item {
            Button(
                onClick = onOpenScanner,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = BgDark),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("SCAN SCREENSHOT BARU", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }

        item {
            Text(
                "PRIORITAS KANDIDAT TERATAS",
                color = Cyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (locks.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Belum ada data pemindaian. Tekan tombol SCAN SCREENSHOT BARU untuk memulai deteksi lock.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(locks.take(10)) { item ->
                LockCandidateCard(item = item, onClick = { onSelectLock(item) })
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
        }
    }
}

// ==========================================
// 2. SCREENSHOT SCANNER SCREEN
// ==========================================

@Composable
fun ScannerScreen(
    visionEngine: LockVisionAndOcrEngine,
    onSaveLock: (ScannedLockEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isScanning by remember { mutableStateOf(false) }
    var savedImagePath by remember { mutableStateOf<String?>(null) }
    var worldName by remember { mutableStateOf("") }
    var selectedLockType by remember { mutableStateOf(LockType.UNKNOWN) }
    var lastPlayedInput by remember { mutableStateOf("") }
    var confidenceScore by remember { mutableFloatStateOf(0f) }
    var accessConfirmedInactive by remember { mutableStateOf(false) }
    var ocrRawLog by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }

    val report = remember(selectedLockType, lastPlayedInput, confidenceScore, accessConfirmedInactive) {
        InactiveLockAnalyzer.evaluate(
            lockType = selectedLockType,
            rawLastPlayed = lastPlayedInput,
            confidenceScore = if (confidenceScore > 0f) confidenceScore else 0.5f,
            allAccessConfirmedInactive = accessConfirmedInactive
        )
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            isScanning = true
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    ScreenshotStorage.saveFromUri(context, uri)
                }
                if (saved != null) {
                    val (bitmap, path) = saved
                    savedImagePath = path
                    val output = withContext(Dispatchers.Default) {
                        visionEngine.scanScreenshot(bitmap)
                    }
                    selectedLockType = output.detectedLockType
                    lastPlayedInput = output.extractedLastPlayed ?: ""
                    confidenceScore = output.confidenceScore
                    ocrRawLog = output.fullOcrText
                }
                isScanning = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = { imagePicker.launch("image/*") },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = BgDark),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.ImageSearch, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("IMPORT SCREENSHOT GROWTOPIA", fontWeight = FontWeight.Bold)
        }

        // Area Preview & Animasi Laser Radar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark),
            contentAlignment = Alignment.Center
        ) {
            if (savedImagePath != null) {
                AsyncImage(
                    model = File(savedImagePath!!),
                    contentDescription = "Screenshot Bukti",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Radar, contentDescription = null, tint = SurfaceBorder, modifier = Modifier.size(56.dp))
                    Text("Belum ada screenshot dipilih", color = TextMuted, fontSize = 12.sp)
                }
            }

            if (isScanning) {
                RadarScanAnimationOverlay()
            }
        }

        // Confidence Score & Hasil Analisis Langsung
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, priorityColor(report.priority)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(report.primaryStatus.label, color = priorityColor(report.priority), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                    Text("CONFIDENCE: ${(report.confidenceScore * 100).toInt()}%", color = Cyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                Text(
                    "Estimasi Tidak Aktif: ${report.estimatedInactiveDays?.let { "$it hari" } ?: "Belum terbaca"} | Prioritas: ${report.priority.label}",
                    color = TextPrimary,
                    fontSize = 12.sp
                )
                Text(
                    "Flags: ${report.secondaryFlags.joinToString(" • ") { it.label }}",
                    color = Amber,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(report.advisoryNote, color = TextMuted, fontSize = 12.sp)
            }
        }

        // Input Manual / Koreksi OCR
        Text("VERIFIKASI & INPUT MANUAL (JIKA OCR MELESET)", color = Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)

        OutlinedTextField(
            value = worldName,
            onValueChange = { worldName = it.uppercase() },
            label = { Text("Nama World (Wajib)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Pilihan Jenis Lock
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(LockType.SMALL_LOCK, LockType.BIG_LOCK, LockType.HUGE_LOCK).forEach { type ->
                FilterChip(
                    selected = selectedLockType == type,
                    onClick = { selectedLockType = type },
                    label = { Text(type.displayName) }
                )
            }
        }

        OutlinedTextField(
            value = lastPlayedInput,
            onValueChange = { lastPlayedInput = it },
            label = { Text("Last Played (contoh: 185 days ago / 1 year / 200)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = accessConfirmedInactive, onCheckedChange = { accessConfirmedInactive = it })
            Text("Semua pemain yang punya akses juga sudah dikonfirmasi tidak aktif", color = TextMuted, fontSize = 12.sp)
        }

        OutlinedTextField(
            value = notesInput,
            onValueChange = { notesInput = it },
            label = { Text("Catatan tambahan (opsional)") },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val entity = ScannedLockEntity(
                    worldName = worldName.ifBlank { "UNKNOWN_WORLD" },
                    lockType = report.lockType.name,
                    lastPlayedRaw = lastPlayedInput.ifBlank { "Unknown" },
                    estimatedInactiveDays = report.estimatedInactiveDays ?: -1,
                    detectionTimestamp = System.currentTimeMillis(),
                    screenshotPath = savedImagePath ?: "",
                    priorityLevel = report.priority.name,
                    priorityRank = report.priority.rank,
                    analysisStatus = report.primaryStatus.label,
                    secondaryFlags = report.secondaryFlags.joinToString(", ") { it.label },
                    confidenceScore = report.confidenceScore,
                    notes = notesInput
                )
                onSaveLock(entity)
            },
            enabled = worldName.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = BgDark),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("SIMPAN KE DATABASE RADAR", fontWeight = FontWeight.Bold)
        }

        if (ocrRawLog.isNotBlank()) {
            Text("Log Teks OCR Terbaca:", color = TextMuted, fontSize = 11.sp)
            Text(ocrRawLog, color = TextMuted.copy(alpha = 0.7f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun RadarScanAnimationOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanline"
    )

    Box(modifier = Modifier.fillMaxSize().background(BgDark.copy(alpha = 0.45f))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val yPos = size.height * progress
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, Cyan, Emerald, Color.Transparent)),
                start = Offset(0f, yPos),
                end = Offset(size.width, yPos),
                strokeWidth = 6f
            )
        }
        Text(
            "SCANNING LOCK & OCR...",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

// ==========================================
// 3. DATABASE SCREEN (SEARCH & FILTER)
// ==========================================

@Composable
fun DatabaseScreen(
    locks: List<ScannedLockEntity>,
    onSelectLock: (ScannedLockEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterPriority by remember { mutableStateOf("ALL") }

    val filtered = remember(locks, searchQuery, filterPriority) {
        locks.filter { item ->
            val matchQuery = searchQuery.isBlank() ||
                item.worldName.contains(searchQuery, ignoreCase = true) ||
                item.lastPlayedRaw.contains(searchQuery, ignoreCase = true)
            val matchPriority = filterPriority == "ALL" || item.priorityLevel == filterPriority
            matchQuery && matchPriority
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Cari nama world...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val filters = listOf(
                "ALL" to "Semua",
                PriorityLevel.POTENTIALLY_ELIGIBLE.name to "180+ Hari",
                PriorityLevel.APPROACHING.name to "Approaching",
                PriorityLevel.LOW_PRIORITY.name to "Low Priority"
            )
            filters.forEach { (key, label) ->
                FilterChip(
                    selected = filterPriority == key,
                    onClick = { filterPriority = key },
                    label = { Text(label) }
                )
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered) { item ->
                LockCandidateCard(item = item, onClick = { onSelectLock(item) })
            }
        }
    }
}

// ==========================================
// KOMPONEN KARTU & DIALOG DETAIL
// ==========================================

@Composable
fun LockCandidateCard(item: ScannedLockEntity, onClick: () -> Unit) {
    val pLevel = runCatching { PriorityLevel.valueOf(item.priorityLevel) }.getOrDefault(PriorityLevel.UNKNOWN)
    val lType = runCatching { LockType.valueOf(item.lockType) }.getOrDefault(LockType.UNKNOWN)
    val accent = priorityColor(pLevel)

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.worldName, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
                Text("${lType.displayName} • ${if (item.estimatedInactiveDays >= 0) "${item.estimatedInactiveDays} hari" else "Data kurang"}", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(item.analysisStatus, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Text("${(item.confidenceScore * 100).toInt()}%", color = Cyan, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun LockDetailDialog(item: ScannedLockEntity, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val dateStr = remember(item.detectionTimestamp) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(item.detectionTimestamp))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("WORLD: ${item.worldName}", color = Cyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.screenshotPath.isNotBlank() && File(item.screenshotPath).exists()) {
                    AsyncImage(
                        model = File(item.screenshotPath),
                        contentDescription = "Bukti",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(8.dp))
                    )
                }
                Text("Jenis Lock: ${item.lockType}", color = TextPrimary, fontSize = 13.sp)
                Text("Last Played: ${item.lastPlayedRaw}", color = TextPrimary, fontSize = 13.sp)
                Text("Estimasi Hari: ${if (item.estimatedInactiveDays >= 0) "${item.estimatedInactiveDays} hari" else "Tidak diketahui"}", color = Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Status Utama: ${item.analysisStatus}", color = Amber, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Text("Flags: ${item.secondaryFlags}", color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Confidence: ${(item.confidenceScore * 100).toInt()}%", color = Cyan, fontSize = 12.sp)
                Text("Tanggal Scan: $dateStr", color = TextMuted, fontSize = 11.sp)
                if (item.notes.isNotBlank()) {
                    Text("Catatan: ${item.notes}", color = TextPrimary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("TUTUP", color = Cyan) }
        },
        dismissButton = {
            TextButton(onClick = onDelete) { Text("HAPUS", color = DangerRed) }
        }
    )
}

fun priorityColor(priority: PriorityLevel): Color = when (priority) {
    PriorityLevel.POTENTIALLY_ELIGIBLE -> Emerald
    PriorityLevel.APPROACHING -> Amber
    PriorityLevel.LOW_PRIORITY -> TextMuted
    PriorityLevel.UNKNOWN -> DangerRed
}
