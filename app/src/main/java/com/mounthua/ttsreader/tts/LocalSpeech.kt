package com.mounthua.ttsreader.tts

import android.content.Context
import com.mounthua.ttsreader.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val REV = "75e6727618a02f323c720cba9478152d4bc16ca4"
const val MODEL_LICENSE = "https://huggingface.co/Supertone/supertonic-2/blob/$REV/LICENSE"

fun localVoice(profile: CharacterProfile): String {
    if (profile.name == MountHuaPresets.NARRATOR_NAME) return "M1"
    if (profile.gender == CharacterGender.FEMALE) return "F" + (1 + Math.floorMod(profile.voiceSeed, 5))
    return "M" + (2 + Math.floorMod(profile.voiceSeed, 4))
}

fun useGeminiDrama(segment: DialogueSegment, settings: AppSettings) =
    settings.engineMode == TtsEngineMode.SUPERTONIC && settings.geminiDrama &&
        settings.geminiApiKey.isNotBlank() && segment.segmentType == SegmentType.DIALOGUE &&
        segment.emotion.trim() in setOf("분노", "슬픔", "긴박")

data class ModelInstall(val ready: Boolean = false, val percent: Int? = null, val error: String? = null)

class LocalSpeech(private val context: Context, private val cache: AudioCacheManager) {
    private val root = File(context.noBackupFilesDir, "supertonic-$REV")
    private val marker = File(root, "ready")
    val install = MutableStateFlow(ModelInstall(ready = marker.isFile))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var model: SupertonicModel? = null
    private var download: Job? = null

    fun cancel() { download?.cancel() }

    fun download() {
        if (download?.isCompleted == false || install.value.ready) return
        install.value = ModelInstall(percent = 0)
        download = scope.launch {
            try {
                val client = OkHttpClient.Builder().readTimeout(90, TimeUnit.SECONDS).build()
                var received = 0L
                for (line in context.assets.open("supertonic2.sha256").bufferedReader().use { it.readLines() }) {
                    ensureActive()
                    val (digest, path) = line.split(' ')
                    val target = File(root, path)
                    if (target.isFile) {
                        received += target.length()
                        continue
                    }
                    target.parentFile!!.mkdirs()
                    val tmp = File(target.path + ".part")
                    val request = Request.Builder()
                        .url("https://huggingface.co/Supertone/supertonic-2/resolve/$REV/$path").build()
                    val hash = MessageDigest.getInstance("SHA-256")
                    try {
                        client.newCall(request).execute().use { response ->
                            check(response.isSuccessful) { "HTTP ${response.code}" }
                            val src = checkNotNull(response.body).byteStream()
                            tmp.outputStream().use { out ->
                                val buf = ByteArray(65536)
                                while (true) {
                                    ensureActive()
                                    val n = src.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    hash.update(buf, 0, n)
                                    received += n
                                    check(received <= 267300126L)
                                    install.value = ModelInstall(percent = (received * 100 / 267300126L).toInt())
                                }
                            }
                        }
                        check(hash.digest().joinToString("") { "%02x".format(it) } == digest) { "모델 검증 실패" }
                        check(tmp.renameTo(target)) { "저장 공간을 확인하세요." }
                    } finally { tmp.delete() }
                }
                marker.writeText(REV)
                install.value = ModelInstall(ready = true)
            } catch (e: CancellationException) {
                install.value = ModelInstall()
            } catch (e: Exception) {
                install.value = ModelInstall(error = "다운로드 실패 · ${e.message?.take(80)}")
            }
        }
    }

    fun isCached(segment: DialogueSegment, profile: CharacterProfile): Boolean {
        val text = GeminiTtsClient.cleanTextForSpeech(segment.text)
        if (text.isBlank()) return false
        val voice = localVoice(profile)
        val speed = profile.androidRate.coerceIn(0.8f, 1.25f)
        val key = "st2|$REV|$voice|${profile.voiceSeed}|$speed|$text"
        return cache.getExisting(key) != null
    }

    suspend fun speak(segment: DialogueSegment, profile: CharacterProfile, force: Boolean): File = lock.withLock {
        val text = GeminiTtsClient.cleanTextForSpeech(segment.text)
        val voice = localVoice(profile)
        val speed = profile.androidRate.coerceIn(0.8f, 1.25f)
        val key = "st2|$REV|$voice|${profile.voiceSeed}|$speed|$text"
        if (!force) cache.getExisting(key)?.let { return@withLock it }
        check(install.value.ready) { "설정에서 Supertonic 모델을 설치하세요." }
        check(text.isNotBlank())
        val engine = model ?: SupertonicModel(root).also { model = it }
        val pcm = ByteArrayOutputStream()
        var rest = text
        while (rest.isNotEmpty()) {
            val end = if (rest.length <= 90) rest.length else
                rest.take(90).indexOfLast { it in " .!?," }.takeIf { it >= 40 }?.plus(1) ?: 90
            val part = rest.take(end)
            pcm.write(engine.synthesize(part, voice, profile.voiceSeed.toLong() + part.hashCode(), speed))
            rest = rest.drop(end).trimStart()
        }
        cache.putBytes(key, WavEncoder.pcmToWav(pcm.toByteArray(), 44100))
    }

    fun release() {
        scope.launch { lock.withLock { model?.close(); model = null } }
    }
}
