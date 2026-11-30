package com.music.bitchord.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.data.settings.AppSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp

@UnstableApi
class SingAlongProcessorChain(
    private val delegate: AudioProcessorChain,
) : AudioProcessorChain {
    private val singAlong = SingAlongAudioProcessor()
    private var cached: Array<AudioProcessor>? = null

    override fun getAudioProcessors(): Array<AudioProcessor> {
        val existing = cached
        if (existing != null) return existing
        val base = delegate.audioProcessors
        val combined = Array<AudioProcessor>(base.size + 1) { i ->
            if (i == 0) singAlong else base[i - 1]
        }
        cached = combined
        return combined
    }

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters =
        delegate.applyPlaybackParameters(playbackParameters)

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean =
        delegate.applySkipSilenceEnabled(skipSilenceEnabled)

    override fun getMediaDuration(playoutDuration: Long): Long =
        delegate.getMediaDuration(playoutDuration)

    override fun getSkippedOutputFrameCount(): Long =
        delegate.skippedOutputFrameCount
}

/**
 * Real-Time Pipelined MDX-Net (UVR_MDXNET_KARA.onnx) AI Stem Separator AudioProcessor.
 *
 * - Rapidly buffers the first 267,264 stereo frames (~5.5s) from MediaCodec and runs
 *   UVR_MDXNET_KARA.onnx on a dedicated high-priority background worker thread.
 * - Subtracts the neural network's predicted Vocal stem from the original mix:
 *     Instrumental = Mix - AiVocal
 *     Output = Mix - cut * AiVocal
 * - Stream-paces output emission (emitting at most [inFrames] + 512 per queueInput call)
 *   so ExoPlayer continuously feeds new decoded frames to the background ONNX worker while
 *   keeping slider response at ~20 ms latency.
 */
@UnstableApi
class SingAlongAudioProcessor : BaseAudioProcessor() {
    companion object {
        // Total window required by UVR_MDXNET_KARA.onnx (255 * 1024 + 6144 = 267,264 samples)
        private const val WINDOW_SAMPLES = (SingAlongAiEngine.DIM_T - 1) * SingAlongAiEngine.HOP_SIZE + SingAlongAiEngine.N_FFT
        // 16-hop context margin (16 * 1024 = 16,384 samples) on each side
        private const val CONTEXT_MARGIN = 16 * SingAlongAiEngine.HOP_SIZE
        // 224-hop valid center stride (224 * 1024 = 229,376 samples, ~4.78s) emitted per ONNX pass
        private const val STRIDE_SAMPLES = 224 * SingAlongAiEngine.HOP_SIZE
        // Ring capacities (524,288 stereo frames = ~11 seconds)
        private const val RING_CAP = 524_288
        private const val RING_MASK = RING_CAP - 1
    }

    private val lock = Object()

    private val inRingL = FloatArray(RING_CAP)
    private val inRingR = FloatArray(RING_CAP)
    private var inHead = 0L
    private var inTail = 0L

    private val outMixL = FloatArray(RING_CAP)
    private val outMixR = FloatArray(RING_CAP)
    private val outVocL = FloatArray(RING_CAP)
    private val outVocR = FloatArray(RING_CAP)
    private var outWrite = 0L
    private var outRead = 0L

    private val workInL = FloatArray(WINDOW_SAMPLES)
    private val workInR = FloatArray(WINDOW_SAMPLES)
    private val workVocL = FloatArray(WINDOW_SAMPLES)
    private val workVocR = FloatArray(WINDOW_SAMPLES)

    // Fallback 4-pole center vocal extractor used ONLY if an ONNX pass fails
    private var fbLp1 = 0f; private var fbLp2 = 0f; private var fbLp3 = 0f; private var fbLp4 = 0f
    private var aBass = 0.02f

    @Volatile private var workerAlive = false
    @Volatile private var generation = 0
    private var workerThread: Thread? = null
    private var smoothCut = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.channelCount != 2) return AudioProcessor.AudioFormat.NOT_SET
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT &&
            enc != C.ENCODING_PCM_FLOAT &&
            enc != C.ENCODING_PCM_24BIT &&
            enc != C.ENCODING_PCM_32BIT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = inputAudioFormat.sampleRate.toFloat().coerceAtLeast(8000f)
        aBass = (1f - exp((-2.0 * PI * 150.0 / sr).toFloat())).coerceIn(0.001f, 0.99f)
        ensureWorkerStarted()
        return inputAudioFormat
    }

    private fun ensureWorkerStarted() {
        synchronized(lock) {
            if (workerAlive && workerThread?.isAlive == true) return
            workerAlive = true
            workerThread = Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                SingAlongAiEngine.ensureLoaded()
                workerLoop()
            }, "SingAlong-ONNX-Worker").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun workerLoop() {
        while (workerAlive) {
            val myGen: Int
            synchronized(lock) {
                while (workerAlive && (
                        !AppSettings.vocalReductionEnabled.value ||
                        (inHead - inTail) < WINDOW_SAMPLES ||
                        (outWrite - outRead) > (RING_CAP - STRIDE_SAMPLES - 8192)
                    )
                ) {
                    lock.wait(100L)
                }
                if (!workerAlive) return
                myGen = generation
                val base = inTail
                for (i in 0 until WINDOW_SAMPLES) {
                    val idx = ((base + i) and RING_MASK.toLong()).toInt()
                    workInL[i] = inRingL[idx]
                    workInR[i] = inRingR[idx]
                }
            }

            val ok = SingAlongAiEngine.separateVocalBlock(
                inL = workInL,
                inR = workInR,
                outVocalL = workVocL,
                outVocalR = workVocR,
            )

            synchronized(lock) {
                if (myGen == generation) {
                    for (i in 0 until STRIDE_SAMPLES) {
                        val srcIdx = CONTEXT_MARGIN + i
                        val dstIdx = ((outWrite + i) and RING_MASK.toLong()).toInt()
                        val mL = workInL[srcIdx]
                        val mR = workInR[srcIdx]
                        outMixL[dstIdx] = mL
                        outMixR[dstIdx] = mR
                        if (ok) {
                            outVocL[dstIdx] = workVocL[srcIdx]
                            outVocR[dstIdx] = workVocR[srcIdx]
                        } else {
                            // Fallback center vocal estimate if ONNX ever fails
                            val mid = 0.5f * (mL + mR)
                            fbLp1 += aBass * (mid - fbLp1)
                            fbLp2 += aBass * (fbLp1 - fbLp2)
                            fbLp3 += aBass * (fbLp2 - fbLp3)
                            fbLp4 += aBass * (fbLp3 - fbLp4)
                            val centerVoc = mid - fbLp4
                            outVocL[dstIdx] = centerVoc
                            outVocR[dstIdx] = centerVoc
                        }
                    }
                    outWrite += STRIDE_SAMPLES
                    inTail += STRIDE_SAMPLES
                    lock.notifyAll()
                }
            }
        }
    }

    private fun resetQueuesLocked() {
        generation++
        for (i in 0 until CONTEXT_MARGIN) {
            inRingL[i] = 0f
            inRingR[i] = 0f
        }
        inHead = CONTEXT_MARGIN.toLong()
        inTail = 0L
        outWrite = 0L
        outRead = 0L
        fbLp1 = 0f; fbLp2 = 0f; fbLp3 = 0f; fbLp4 = 0f
        lock.notifyAll()
    }

    override fun onFlush() {
        synchronized(lock) {
            resetQueuesLocked()
        }
    }

    override fun onReset() {
        synchronized(lock) {
            workerAlive = false
            resetQueuesLocked()
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val enabled = AppSettings.vocalReductionEnabled.value
        val targetCut = if (enabled) AppSettings.vocalReductionLevel.value.coerceIn(0f, 1f) else 0f

        if (!enabled) {
            smoothCut = 0f
            synchronized(lock) {
                if (outWrite != 0L || inHead > CONTEXT_MARGIN) {
                    resetQueuesLocked()
                }
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        ensureWorkerStarted()
        inputBuffer.order(ByteOrder.nativeOrder())

        val enc = inputAudioFormat.encoding
        val bytesPerFrame = when (enc) {
            C.ENCODING_PCM_16BIT -> 4
            C.ENCODING_PCM_24BIT -> 6
            else -> 8
        }
        val inFrames = remaining / bytesPerFrame

        // 1. Push incoming decoded frames into inRing
        synchronized(lock) {
            for (f in 0 until inFrames) {
                val l: Float
                val r: Float
                when (enc) {
                    C.ENCODING_PCM_16BIT -> {
                        l = inputBuffer.short.toFloat() / 32768f
                        r = inputBuffer.short.toFloat() / 32768f
                    }
                    C.ENCODING_PCM_FLOAT -> {
                        l = inputBuffer.float
                        r = inputBuffer.float
                    }
                    C.ENCODING_PCM_24BIT -> {
                        val lInt = (inputBuffer.get().toInt() and 0xFF) or
                            ((inputBuffer.get().toInt() and 0xFF) shl 8) or
                            (inputBuffer.get().toInt() shl 16)
                        val rInt = (inputBuffer.get().toInt() and 0xFF) or
                            ((inputBuffer.get().toInt() and 0xFF) shl 8) or
                            (inputBuffer.get().toInt() shl 16)
                        l = lInt / 8388608f
                        r = rInt / 8388608f
                    }
                    else -> {
                        l = inputBuffer.int.toFloat() / 2147483648f
                        r = inputBuffer.int.toFloat() / 2147483648f
                    }
                }
                val idx = (inHead and RING_MASK.toLong()).toInt()
                inRingL[idx] = l
                inRingR[idx] = r
                inHead++
            }
            if (inputBuffer.hasRemaining()) {
                inputBuffer.position(inputBuffer.limit())
            }
            lock.notifyAll()

            // Wait for the background ONNX worker when a full window is buffered and output is dry
            if ((inHead - inTail) >= WINDOW_SAMPLES && (outWrite - outRead) == 0L) {
                val startGen = generation
                val deadline = System.currentTimeMillis() + 12_000L
                while (generation == startGen && (outWrite - outRead) == 0L && System.currentTimeMillis() < deadline) {
                    lock.wait(100L)
                }
            }
        }

        // 2. Stream-pace output emission: emit at most (inFrames + 512) per queueInput call
        //    so MediaCodec keeps feeding inRing ahead of playback and slider updates react in ~20ms
        val framesToEmit: Int
        synchronized(lock) {
            val avail = (outWrite - outRead).toInt().coerceAtLeast(0)
            val maxPace = (inFrames + 512).coerceAtLeast(2048)
            framesToEmit = avail.coerceAtMost(maxPace)
        }

        if (framesToEmit == 0) {
            val out = replaceOutputBuffer(0)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(framesToEmit * bytesPerFrame)
        out.order(ByteOrder.nativeOrder())

        synchronized(lock) {
            for (f in 0 until framesToEmit) {
                smoothCut += (targetCut - smoothCut) * 0.005f
                val cut = smoothCut.coerceIn(0f, 1f)

                val idx = (outRead and RING_MASK.toLong()).toInt()
                outRead++
                val mixL = outMixL[idx]
                val mixR = outMixR[idx]
                val vocL = outVocL[idx]
                val vocR = outVocR[idx]

                // Subtract AI-predicted Vocal stem from original mix:
                // cut = 1.0 (0% slider) -> Pure Karaoke Instrumental (mix - voc)
                // cut = 0.0 (100% slider) -> Original Mix
                val finalL = (mixL - cut * vocL).coerceIn(-1f, 1f)
                val finalR = (mixR - cut * vocR).coerceIn(-1f, 1f)

                when (enc) {
                    C.ENCODING_PCM_16BIT -> {
                        out.putShort((finalL * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                        out.putShort((finalR * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    }
                    C.ENCODING_PCM_FLOAT -> {
                        out.putFloat(finalL)
                        out.putFloat(finalR)
                    }
                    C.ENCODING_PCM_24BIT -> {
                        val oL = (finalL * 8388607f).toInt().coerceIn(-8388608, 8388607)
                        val oR = (finalR * 8388607f).toInt().coerceIn(-8388608, 8388607)
                        out.put(oL.toByte()); out.put((oL shr 8).toByte()); out.put((oL shr 16).toByte())
                        out.put(oR.toByte()); out.put((oR shr 8).toByte()); out.put((oR shr 16).toByte())
                    }
                    else -> {
                        out.putInt((finalL * 2147483647f).toInt())
                        out.putInt((finalR * 2147483647f).toInt())
                    }
                }
            }
            lock.notifyAll()
        }
        out.flip()
    }
}
