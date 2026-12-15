package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SoundEffect {
    LAUNCH,
    EXPLOSION,
    NUKE,
    TURRET,
    EMP,
    LASER,
    SHIELD_HIT,
    SUPPLY_POD,
    BOSS_ALARM,
    UPGRADE_CHIME,
    UI_CLICK,
}

enum class HapticEvent {
    TAP_FIRE,
    EXPLOSION,
    SHIELD_HIT,
    EMP_PULSE,
    ORBITAL_TICK,
    ATOM_NUKE,
}

class ProceduralSoundEngine internal constructor(
    private val context: Context,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val soundPoolFactory: () -> SoundPool = ::createDefaultSoundPool,
    private val clockMs: () -> Long = SystemClock::elapsedRealtime,
    audioManagerOverride: AudioManager? = null,
    vibratorOverride: Vibrator? = null,
) {
    constructor(context: Context) : this(
        context = context,
        ioDispatcher = Dispatchers.IO,
        soundPoolFactory = ::createDefaultSoundPool,
        clockMs = SystemClock::elapsedRealtime,
    )

    internal data class ActiveStream(
        val effect: SoundEffect,
        val baseVolume: Float,
        val isLooping: Boolean,
    )

    @Volatile
    private var _sfxEnabled: Boolean = true

    var sfxEnabled: Boolean
        get() = _sfxEnabled
        set(value) {
            _sfxEnabled = value
            if (!value) {
                stopAllStreams()
                abandonAudioFocus()
            }
        }

    @Volatile
    private var _sfxVolume: Float = 1.0f

    var sfxVolume: Float
        get() = _sfxVolume
        set(value) {
            _sfxVolume = value
            applyVolumeToActiveStreams()
        }

    @Volatile
    private var _hapticsEnabled: Boolean = true

    var hapticsEnabled: Boolean
        get() = _hapticsEnabled
        set(value) {
            _hapticsEnabled = value
            if (!value) {
                cancelHaptics()
            }
        }

    internal val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    internal val initJob: Job

    private val poolLock = Any()
    private val streamLock = Any()
    private val audioFocusLock = Any()
    private val hapticLock = Any()

    @Volatile
    internal var soundPool: SoundPool? = null
        private set
    internal val soundIds = ConcurrentHashMap<SoundEffect, Int>()
    internal val loadedSoundIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    internal val activeStreams = LinkedHashMap<Int, ActiveStream>()

    private var laserStreamId: Int = 0

    internal val activeLaserStreamId: Int
        get() = synchronized(streamLock) { laserStreamId }

    @Volatile
    internal var isReleased = false
        private set

    @Volatile
    internal var hasAudioFocus = false
        private set

    @Volatile
    internal var isDucked = false
        private set

    @Volatile
    internal var isAudioFocusPaused = false
        private set

    @Volatile
    internal var isLifecyclePaused = false
        private set

    private var audioFocusRequest: AudioFocusRequest? = null

    private val lastHapticTimestampMs = HashMap<HapticEvent, Long>()

    private val synthesizedCounter = AtomicInteger(0)
    private val bytesWrittenCounter = AtomicLong(0L)

    internal val synthesizedCount: Int
        get() = synthesizedCounter.get()

    internal val bytesWritten: Long
        get() = bytesWrittenCounter.get()

    private val audioManager: AudioManager? =
        audioManagerOverride ?: (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)

    private val vibrator: Vibrator? by lazy {
        vibratorOverride ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(VibratorManager::class.java)
            vm?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
    }

    internal val audioFocusChangeListener =
        AudioManager.OnAudioFocusChangeListener { focusChange ->
            handleAudioFocusChange(focusChange)
        }

    init {
        initJob =
            scope.launch {
                if (isReleased || !isActive) return@launch
                val pool = soundPoolFactory()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0 && !isReleased) {
                        loadedSoundIds.add(sampleId)
                    }
                }
                val attached =
                    synchronized(poolLock) {
                        if (isReleased) {
                            false
                        } else {
                            soundPool = pool
                            true
                        }
                    }
                if (!attached) {
                    try {
                        pool.release()
                    } catch (_: Throwable) {
                    }
                    return@launch
                }
                generateAndLoadAll(pool)
            }
    }

    internal fun computeEffectiveVolume(effectVolume: Float): Float {
        val safeEffect = if (effectVolume.isNaN()) 0f else effectVolume.coerceIn(0f, 1f)
        val safeMaster = if (sfxVolume.isNaN()) 0f else sfxVolume.coerceIn(0f, 1f)
        return (safeEffect * safeMaster).coerceIn(0f, 1f)
    }

    fun play(
        effect: SoundEffect,
        volume: Float = 0.85f,
        pitchVariance: Float = 0.08f,
    ) {
        if (!sfxEnabled || isReleased || isLifecyclePaused || isAudioFocusPaused) return
        val scaledVolume = computeEffectiveVolume(volume)
        if (scaledVolume <= 0f) return
        val pool = soundPool ?: return
        val id = soundIds[effect] ?: return
        if (!loadedSoundIds.contains(id)) return
        if (!ensureAudioFocus()) return
        val clampedBaseVolume = if (volume.isNaN()) 0f else volume.coerceIn(0f, 1f)
        val effectiveVolume = if (isDucked) scaledVolume * DUCK_VOLUME_MULTIPLIER else scaledVolume
        val rate = (1.0f + (Random.nextFloat() * 2f - 1f) * pitchVariance).coerceIn(0.6f, 1.5f)
        val streamId = pool.play(id, effectiveVolume, effectiveVolume, 1, 0, rate)
        if (streamId != 0) {
            trackActiveStream(streamId, ActiveStream(effect, clampedBaseVolume, isLooping = false))
        }
    }

    fun startOrbitalLaserLoop(volume: Float = 0.8f) {
        if (!sfxEnabled || isReleased || isLifecyclePaused || isAudioFocusPaused) return
        val scaledVolume = computeEffectiveVolume(volume)
        if (scaledVolume <= 0f) return
        val pool = soundPool ?: return
        val id = soundIds[SoundEffect.LASER] ?: return
        if (!loadedSoundIds.contains(id)) return
        if (!ensureAudioFocus()) return
        synchronized(streamLock) {
            if (laserStreamId != 0) return
            val clampedBaseVolume = if (volume.isNaN()) 0f else volume.coerceIn(0f, 1f)
            val effectiveVolume = if (isDucked) scaledVolume * DUCK_VOLUME_MULTIPLIER else scaledVolume
            val streamId = pool.play(id, effectiveVolume, effectiveVolume, 2, -1, 1.0f)
            if (streamId != 0) {
                laserStreamId = streamId
                activeStreams[streamId] = ActiveStream(SoundEffect.LASER, clampedBaseVolume, isLooping = true)
            }
        }
    }

    fun stopOrbitalLaserLoop() {
        val streamId =
            synchronized(streamLock) {
                val current = laserStreamId
                if (current == 0) return
                laserStreamId = 0
                activeStreams.remove(current)
                current
            }
        try {
            soundPool?.stop(streamId)
        } catch (_: Throwable) {
        }
    }

    fun stopCombatStreams() {
        val pool = soundPool
        val toStop =
            synchronized(streamLock) {
                val ids = ArrayList<Int>()
                if (laserStreamId != 0) {
                    ids.add(laserStreamId)
                    activeStreams.remove(laserStreamId)
                    laserStreamId = 0
                }
                val iterator = activeStreams.entries.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    if (entry.value.effect != SoundEffect.UI_CLICK) {
                        ids.add(entry.key)
                        iterator.remove()
                    }
                }
                ids
            }
        for (streamId in toStop) {
            try {
                pool?.stop(streamId)
            } catch (_: Throwable) {
            }
        }
        cancelHaptics()
    }

    fun stopAllStreams() {
        val pool = soundPool
        val toStop =
            synchronized(streamLock) {
                val ids = ArrayList<Int>(activeStreams.size + 1)
                if (laserStreamId != 0) {
                    ids.add(laserStreamId)
                    activeStreams.remove(laserStreamId)
                    laserStreamId = 0
                }
                ids.addAll(activeStreams.keys)
                activeStreams.clear()
                ids
            }
        for (streamId in toStop) {
            try {
                pool?.stop(streamId)
            } catch (_: Throwable) {
            }
        }
    }

    fun onPause() {
        isLifecyclePaused = true
        try {
            soundPool?.autoPause()
        } catch (_: Throwable) {
        }
        cancelHaptics()
        abandonAudioFocus()
    }

    fun onResume() {
        val wasPaused = isLifecyclePaused
        isLifecyclePaused = false
        if (isReleased || !sfxEnabled) return
        if (wasPaused || isAudioFocusPaused) {
            if (ensureAudioFocus()) {
                try {
                    soundPool?.autoResume()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun cancelHaptics() {
        try {
            vibrator?.cancel()
        } catch (_: Throwable) {
            // Gracefully ignore haptic errors on devices without motor
        }
    }

    fun triggerHaptic(event: HapticEvent) {
        if (!hapticsEnabled || isReleased || isLifecyclePaused) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val now = clockMs()
        val cooldown = hapticCooldownMs(event)
        val allowed =
            synchronized(hapticLock) {
                val last = lastHapticTimestampMs[event]
                if (last != null && now - last < cooldown) {
                    false
                } else {
                    lastHapticTimestampMs[event] = now
                    true
                }
            }
        if (!allowed) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect =
                    when (event) {
                        HapticEvent.TAP_FIRE -> {
                            VibrationEffect.createOneShot(14L, 70)
                        }

                        HapticEvent.EXPLOSION -> {
                            VibrationEffect.createOneShot(32L, 145)
                        }

                        HapticEvent.SHIELD_HIT -> {
                            VibrationEffect.createWaveform(
                                longArrayOf(0, 22, 18, 26),
                                intArrayOf(0, 120, 0, 95),
                                -1,
                            )
                        }

                        HapticEvent.EMP_PULSE -> {
                            VibrationEffect.createWaveform(
                                longArrayOf(0, 40, 25, 80),
                                intArrayOf(0, 180, 40, 220),
                                -1,
                            )
                        }

                        HapticEvent.ORBITAL_TICK -> {
                            VibrationEffect.createOneShot(20L, 110)
                        }

                        HapticEvent.ATOM_NUKE -> {
                            VibrationEffect.createWaveform(
                                longArrayOf(0, 80, 35, 160, 40, 120),
                                intArrayOf(0, 255, 90, 255, 120, 190),
                                -1,
                            )
                        }
                    }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(
                    when (event) {
                        HapticEvent.TAP_FIRE -> 12L
                        HapticEvent.EXPLOSION -> 30L
                        HapticEvent.ATOM_NUKE -> 220L
                        else -> 35L
                    },
                )
            }
        } catch (_: Throwable) {
            // Gracefully ignore haptic errors on devices without motor
        }
    }

    fun release() {
        isReleased = true
        scope.cancel()
        stopAllStreams()
        cancelHaptics()
        abandonAudioFocus()
        soundIds.clear()
        loadedSoundIds.clear()
        synchronized(hapticLock) {
            lastHapticTimestampMs.clear()
        }
        val poolToRelease =
            synchronized(poolLock) {
                val current = soundPool
                soundPool = null
                current
            }
        try {
            poolToRelease?.release()
        } catch (_: Throwable) {
        }
    }

    private fun trackActiveStream(
        streamId: Int,
        stream: ActiveStream,
    ) {
        synchronized(streamLock) {
            activeStreams.remove(streamId)
            activeStreams[streamId] = stream
            if (activeStreams.size > MAX_TRACKED_STREAMS) {
                val iterator = activeStreams.entries.iterator()
                while (iterator.hasNext() && activeStreams.size > MAX_TRACKED_STREAMS) {
                    val entry = iterator.next()
                    if (!entry.value.isLooping) {
                        iterator.remove()
                    }
                }
            }
        }
    }

    private fun applyVolumeToActiveStreams() {
        val pool = soundPool ?: return
        val snapshot =
            synchronized(streamLock) {
                activeStreams.entries.map { it.key to it.value }
            }
        val multiplier = if (isDucked) DUCK_VOLUME_MULTIPLIER else 1.0f
        for ((streamId, stream) in snapshot) {
            val vol = (computeEffectiveVolume(stream.baseVolume) * multiplier).coerceIn(0f, 1f)
            try {
                pool.setVolume(streamId, vol, vol)
            } catch (_: Throwable) {
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getOrCreateAudioFocusRequest(): AudioFocusRequest {
        audioFocusRequest?.let { return it }
        val request =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(createGameAudioAttributes())
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
        audioFocusRequest = request
        return request
    }

    internal fun ensureAudioFocus(): Boolean {
        if (isReleased || !sfxEnabled || isLifecyclePaused) return false
        if (hasAudioFocus) return true
        val am = audioManager ?: return true
        return synchronized(audioFocusLock) {
            if (isReleased || !sfxEnabled || isLifecyclePaused) return@synchronized false
            if (hasAudioFocus) return@synchronized true
            val result =
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        am.requestAudioFocus(getOrCreateAudioFocusRequest())
                    } else {
                        @Suppress("DEPRECATION")
                        am.requestAudioFocus(
                            audioFocusChangeListener,
                            AudioManager.STREAM_MUSIC,
                            AudioManager.AUDIOFOCUS_GAIN,
                        )
                    }
                } catch (_: Throwable) {
                    AudioManager.AUDIOFOCUS_REQUEST_FAILED
                }
            val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            hasAudioFocus = granted
            if (granted) {
                isAudioFocusPaused = false
                isDucked = false
            }
            granted
        }
    }

    internal fun abandonAudioFocus() {
        val am =
            audioManager ?: run {
                hasAudioFocus = false
                isDucked = false
                return
            }
        synchronized(audioFocusLock) {
            if (!hasAudioFocus && audioFocusRequest == null) {
                isDucked = false
                return@synchronized
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(audioFocusChangeListener)
                }
            } catch (_: Throwable) {
            }
            hasAudioFocus = false
            isDucked = false
        }
    }

    internal fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                isAudioFocusPaused = true
                isDucked = false
                try {
                    soundPool?.autoPause()
                } catch (_: Throwable) {
                }
                cancelHaptics()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                isAudioFocusPaused = true
                isDucked = false
                try {
                    soundPool?.autoPause()
                } catch (_: Throwable) {
                }
                cancelHaptics()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                isDucked = true
                applyVolumeToActiveStreams()
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                isDucked = false
                applyVolumeToActiveStreams()
                if (isAudioFocusPaused) {
                    isAudioFocusPaused = false
                    if (!isLifecyclePaused && sfxEnabled && !isReleased) {
                        try {
                            soundPool?.autoResume()
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    internal fun cacheFileFor(effect: SoundEffect): File = File(context.cacheDir, "sfx_v${CACHE_VERSION}_${effect.name.lowercase()}.wav")

    private fun generateAndLoadAll(pool: SoundPool) {
        val sampleRate = SAMPLE_RATE
        // Load UI_CLICK first so early menu taps become audible immediately.
        loadOrSynthesize(pool, SoundEffect.UI_CLICK, sampleRate) { synthesizeUiClick(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.LAUNCH, sampleRate) { synthesizeLaunch(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.EXPLOSION, sampleRate) { synthesizeExplosion(sampleRate, 0.52f, 1.0f) }
        loadOrSynthesize(pool, SoundEffect.NUKE, sampleRate) { synthesizeNuke(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.TURRET, sampleRate) { synthesizeTurret(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.EMP, sampleRate) { synthesizeEmp(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.LASER, sampleRate) { synthesizeLaser(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.SHIELD_HIT, sampleRate) { synthesizeShieldHit(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.SUPPLY_POD, sampleRate) { synthesizeSupplyPod(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.BOSS_ALARM, sampleRate) { synthesizeBossAlarm(sampleRate) }
        loadOrSynthesize(pool, SoundEffect.UPGRADE_CHIME, sampleRate) { synthesizeUpgradeChime(sampleRate) }
    }

    private fun loadOrSynthesize(
        pool: SoundPool,
        effect: SoundEffect,
        sampleRate: Int,
        synthesize: () -> ShortArray,
    ) {
        if (isReleased || !scope.isActive) return
        val file = ensureCachedWavFile(effect, expectedWavByteSize(effect, sampleRate), sampleRate, synthesize)
        if (isReleased || !scope.isActive) return
        val id = pool.load(file.absolutePath, 1)
        if (id != 0 && !isReleased) {
            soundIds[effect] = id
        }
    }

    private fun ensureCachedWavFile(
        effect: SoundEffect,
        expectedSize: Long,
        sampleRate: Int,
        synthesize: () -> ShortArray,
    ): File {
        val file = cacheFileFor(effect)
        if (file.isFile && file.length() == expectedSize) {
            return file
        }
        val pcm = synthesize()
        synthesizedCounter.incrementAndGet()
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(context.cacheDir, "${file.name}.${System.nanoTime()}.tmp")
        try {
            val written = writeWavFile(tmpFile, pcm, sampleRate)
            bytesWrittenCounter.addAndGet(written)
            if (!tmpFile.renameTo(file)) {
                if (file.exists()) {
                    file.delete()
                }
                if (!tmpFile.renameTo(file)) {
                    throw IOException("Failed to rename ${tmpFile.absolutePath} to ${file.absolutePath}")
                }
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
        return file
    }

    private fun synthesizeLaunch(sr: Int): ShortArray {
        val n = (sr * 0.28f).toInt()
        val out = ShortArray(n)
        var lp = 0f
        val rng = Random(101)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = (t / 0.03f).coerceAtMost(1f) * exp(-t * 8.5f)
            val noise = rng.nextFloat() * 2f - 1f
            lp += (noise - lp) * (0.14f + 0.35f * (1f - t / 0.28f))
            val freq = 110.0 + 320.0 * (1.0 - t / 0.28)
            phase += 2.0 * PI * freq / sr
            val sample = (lp * 0.72f + sin(phase).toFloat() * 0.28f) * env
            out[i] = (sample.coerceIn(-1f, 1f) * 28000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeExplosion(
        sr: Int,
        duration: Float,
        gain: Float,
    ): ShortArray {
        val n = (sr * duration).toInt()
        val out = ShortArray(n)
        val rng = Random(202)
        var lp1 = 0f
        var lp2 = 0f
        var subPhase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = (t / 0.008f).coerceAtMost(1f) * exp(-t * 5.6f)
            val noise = rng.nextFloat() * 2f - 1f
            lp1 += (noise - lp1) * 0.16f
            lp2 += (lp1 - lp2) * 0.08f
            val subFreq = 115.0 * exp(-t * 4.2) + 32.0
            subPhase += 2.0 * PI * subFreq / sr
            val crack = if (t < 0.045f) noise * (1f - t / 0.045f) * 0.45f else 0f
            val sample = ((lp2 * 1.15f + sin(subPhase).toFloat() * 0.55f + crack) * env * gain)
            out[i] = (sample.coerceIn(-1f, 1f) * 31000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeNuke(sr: Int): ShortArray {
        val n = (sr * 1.25f).toInt()
        val out = ShortArray(n)
        val rng = Random(303)
        var lp1 = 0f
        var lp2 = 0f
        var subPhase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val attack = (t / 0.015f).coerceAtMost(1f)
            val decay = exp(-t * 2.1f)
            val noise = rng.nextFloat() * 2f - 1f
            lp1 += (noise - lp1) * 0.11f
            lp2 += (lp1 - lp2) * 0.055f
            val subFreq = 88.0 * exp(-t * 2.2) + 26.0
            subPhase += 2.0 * PI * subFreq / sr
            val shock = if (t < 0.09f) noise * (1f - t / 0.09f) * 0.6f else 0f
            val sample = (lp2 * 1.4f + sin(subPhase).toFloat() * 0.72f + shock) * attack * decay
            out[i] = (sample.coerceIn(-1f, 1f) * 32000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeTurret(sr: Int): ShortArray {
        val n = (sr * 0.085f).toInt()
        val out = ShortArray(n)
        val rng = Random(404)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = exp(-t * 42f)
            val freq = 820.0 * exp(-t * 26.0) + 180.0
            phase += 2.0 * PI * freq / sr
            val noise = (rng.nextFloat() * 2f - 1f) * 0.35f
            val sample = (sin(phase).toFloat() * 0.65f + noise) * env
            out[i] = (sample.coerceIn(-1f, 1f) * 19000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeEmp(sr: Int): ShortArray {
        val n = (sr * 0.62f).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        var modPhase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = (t / 0.012f).coerceAtMost(1f) * exp(-t * 4.4f)
            val freq = 940.0 * exp(-t * 5.2) + 65.0
            phase += 2.0 * PI * freq / sr
            modPhase += 2.0 * PI * 48.0 / sr
            val sample = sin(phase + sin(modPhase) * 2.2).toFloat() * env
            out[i] = (sample.coerceIn(-1f, 1f) * 29000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeLaser(sr: Int): ShortArray {
        val n = (sr * 0.45f).toInt()
        val out = ShortArray(n)
        val rng = Random(606)
        var p1 = 0.0
        var p2 = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = (t / 0.03f).coerceAtMost(1f) * ((0.45f - t) / 0.08f).coerceIn(0f, 1f)
            p1 += 2.0 * PI * 195.0 / sr
            p2 += 2.0 * PI * 585.0 / sr
            val buzz = (sin(p1) * 0.5 + sin(p2) * 0.32 + (rng.nextFloat() * 2f - 1f) * 0.18).toFloat()
            out[i] = ((buzz * env).coerceIn(-1f, 1f) * 22000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeShieldHit(sr: Int): ShortArray {
        val n = (sr * 0.24f).toInt()
        val out = ShortArray(n)
        var p1 = 0.0
        var p2 = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = exp(-t * 15f)
            p1 += 2.0 * PI * (480.0 + 180.0 * exp(-t * 20.0)) / sr
            p2 += 2.0 * PI * 1120.0 / sr
            val sample = (sin(p1).toFloat() * 0.65f + sin(p2).toFloat() * 0.35f) * env
            out[i] = (sample.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeSupplyPod(sr: Int): ShortArray {
        val n = (sr * 0.36f).toInt()
        val out = ShortArray(n)
        var p1 = 0.0
        var p2 = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = exp(-t * 7.5f)
            p1 += 2.0 * PI * 523.25 / sr
            p2 += 2.0 * PI * 783.99 / sr
            val boom = sin(2.0 * PI * (95.0 * exp(-t * 6.0) + 40.0) * t).toFloat() * 0.45f
            val chime = (sin(p1).toFloat() * 0.35f + sin(p2).toFloat() * 0.35f)
            out[i] = (((boom + chime) * env).coerceIn(-1f, 1f) * 27000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeBossAlarm(sr: Int): ShortArray {
        val n = (sr * 0.85f).toInt()
        val out = ShortArray(n)
        var p1 = 0.0
        var p2 = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val pulse = if (t < 0.36f || (t in 0.44f..0.82f)) 1f else 0.08f
            val localEnv = pulse * (1f - t * 0.35f)
            p1 += 2.0 * PI * 142.0 / sr
            p2 += 2.0 * PI * 213.0 / sr
            val horn = (sin(p1) * 0.6 + sin(p2) * 0.4).toFloat()
            val clipped = (horn * 1.4f).coerceIn(-0.9f, 0.9f)
            out[i] = ((clipped * localEnv).coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeUpgradeChime(sr: Int): ShortArray {
        val n = (sr * 0.38f).toInt()
        val out = ShortArray(n)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val idx = ((t / 0.085f).toInt()).coerceIn(0, notes.lastIndex)
            val localT = t - idx * 0.085f
            val env = exp(-localT * 10f) * (1f - (t / 0.38f) * 0.3f)
            phase += 2.0 * PI * notes[idx] / sr
            out[i] = ((sin(phase).toFloat() * env).coerceIn(-1f, 1f) * 22000f).toInt().toShort()
        }
        return out
    }

    private fun synthesizeUiClick(sr: Int): ShortArray {
        val n = (sr * 0.04f).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = exp(-t * 90f)
            val s = sin(2.0 * PI * 1400.0 * t).toFloat() * env
            out[i] = (s * 18000f).toInt().toShort()
        }
        return out
    }

    private fun writeWavFile(
        file: File,
        pcm: ShortArray,
        sampleRate: Int,
    ): Long {
        val dataSize = pcm.size * 2
        val header =
            ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + dataSize)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1) // PCM
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(sampleRate * 2)
                putShort(2)
                putShort(16)
                put("data".toByteArray())
                putInt(dataSize)
            }
        val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) body.putShort(s)
        FileOutputStream(file).use { fos ->
            fos.write(header.array())
            fos.write(body.array())
        }
        return (WAV_HEADER_SIZE + dataSize).toLong()
    }

    companion object {
        internal const val CACHE_VERSION = 1
        internal const val SAMPLE_RATE = 22050
        internal const val WAV_HEADER_SIZE = 44
        internal const val DUCK_VOLUME_MULTIPLIER = 0.25f
        internal const val MAX_TRACKED_STREAMS = 32

        internal fun hapticCooldownMs(event: HapticEvent): Long =
            when (event) {
                HapticEvent.TAP_FIRE -> 45L
                HapticEvent.EXPLOSION -> 90L
                HapticEvent.SHIELD_HIT -> 120L
                HapticEvent.EMP_PULSE -> 200L
                HapticEvent.ORBITAL_TICK -> 260L
                HapticEvent.ATOM_NUKE -> 350L
            }

        internal fun expectedSampleCount(
            effect: SoundEffect,
            sampleRate: Int = SAMPLE_RATE,
        ): Int =
            when (effect) {
                SoundEffect.LAUNCH -> (sampleRate * 0.28f).toInt()
                SoundEffect.EXPLOSION -> (sampleRate * 0.52f).toInt()
                SoundEffect.NUKE -> (sampleRate * 1.25f).toInt()
                SoundEffect.TURRET -> (sampleRate * 0.085f).toInt()
                SoundEffect.EMP -> (sampleRate * 0.62f).toInt()
                SoundEffect.LASER -> (sampleRate * 0.45f).toInt()
                SoundEffect.SHIELD_HIT -> (sampleRate * 0.24f).toInt()
                SoundEffect.SUPPLY_POD -> (sampleRate * 0.36f).toInt()
                SoundEffect.BOSS_ALARM -> (sampleRate * 0.85f).toInt()
                SoundEffect.UPGRADE_CHIME -> (sampleRate * 0.38f).toInt()
                SoundEffect.UI_CLICK -> (sampleRate * 0.04f).toInt()
            }

        internal fun expectedWavByteSize(
            effect: SoundEffect,
            sampleRate: Int = SAMPLE_RATE,
        ): Long = WAV_HEADER_SIZE.toLong() + expectedSampleCount(effect, sampleRate).toLong() * 2L

        private fun createGameAudioAttributes(): AudioAttributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

        private fun createDefaultSoundPool(): SoundPool =
            SoundPool
                .Builder()
                .setMaxStreams(12)
                .setAudioAttributes(createGameAudioAttributes())
                .build()
    }
}
