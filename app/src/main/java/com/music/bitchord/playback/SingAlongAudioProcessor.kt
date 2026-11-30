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
import java.util.Arrays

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
 * Pipelined Background MDX-Net ONNX Stem Separator AudioProcessor.
 *
 * - Rapidly buffers decoded PCM frames into a sliding 267,264-sample MDX-Net window.
 * - Runs UVR_MDXNET_KARA.onnx on a dedicated background worker thread so subsequent chunks are
 *   separated in the background while the current 4.1-second separated chunk plays.
 * - Mixes Instrumental + (1 - cut) * Vocal per sample at output time for 0 ms slider response.
 */
@UnstableApi
class SingAlongAudioProcessor : BaseAudioProcessor() {
    companion object {
        // Total window required by UVR_MDXNET_KARA.onnx (255 * 1024 + 6144 = 267,264 samples)
        private const val WINDOW_SAMPLES = (SingAlongAiEngine.DIM_T - 1) * SingAlongAiEngine.HOP_SIZE + SingAlongAiEngine.N_FFT
        // 32-hop context margin (32 * 1024 = 32,768 samples) on each side eliminates boundary artifacts
        private const val CONTEXT_MARGIN = 32 * SingAlongAiEngine.HOP_SIZE
        // 192-hop valid center stride (192 * 1024 = 196,608 samples, ~4.1s) emitted per ONNX pass
        private const val STRIDE_SAMPLES = 192 * SingAlongAiEngine.HOP_SIZE
        // Ring capacities (power of 2: 524,288 stereo frames = ~11 seconds)
        private const val RING_CAP = 524_288
        private const val RING_MASK = RING_CAP - 1
    }

    private val lock = Object()

    // Decoded PCM input ring fed by ExoPlayer
    private val inRingL = FloatArray(RING_CAP)
    private val inRingR = FloatArray(RING_CAP)
    private var inHead = 0L // Next sample index to write
    private var inTail = 0L // Start of next MDX window to process

    // Separated Instrumental + Mix output ring drained to AudioTrack
    private val outMixL = FloatArray(RING_CAP)
    private val outMixR = FloatArray(RING_CAP)
    private val outInstL = FloatArray(RING_CAP)
    private val outInstR = FloatArray(RING_CAP)
    private var outWrite = 0L
    private var outRead = 0L

    private val workInL = FloatArray(WINDOW_SAMPLES)
    private val workInR = FloatArray(WINDOW_SAMPLES)
    private val workInstL = FloatArray(WINDOW_SAMPLES)
    private val workInstR = FloatArray(WINDOW_SAMPLES)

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
        ensureWorkerStarted()
        return inputAudioFormat
    }

    private fun ensureWorkerStarted() {
        synchronized(lock) {
            if (workerAlive && workerThread?.isAlive == true) return
            workerAlive = true
            workerThread = Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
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
                        (outWrite - outRead) > (RING_CAP - STRIDE_SAMPLES - 4096)
                    )
                ) {
                    lock.wait(250L)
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

            val ok = SingAlongAiEngine.separateInstrumentalBlock(
                inL = workInL,
                inR = workInR,
                outInstL = workInstL,
                outInstR = workInstR,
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
                        outInstL[dstIdx] = if (ok) workInstL[srcIdx] else mL
                        outInstR[dstIdx] = if (ok) workInstR[srcIdx] else mR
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
        // Pre-seed CONTEXT_MARGIN of silence so the very first song sample sits inside the valid stride
        for (i in 0 until CONTEXT_MARGIN) {
            inRingL[i] = 0f
            inRingR[i] = 0f
        }
        inHead = CONTEXT_MARGIN.toLong()
        inTail = 0L
        outWrite = 0L
        outRead = 0L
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

        // 1. Decode incoming PCM frames into the input ring buffer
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

            // If we have enough input for an ONNX pass and the output queue is empty,
            // wait for the background ONNX worker to finish the chunk (the 2-4s AI buffering delay)
            if ((inHead - inTail) >= WINDOW_SAMPLES && (outWrite - outRead) == 0L) {
                val startGen = generation
                val deadline = System.currentTimeMillis() + 6000L
                while (generation == startGen && (outWrite - outRead) == 0L && System.currentTimeMillis() < deadline) {
                    lock.wait(100L)
                }
            }
        }

        // 2. Drain available AI-separated frames from outInst / outMix and mix with live vocal slider
        val framesToEmit: Int
        synchronized(lock) {
            val avail = (outWrite - outRead).toInt().coerceAtLeast(0)
            // When the first chunk finishes, emit up to STRIDE_SAMPLES so DefaultAudioSink has a deep buffer
            // while the background ONNX thread computes the next chunk in parallel
            framesToEmit = avail.coerceAtMost(STRIDE_SAMPLES)
        }

        if (framesToEmit == 0) {
            // Still accumulating the initial 5.5s window from the decoder (takes ~20ms of fast decoding)
            val out = replaceOutputBuffer(0)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(framesToEmit * bytesPerFrame)
        out.order(ByteOrder.nativeOrder())

        synchronized(lock) {
            for (f in 0 until framesToEmit) {
                smoothCut += (targetCut - smoothCut) * 0.004f
                val vocalGain = (1f - smoothCut).coerceIn(0f, 1f)

                val idx = (outRead and RING_MASK.toLong()).toInt()
                outRead++
                val instL = outInstL[idx]
                val instR = outInstR[idx]
                val vocL = outMixL[idx] - instL
                val vocR = outMixR[idx] - instR

                val finalL = (instL + vocalGain * vocL).coerceIn(-1f, 1f)
                val finalR = (instR + vocalGain * vocR).coerceIn(-1f, 1f)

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
