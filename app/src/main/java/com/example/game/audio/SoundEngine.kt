package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SfxType {
  FOOTSTEP,
  JUMP,
  LAND,
  SLIDE,
  VAULT,
  WALL_KICK,
  LADDER_STEP,
  SWING,
  HIT_LIGHT,
  HIT_HEAVY,
  ENERGY_SHOT,
  BLOCK,
  PARRY,
  CHECKPOINT,
  COLLECT,
  HURT,
  ENEMY_ALERT,
  BOSS_ROAR,
  UI_CLICK,
  VICTORY,
}

class SoundEngine {
  @Volatile var sfxVolume: Float = 0.8f
  @Volatile var musicVolume: Float = 0.55f

  private val sampleRate = 22050
  private val sfxCache = HashMap<SfxType, ShortArray>()
  private var ambientThread: Thread? = null
  @Volatile private var ambientRunning = false

  init {
    prebakeSounds()
  }

  private fun prebakeSounds() {
    sfxCache[SfxType.FOOTSTEP] = synthNoiseBurst(0.045f, 180f, 0.28f)
    sfxCache[SfxType.JUMP] = synthSweep(0.14f, 180f, 520f, 0.35f)
    sfxCache[SfxType.LAND] = synthSweep(0.11f, 150f, 52f, 0.48f)
    sfxCache[SfxType.SLIDE] = synthNoiseBurst(0.24f, 420f, 0.3f)
    sfxCache[SfxType.VAULT] = synthSweep(0.12f, 260f, 640f, 0.35f)
    sfxCache[SfxType.WALL_KICK] = synthSweep(0.13f, 210f, 460f, 0.42f)
    sfxCache[SfxType.LADDER_STEP] = synthImpact(0.055f, 340f, 160f, 0.32f)
    sfxCache[SfxType.SWING] = synthNoiseBurst(0.11f, 680f, 0.36f)
    sfxCache[SfxType.HIT_LIGHT] = synthImpact(0.10f, 220f, 75f, 0.55f)
    sfxCache[SfxType.HIT_HEAVY] = synthImpact(0.18f, 150f, 42f, 0.78f)
    sfxCache[SfxType.ENERGY_SHOT] = synthSweep(0.16f, 1180f, 240f, 0.52f)
    sfxCache[SfxType.BLOCK] = synthMetallic(0.12f, 540f, 810f, 0.45f)
    sfxCache[SfxType.PARRY] = synthMetallic(0.24f, 920f, 1480f, 0.65f)
    sfxCache[SfxType.CHECKPOINT] = synthChime(0.38f, 523.25f, 783.99f, 0.5f)
    sfxCache[SfxType.COLLECT] = synthChime(0.28f, 659.25f, 987.77f, 0.45f)
    sfxCache[SfxType.HURT] = synthImpact(0.16f, 140f, 55f, 0.62f)
    sfxCache[SfxType.ENEMY_ALERT] = synthSweep(0.14f, 440f, 740f, 0.35f)
    sfxCache[SfxType.BOSS_ROAR] = synthImpact(0.42f, 110f, 36f, 0.72f)
    sfxCache[SfxType.UI_CLICK] = synthMetallic(0.045f, 760f, 1020f, 0.28f)
    sfxCache[SfxType.VICTORY] = synthChime(0.55f, 523.25f, 1046.5f, 0.6f)
  }

  fun play(type: SfxType) {
    val vol = sfxVolume
    if (vol <= 0.01f) return
    val pcm = sfxCache[type] ?: return
    thread(isDaemon = true) {
      try {
        val track =
          AudioTrack.Builder()
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            )
            .setAudioFormat(
              AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        track.setVolume(vol)
        track.play()
        val durationMs = (pcm.size * 1000L) / sampleRate + 60L
        Thread.sleep(durationMs)
        track.stop()
        track.release()
      } catch (_: Throwable) {
      }
    }
  }

  fun startAmbient() {
    if (ambientRunning) return
    ambientRunning = true
    ambientThread =
      thread(isDaemon = true) {
        val chunkSamples = sampleRate / 2
        val buffer = ShortArray(chunkSamples)
        var track: AudioTrack? = null
        try {
          val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
          track =
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_GAME)
                  .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setSampleRate(sampleRate)
                  .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                  .build()
              )
              .setBufferSizeInBytes(maxOf(minBuf, chunkSamples * 2))
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()
          track.play()
          var phase = 0L
          while (ambientRunning) {
            val vol = musicVolume * 0.22f
            for (i in 0 until chunkSamples) {
              val t = (phase + i).toDouble() / sampleRate
              val pulse = 0.55 + 0.45 * sin(2.0 * PI * 0.25 * t)
              val drone =
                sin(2.0 * PI * 55.0 * t) * 0.5 +
                  sin(2.0 * PI * 82.41 * t) * 0.3 +
                  sin(2.0 * PI * 110.0 * t) * 0.2 * pulse
              val sample = (drone * vol * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
              buffer[i] = sample.toShort()
            }
            phase += chunkSamples
            track.write(buffer, 0, chunkSamples)
          }
        } catch (_: Throwable) {
        } finally {
          runCatching {
            track?.stop()
            track?.release()
          }
        }
      }
  }

  fun stopAmbient() {
    ambientRunning = false
    ambientThread = null
  }

  private fun synthSweep(durationSec: Float, startHz: Float, endHz: Float, amp: Float): ShortArray {
    val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val u = i.toFloat() / count
      val freq = startHz + (endHz - startHz) * u
      phase += 2.0 * PI * freq / sampleRate
      val env = (1f - u) * (1f - u)
      out[i] = (sin(phase) * env * amp * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
    }
    return out
  }

  private fun synthImpact(durationSec: Float, startHz: Float, endHz: Float, amp: Float): ShortArray {
    val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val u = i.toFloat() / count
      val freq = startHz + (endHz - startHz) * u
      phase += 2.0 * PI * freq / sampleRate
      val env = exp((-u * 6f).toDouble()).toFloat()
      val noise = (Random.nextFloat() * 2f - 1f) * 0.35f * (1f - u)
      val sig = (sin(phase).toFloat() * 0.75f + noise) * env * amp
      out[i] = (sig * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
    }
    return out
  }

  private fun synthNoiseBurst(durationSec: Float, toneHz: Float, amp: Float): ShortArray {
    val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    val out = ShortArray(count)
    for (i in 0 until count) {
      val u = i.toFloat() / count
      val env = (1f - u) * exp((-u * 3f).toDouble()).toFloat()
      val n = Random.nextFloat() * 2f - 1f
      val tone = sin(2.0 * PI * toneHz * (i.toDouble() / sampleRate)).toFloat()
      val sig = (n * 0.75f + tone * 0.25f) * env * amp
      out[i] = (sig * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
    }
    return out
  }

  private fun synthMetallic(durationSec: Float, f1: Float, f2: Float, amp: Float): ShortArray {
    val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    val out = ShortArray(count)
    for (i in 0 until count) {
      val u = i.toFloat() / count
      val t = i.toDouble() / sampleRate
      val env = exp((-u * 7f).toDouble()).toFloat()
      val sig = (sin(2.0 * PI * f1 * t) * 0.55 + sin(2.0 * PI * f2 * t) * 0.45).toFloat() * env * amp
      out[i] = (sig * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
    }
    return out
  }

  private fun synthChime(durationSec: Float, f1: Float, f2: Float, amp: Float): ShortArray {
    val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    val out = ShortArray(count)
    val split = count / 2
    for (i in 0 until count) {
      val t = i.toDouble() / sampleRate
      val freq = if (i < split) f1 else f2
      val localU = if (i < split) i.toFloat() / split else (i - split).toFloat() / (count - split)
      val env = exp((-localU * 4.5f).toDouble()).toFloat()
      val sig = sin(2.0 * PI * freq * t).toFloat() * env * amp
      out[i] = (sig * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
    }
    return out
  }
}
