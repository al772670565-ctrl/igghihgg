package com.example.data.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.local.quran.QuranReadOnlyDatabase
import com.example.data.local.user.AudioCacheEntity
import com.example.data.local.user.MishkahUserDatabase
import com.example.data.local.user.RecitationModelEntity
import com.example.data.local.user.SurahAudioDownloadEntity
import com.example.domain.model.ReciterCatalog
import com.example.recitation.SherpaQuranAsrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker for prefetching individual ayah audio files locally for offline playback.
 */
class AudioDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_AUDIO_URL) ?: return Result.failure()
        val reciterId = inputData.getInt(KEY_RECITER_ID, 7)
        val verseKey = inputData.getString(KEY_VERSE_KEY) ?: return Result.failure()
        val cacheKey = "${reciterId}_$verseKey"

        val audioDir = File(applicationContext.filesDir, "audio_cache/$reciterId").apply { mkdirs() }
        val outFile = File(audioDir, "${verseKey.replace(':', '_')}.mp3")

        if (outFile.exists() && outFile.length() > 0L) {
            MishkahUserDatabase.getInstance(applicationContext).downloadMetadataDao().upsertAudioCache(
                AudioCacheEntity(cacheKey, reciterId, verseKey, outFile.absolutePath)
            )
            return Result.success()
        }

        return try {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return Result.retry()
                val body = resp.body ?: return Result.retry()
                outFile.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            MishkahUserDatabase.getInstance(applicationContext).downloadMetadataDao().upsertAudioCache(
                AudioCacheEntity(cacheKey, reciterId, verseKey, outFile.absolutePath)
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_AUDIO_URL = "audio_url"
        const val KEY_RECITER_ID = "reciter_id"
        const val KEY_VERSE_KEY = "verse_key"

        fun enqueuePrefetch(context: Context, reciterId: Int, verseKey: String, url: String) {
            val work = OneTimeWorkRequestBuilder<AudioDownloadWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setInputData(
                    workDataOf(
                        KEY_AUDIO_URL to url,
                        KEY_RECITER_ID to reciterId,
                        KEY_VERSE_KEY to verseKey
                    )
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "audio_prefetch_${reciterId}_$verseKey",
                ExistingWorkPolicy.KEEP,
                work
            )
        }
    }
}

/**
 * WorkManager worker for downloading an entire Surah's ayah MP3s for offline playback.
 */
class SurahAudioDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val reciterId = inputData.getInt(KEY_RECITER_ID, 7)
        val surahId = inputData.getInt(KEY_SURAH_ID, 1)
        val key = "${reciterId}_$surahId"

        val reciter = ReciterCatalog.findById(reciterId)
        val quranDao = QuranReadOnlyDatabase.getInstance(applicationContext).quranDao()
        val downloadDao = MishkahUserDatabase.getInstance(applicationContext).downloadMetadataDao()
        val ayahs = quranDao.getAyahsForSurah(surahId)
        if (ayahs.isEmpty()) return Result.failure()

        val audioDir = File(applicationContext.filesDir, "audio_cache/$reciterId").apply { mkdirs() }
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()

        var downloadedCount = 0
        var totalSize = 0L

        downloadDao.upsertSurahDownload(
            SurahAudioDownloadEntity(
                downloadKey = key,
                reciterId = reciterId,
                surahId = surahId,
                downloadedAyahs = 0,
                totalAyahs = ayahs.size,
                sizeBytes = 0L,
                status = "DOWNLOADING"
            )
        )

        return try {
            for (ayah in ayahs) {
                if (isStopped) {
                    downloadDao.upsertSurahDownload(
                        SurahAudioDownloadEntity(key, reciterId, surahId, downloadedCount, ayahs.size, totalSize, "FAILED")
                    )
                    return Result.retry()
                }
                val outFile = File(audioDir, "${ayah.verseKey.replace(':', '_')}.mp3")
                if (!outFile.exists() || outFile.length() == 0L) {
                    val url = reciter.buildAyahAudioUrl(ayah.surahId, ayah.ayahNumber)
                    val req = Request.Builder().url(url).build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                        val body = resp.body ?: throw IllegalStateException("Empty body")
                        outFile.outputStream().use { out -> body.byteStream().copyTo(out) }
                    }
                }
                totalSize += outFile.length()
                downloadedCount += 1
                downloadDao.upsertAudioCache(
                    AudioCacheEntity("${reciterId}_${ayah.verseKey}", reciterId, ayah.verseKey, outFile.absolutePath)
                )
                if (downloadedCount % 5 == 0 || downloadedCount == ayahs.size) {
                    downloadDao.upsertSurahDownload(
                        SurahAudioDownloadEntity(
                            downloadKey = key,
                            reciterId = reciterId,
                            surahId = surahId,
                            downloadedAyahs = downloadedCount,
                            totalAyahs = ayahs.size,
                            sizeBytes = totalSize,
                            status = if (downloadedCount == ayahs.size) "READY" else "DOWNLOADING"
                        )
                    )
                }
            }
            Result.success()
        } catch (_: Exception) {
            downloadDao.upsertSurahDownload(
                SurahAudioDownloadEntity(key, reciterId, surahId, downloadedCount, ayahs.size, totalSize, "FAILED")
            )
            Result.retry()
        }
    }

    companion object {
        const val KEY_RECITER_ID = "reciter_id"
        const val KEY_SURAH_ID = "surah_id"

        fun enqueueSurahDownload(context: Context, reciterId: Int, surahId: Int, wifiOnly: Boolean) {
            val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val work = OneTimeWorkRequestBuilder<SurahAudioDownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setInputData(workDataOf(KEY_RECITER_ID to reciterId, KEY_SURAH_ID to surahId))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "surah_audio_${reciterId}_$surahId",
                ExistingWorkPolicy.KEEP,
                work
            )
        }
    }
}

/**
 * WorkManager worker downloading the real offline Quranic ASR model (`Abdou/quran-asr-small`, MIT)
 * with HTTP Range resume support, SHA-256 cryptographic verification, and Sherpa-ONNX self-test.
 */
class RecitationModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = MishkahUserDatabase.getInstance(applicationContext).downloadMetadataDao()
        val manager = RecitationModelPlanManager(applicationContext)
        val modelDir = manager.modelDirectory().apply { mkdirs() }
        val finalFile = manager.modelFile()
        val partFile = File(modelDir, "model.int8.onnx.part")

        if (finalFile.exists() && manager.verifySha256(finalFile, RecitationModelPlanManager.EXPECTED_SHA256)) {
            val engine = SherpaQuranAsrEngine(applicationContext)
            val passed = engine.runSelfTest(finalFile)
            engine.release()
            dao.upsertRecitationModel(
                manager.baseEntity().copy(
                    downloadedBytes = finalFile.length(),
                    localPath = finalFile.absolutePath,
                    status = "READY",
                    selfTestPassed = passed,
                    errorMessage = if (passed) null else "اكتمل التحقق من التوقيع، فشل الاختبار الذاتي على المعمارية الحالية"
                )
            )
            return Result.success()
        }

        val existingPartLen = if (partFile.exists()) partFile.length() else 0L
        dao.upsertRecitationModel(
            manager.baseEntity().copy(
                downloadedBytes = existingPartLen,
                localPath = null,
                status = "DOWNLOADING",
                errorMessage = null
            )
        )

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        return try {
            val reqBuilder = Request.Builder()
                .url(RecitationModelPlanManager.MODEL_DOWNLOAD_URL)
                .header("User-Agent", "MishkahQuranApp/1.0")
            if (existingPartLen > 0L) {
                reqBuilder.header("Range", "bytes=$existingPartLen-")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    dao.upsertRecitationModel(
                        manager.baseEntity().copy(
                            downloadedBytes = existingPartLen,
                            status = "FAILED",
                            errorMessage = "فشل الخادم برمز ${resp.code}"
                        )
                    )
                    return Result.retry()
                }
                val append = resp.code == 206 && existingPartLen > 0L
                val body = resp.body ?: return Result.retry()
                var totalRead = if (append) existingPartLen else 0L
                var lastDbSync = totalRead

                FileOutputStream(partFile, append).use { out ->
                    val buffer = ByteArray(32 * 1024)
                    val stream = body.byteStream()
                    while (true) {
                        if (isStopped) {
                            dao.upsertRecitationModel(
                                manager.baseEntity().copy(
                                    downloadedBytes = totalRead,
                                    status = "SCHEDULED",
                                    errorMessage = "تم إيقاف التنزيل مؤقتًا ويمكن استكماله"
                                )
                            )
                            return Result.retry()
                        }
                        val read = stream.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        totalRead += read
                        if (totalRead - lastDbSync >= 512 * 1024L) {
                            lastDbSync = totalRead
                            dao.upsertRecitationModel(
                                manager.baseEntity().copy(
                                    downloadedBytes = totalRead,
                                    status = "DOWNLOADING",
                                    errorMessage = null
                                )
                            )
                        }
                    }
                    out.flush()
                }
            }

            dao.upsertRecitationModel(
                manager.baseEntity().copy(
                    downloadedBytes = partFile.length(),
                    status = "VERIFYING",
                    errorMessage = null
                )
            )

            if (!manager.verifySha256(partFile, RecitationModelPlanManager.EXPECTED_SHA256)) {
                partFile.delete()
                dao.upsertRecitationModel(
                    manager.baseEntity().copy(
                        downloadedBytes = 0L,
                        localPath = null,
                        status = "FAILED",
                        selfTestPassed = false,
                        errorMessage = "فشل التحقق من سلامة البصمة (SHA-256)؛ يرجى إعادة التنزيل."
                    )
                )
                return Result.failure()
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val engine = SherpaQuranAsrEngine(applicationContext)
            val passed = engine.runSelfTest(finalFile)
            engine.release()

            dao.upsertRecitationModel(
                manager.baseEntity().copy(
                    downloadedBytes = finalFile.length(),
                    localPath = finalFile.absolutePath,
                    status = "READY",
                    selfTestPassed = passed,
                    errorMessage = if (passed) null else "تم التحقق من الملف، لكن الاختبار المباشر غير متاح على هذه البيئة"
                )
            )
            Result.success()
        } catch (e: Exception) {
            dao.upsertRecitationModel(
                manager.baseEntity().copy(
                    downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
                    status = "FAILED",
                    errorMessage = "تعذر التنزيل: ${e.localizedMessage ?: "خطأ في الشبكة"}"
                )
            )
            Result.retry()
        }
    }
}

/**
 * Manages lifecycle of the local Quranic ASR model (`Abdou/quran-asr-small`, Zipformer-CTC int8):
 * auto-check at install, WorkManager background schedule, manual trigger, SHA-256 verify, delete & redownload.
 */
class RecitationModelPlanManager(private val context: Context) {
    private val dao = MishkahUserDatabase.getInstance(context).downloadMetadataDao()

    fun modelDirectory(): File = File(context.filesDir, "models/quran-asr-small")
    fun modelFile(): File = File(modelDirectory(), "model.int8.onnx")

    fun baseEntity(): RecitationModelEntity = RecitationModelEntity(
        modelId = DEFAULT_MODEL_ID,
        displayNameArabic = "نموذج التسميع القرآني المحلي (Abdou/quran-asr-small — Zipformer CTC int8)",
        version = MODEL_VERSION,
        expectedSizeBytes = EXPECTED_SIZE_BYTES,
        downloadedBytes = 0L,
        localPath = null,
        status = "NOT_DOWNLOADED",
        sha256 = EXPECTED_SHA256,
        selfTestPassed = false,
        errorMessage = null
    )

    suspend fun ensureDefaultModelPlanRegistered(autoScheduleIfEnabled: Boolean = false, wifiOnly: Boolean = true) {
        withContext(Dispatchers.IO) {
            val file = modelFile()
            val existing = dao.getRecitationModel(DEFAULT_MODEL_ID)
            if (file.exists() && file.length() == EXPECTED_SIZE_BYTES && verifySha256(file, EXPECTED_SHA256)) {
                dao.upsertRecitationModel(
                    baseEntity().copy(
                        downloadedBytes = file.length(),
                        localPath = file.absolutePath,
                        status = "READY",
                        selfTestPassed = existing?.selfTestPassed ?: false,
                        errorMessage = null
                    )
                )
                return@withContext
            }

            if (existing == null || existing.version != MODEL_VERSION) {
                val partFile = File(modelDirectory(), "model.int8.onnx.part")
                val partialBytes = if (partFile.exists()) partFile.length() else 0L
                dao.upsertRecitationModel(
                    baseEntity().copy(
                        downloadedBytes = partialBytes,
                        status = if (autoScheduleIfEnabled) "SCHEDULED" else "NOT_DOWNLOADED"
                    )
                )
                if (autoScheduleIfEnabled) {
                    scheduleDownload(wifiOnly = wifiOnly, replaceExisting = false)
                }
            }
        }
    }

    fun scheduleDownload(wifiOnly: Boolean, replaceExisting: Boolean = false) {
        val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<RecitationModelDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_MODEL_WORK_NAME,
            if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request
        )
    }

    suspend fun verifyLocalModelIntegrity(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val file = modelFile()
        if (!file.exists()) {
            dao.upsertRecitationModel(baseEntity().copy(status = "NOT_DOWNLOADED"))
            return@withContext false to "الملف غير موجود محليًا."
        }
        val shaOk = verifySha256(file, EXPECTED_SHA256)
        if (!shaOk) {
            dao.upsertRecitationModel(
                baseEntity().copy(
                    downloadedBytes = file.length(),
                    localPath = file.absolutePath,
                    status = "FAILED",
                    selfTestPassed = false,
                    errorMessage = "فشل تطابق البصمة الرقمية SHA-256"
                )
            )
            return@withContext false to "البصمة الرقمية للملف غير مطابقة؛ يُنصح بإعادة التنزيل."
        }
        val engine = SherpaQuranAsrEngine(context)
        val selfTestOk = engine.runSelfTest(file)
        engine.release()
        dao.upsertRecitationModel(
            baseEntity().copy(
                downloadedBytes = file.length(),
                localPath = file.absolutePath,
                status = "READY",
                selfTestPassed = selfTestOk,
                errorMessage = if (selfTestOk) null else "تم التحقق من SHA-256؛ لم ينفذ الاختبار الذاتي على هذه البيئة"
            )
        )
        true to if (selfTestOk) {
            "تم التحقق من سلامة الملف (SHA-256) واختبار الاستدلال بنجاح."
        } else {
            "تم التحقق من سلامة الملف (SHA-256) بنجاح."
        }
    }

    suspend fun deleteModel() = withContext(Dispatchers.IO) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_MODEL_WORK_NAME)
        modelDirectory().deleteRecursively()
        dao.upsertRecitationModel(baseEntity())
    }

    suspend fun redownloadModel(wifiOnly: Boolean) {
        deleteModel()
        dao.upsertRecitationModel(baseEntity().copy(status = "SCHEDULED"))
        scheduleDownload(wifiOnly = wifiOnly, replaceExisting = true)
    }

    fun verifySha256(file: File, expectedHex: String): Boolean {
        if (!file.exists()) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(expectedHex, ignoreCase = true)
    }

    companion object {
        const val DEFAULT_MODEL_ID = "abdou_quran_asr_small_int8"
        const val MODEL_VERSION = "1.0.0-zipformer-ctc-int8"
        const val EXPECTED_SIZE_BYTES = 36_081_762L
        const val EXPECTED_SHA256 = "88f9df290d57b8890275d79187b77515aeeb12626a42bc76cbd0f8bfcaff00f0"
        const val MODEL_DOWNLOAD_URL = "https://huggingface.co/Abdou/quran-asr-small/resolve/main/model.int8.onnx"
        const val UNIQUE_MODEL_WORK_NAME = "mishkah_quran_asr_model_download"
    }
}
