package com.growlock.radar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.room.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream
import java.util.regex.Pattern

// ==========================================
// 1. MODEL DATA & STATUS ANALISIS
// ==========================================

enum class LockType(val displayName: String) {
    SMALL_LOCK("Small Lock"),
    BIG_LOCK("Big Lock"),
    HUGE_LOCK("Huge Lock"),
    UNKNOWN("Unknown Lock")
}

enum class PriorityLevel(val label: String, val rank: Int) {
    POTENTIALLY_ELIGIBLE("POTENTIALLY ELIGIBLE", 3),
    APPROACHING("APPROACHING", 2),
    LOW_PRIORITY("LOW PRIORITY", 1),
    UNKNOWN("INSUFFICIENT DATA", 0)
}

enum class AnalysisStatus(val label: String) {
    INACTIVE_DATA_CONFIRMED("INACTIVE DATA CONFIRMED"),
    ACCESS_ACTIVITY_UNKNOWN("ACCESS ACTIVITY UNKNOWN"),
    POTENTIALLY_ELIGIBLE("POTENTIALLY ELIGIBLE"),
    NOT_ELIGIBLE("NOT ELIGIBLE"),
    INSUFFICIENT_DATA("INSUFFICIENT DATA")
}

data class AnalysisReport(
    val lockType: LockType,
    val rawLastPlayed: String?,
    val estimatedInactiveDays: Int?,
    val priority: PriorityLevel,
    val primaryStatus: AnalysisStatus,
    val secondaryFlags: List<AnalysisStatus>,
    val confidenceScore: Float,
    val advisoryNote: String
)

// ==========================================
// 2. MESIN ANALISIS 180 HARI
// ==========================================

object InactiveLockAnalyzer {

    private val yearRegex = Pattern.compile("(\\d+)\\s*(?:year|yr|y)s?", Pattern.CASE_INSENSITIVE)
    private val monthRegex = Pattern.compile("(\\d+)\\s*(?:month|mo)s?", Pattern.CASE_INSENSITIVE)
    private val weekRegex = Pattern.compile("(\\d+)\\s*(?:week|wk|w)s?", Pattern.CASE_INSENSITIVE)
    private val dayRegex = Pattern.compile("(\\d+)\\s*(?:day|d)s?", Pattern.CASE_INSENSITIVE)

    fun parseDaysFromText(rawText: String?): Int? {
        if (rawText.isNullOrBlank()) return null
        val cleaned = rawText.lowercase().trim()

        if (cleaned.contains("online") || cleaned.contains("today") || cleaned.contains("hour") || cleaned.contains("minute")) {
            return 0
        }

        var totalDays = 0
        var matchedAny = false

        extractNumber(yearRegex, cleaned)?.let { totalDays += it * 365; matchedAny = true }
        extractNumber(monthRegex, cleaned)?.let { totalDays += it * 30; matchedAny = true }
        extractNumber(weekRegex, cleaned)?.let { totalDays += it * 7; matchedAny = true }
        extractNumber(dayRegex, cleaned)?.let { totalDays += it; matchedAny = true }

        if (!matchedAny) {
            cleaned.toIntOrNull()?.let { return it }
        }
        return if (matchedAny) totalDays else null
    }

    private fun extractNumber(pattern: Pattern, input: String): Int? {
        val matcher = pattern.matcher(input)
        return if (matcher.find()) matcher.group(1)?.toIntOrNull() else null
    }

    fun evaluate(
        lockType: LockType,
        rawLastPlayed: String?,
        manualDaysOverride: Int? = null,
        confidenceScore: Float,
        allAccessConfirmedInactive: Boolean = false
    ): AnalysisReport {
        val days = manualDaysOverride ?: parseDaysFromText(rawLastPlayed)

        if (days == null || lockType == LockType.UNKNOWN) {
            return AnalysisReport(
                lockType = lockType,
                rawLastPlayed = rawLastPlayed,
                estimatedInactiveDays = days,
                priority = PriorityLevel.UNKNOWN,
                primaryStatus = AnalysisStatus.INSUFFICIENT_DATA,
                secondaryFlags = listOf(AnalysisStatus.ACCESS_ACTIVITY_UNKNOWN),
                confidenceScore = confidenceScore,
                advisoryNote = "Data waktu atau jenis lock tidak lengkap. Gunakan input manual untuk melengkapi analisis."
            )
        }

        val flags = mutableListOf(AnalysisStatus.INACTIVE_DATA_CONFIRMED)
        if (!allAccessConfirmedInactive) {
            flags.add(AnalysisStatus.ACCESS_ACTIVITY_UNKNOWN)
        }

        return when {
            days >= 180 -> AnalysisReport(
                lockType = lockType,
                rawLastPlayed = rawLastPlayed ?: "$days days",
                estimatedInactiveDays = days,
                priority = PriorityLevel.POTENTIALLY_ELIGIBLE,
                primaryStatus = AnalysisStatus.POTENTIALLY_ELIGIBLE,
                secondaryFlags = flags,
                confidenceScore = confidenceScore,
                advisoryNote = if (allAccessConfirmedInactive) {
                    "Pemilik melewati 180 hari dan akses lain ditandai tidak aktif. Tetap verifikasi langsung di dalam game."
                } else {
                    "Pemilik melewati 180 hari, namun aktivitas pemain yang punya akses (admin/access) belum diketahui. Tidak menjamin lock pasti bisa dihancurkan."
                }
            )
            days in 150..179 -> AnalysisReport(
                lockType = lockType,
                rawLastPlayed = rawLastPlayed ?: "$days days",
                estimatedInactiveDays = days,
                priority = PriorityLevel.APPROACHING,
                primaryStatus = AnalysisStatus.NOT_ELIGIBLE,
                secondaryFlags = flags,
                confidenceScore = confidenceScore,
                advisoryNote = "Mendekati 180 hari (sisa estimasi ${180 - days} hari). Simpan ke radar untuk pemantauan."
            )
            else -> AnalysisReport(
                lockType = lockType,
                rawLastPlayed = rawLastPlayed ?: "$days days",
                estimatedInactiveDays = days,
                priority = PriorityLevel.LOW_PRIORITY,
                primaryStatus = AnalysisStatus.NOT_ELIGIBLE,
                secondaryFlags = flags,
                confidenceScore = confidenceScore,
                advisoryNote = "Belum memenuhi syarat 180 hari ketidakaktifan."
            )
        }
    }
}

// ==========================================
// 3. MESIN OCR & DETEKSI VISUAL (ML KIT + HSV)
// ==========================================

data class VisionScanOutput(
    val detectedLockType: LockType,
    val extractedLastPlayed: String?,
    val fullOcrText: String,
    val confidenceScore: Float
)

class LockVisionAndOcrEngine {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private val lastPlayedLinePattern = Pattern.compile(
        "(?:last\\s*(?:played|online|seen)|offline\\s*for)[:\\s\\-]*(.+)",
        Pattern.CASE_INSENSITIVE
    )

    suspend fun scanScreenshot(bitmap: Bitmap): VisionScanOutput {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(image).await()
        val fullText = visionText.text
        val lowerText = fullText.lowercase()

        val ocrLockResult: Pair<LockType, Float> = when {
            lowerText.contains("huge lock") -> LockType.HUGE_LOCK to 0.92f
            lowerText.contains("big lock") -> LockType.BIG_LOCK to 0.92f
            lowerText.contains("small lock") -> LockType.SMALL_LOCK to 0.92f
            else -> LockType.UNKNOWN to 0.0f
        }

        val visualResult = classifyLockByHsvProfile(bitmap)

        val finalLockType: LockType
        val lockConfidence: Float

        if (ocrLockResult.first != LockType.UNKNOWN) {
            finalLockType = ocrLockResult.first
            lockConfidence = if (visualResult.first == finalLockType) 0.97f else ocrLockResult.second
        } else {
            finalLockType = visualResult.first
            lockConfidence = visualResult.second
        }

        var extractedLastPlayed: String? = null
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val matcher = lastPlayedLinePattern.matcher(line.text)
                if (matcher.find()) {
                    extractedLastPlayed = matcher.group(1)?.trim()
                    break
                }
                if (line.text.contains("days ago", ignoreCase = true) ||
                    (line.text.contains("year", ignoreCase = true) && line.text.contains("ago", ignoreCase = true))
                ) {
                    extractedLastPlayed = line.text.trim()
                }
            }
            if (extractedLastPlayed != null) break
        }

        val ocrTimeWeight = if (extractedLastPlayed != null) 0.15f else -0.20f
        val combinedConfidence = (lockConfidence + ocrTimeWeight).coerceIn(0.10f, 0.99f)

        return VisionScanOutput(
            detectedLockType = finalLockType,
            extractedLastPlayed = extractedLastPlayed,
            fullOcrText = fullText,
            confidenceScore = combinedConfidence
        )
    }

    private fun classifyLockByHsvProfile(bitmap: Bitmap): Pair<LockType, Float> {
        val scaled = Bitmap.createScaledBitmap(bitmap, 160, 90, true)
        var copperPixels = 0
        var goldPixels = 0
        var crimsonPixels = 0
        val hsv = FloatArray(3)

        val startX = (scaled.width * 0.2f).toInt()
        val endX = (scaled.width * 0.8f).toInt()
        val startY = (scaled.height * 0.2f).toInt()
        val endY = (scaled.height * 0.8f).toInt()

        for (y in startY until endY) {
            for (x in startX until endX) {
                Color.colorToHSV(scaled.getPixel(x, y), hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]

                if (sat > 0.45f && value > 0.30f) {
                    when {
                        hue in 18f..36f && value < 0.85f -> copperPixels++
                        hue in 42f..58f && value > 0.65f -> goldPixels++
                        (hue <= 12f || hue >= 348f) && sat > 0.60f -> crimsonPixels++
                    }
                }
            }
        }
        scaled.recycle()

        val maxHits = maxOf(copperPixels, goldPixels, crimsonPixels)
        if (maxHits < 15) return LockType.UNKNOWN to 0.20f

        val totalHits = (copperPixels + goldPixels + crimsonPixels).coerceAtLeast(1)
        val ratio = maxHits.toFloat() / totalHits.toFloat()
        val visualConfidence = (0.45f + (ratio * 0.30f)).coerceAtMost(0.75f)

        return when (maxHits) {
            crimsonPixels -> LockType.HUGE_LOCK to visualConfidence
            goldPixels -> LockType.BIG_LOCK to visualConfidence
            else -> LockType.SMALL_LOCK to visualConfidence
        }
    }
}

// ==========================================
// 4. PENYIMPANAN BUKTI SCREENSHOT
// ==========================================

object ScreenshotStorage {
    fun saveFromUri(context: Context, uri: Uri): Pair<Bitmap, String>? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (bitmap == null) return null

            val dir = File(context.filesDir, "evidence")
            if (!dir.exists()) dir.mkdirs()

            val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            bitmap to file.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}

// ==========================================
// 5. DATABASE LOKAL (ROOM SQLITE)
// ==========================================

@Entity(tableName = "scanned_locks")
data class ScannedLockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val worldName: String,
    val lockType: String,
    val lastPlayedRaw: String,
    val estimatedInactiveDays: Int,
    val detectionTimestamp: Long,
    val screenshotPath: String,
    val priorityLevel: String,
    val priorityRank: Int,
    val analysisStatus: String,
    val secondaryFlags: String,
    val confidenceScore: Float,
    val notes: String = ""
)

@Dao
interface ScannedLockDao {
    @Query("SELECT * FROM scanned_locks ORDER BY priorityRank DESC, estimatedInactiveDays DESC, detectionTimestamp DESC")
    fun getAllSortedByPriority(): Flow<List<ScannedLockEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(lock: ScannedLockEntity): Long

    @Delete
    suspend fun delete(lock: ScannedLockEntity)
}

@Database(entities = [ScannedLockEntity::class], version = 1, exportSchema = false)
abstract class GrowLockDatabase : RoomDatabase() {
    abstract fun lockDao(): ScannedLockDao

    companion object {
        @Volatile private var INSTANCE: GrowLockDatabase? = null

        fun getInstance(context: Context): GrowLockDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    GrowLockDatabase::class.java,
                    "growlock_radar.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
