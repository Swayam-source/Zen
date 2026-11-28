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
 * Real-Time Chunked MDX-Net ONNX Stem Separator AudioProcessor.
 *
 * Buffers sliding blocks of stereo audio ((DIM_T - 1) * HOP + N_FFT = 267,264 samples, ~5.5s)
 * with a 192-hop (196,608 sample) valid center stride, runs UVR_MDXNET_KARA.onnx to separate
 * the true Instrumental stem (instL, instR) and Vocal stem (vocal = mix - inst), and mixes:
 *   out = inst + (1 - cut) * vocal
 */
@UnstableApi
class SingAlongAudioProcessor : BaseAudioProcessor() {
    companion object {
        // Total window required by UVR_MDXNET_KARA.onnx (255 * 1024 + 6144 = 267,264 samples)
        private const val WINDOW_SAMPLES = (SingAlongAiEngine.DIM_T - 1) * SingAlongAiEngine.HOP_SIZE + SingAlongAiEngine.N_FFT
        // 32-hop context margin (32 * 1024 = 32,768 samples) on each side eliminates boundary artifacts
        private const valCONTEXT_MARGIN = 32 * SingAlongAiEngine.HOP_SIZE
        // 192-hop valid center stride (192 * 1024 = 196,608 samples) emitted per ONNX pass
        private const val STRIDE_SAMPLES = 192 * SingAlongAiEngine.HOP_SIZE
    }

    private val inWindowL = FloatArray(WINDOW_SAMPLES)
    private val inWindowR = FloatArray(WINDOW_SAMPLES)
    private val outWindowInstL = FloatArray(WINDOW_SAMPLES)
    private val outWindowInstR = FloatArray(WINDOW_SAMPLES)

    // Pre-separated stems for the current active 196,608-sample stride so slider drags react in 0 ms
    private val readyMixL = FloatArray(STRIDE_SAMPLES)
    private val readyMixR = FloatArray(STRIDE_SAMPLES)
    private val readyInstL = FloatArray(STRIDE_SAMPLES)
    private val readyInstR = FloatArray(STRIDE_SAMPLES)

    private var writePos = CONTEXT_MARGIN
    private var readPos = STRIDE_SAMPLES // Trigger inference once the first window fills
    private var hasReadyStems = false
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
        return inputAudioFormat
    }

    override fun onFlush() {
        Arrays.fill(inWindowL, 0f)
        Arrays.fill(inWindowR, 0f)
        Arrays.fill(readyMixL, 0f)
        Arrays.fill(readyMixR, 0f)
        Arrays.fill(readyInstL, 0f)
        Arrays.fill(readyInstR, 0f)
        writePos = CONTEXT_MARGIN
        readPos = STRIDE_SAMPLES
        hasReadyStems = false
    }

    private fun runMdxBlockInference() {
        val ok = SingAlongAiEngine.separateInstrumentalBlock(
            inL = inWindowL,
            inR = inWindowR,
            outInstL = outWindowInstL,
            outInstR = outWindowInstR,
        )
        if (ok) {
            System.arraycopy(inWindowL, CONTEXT_MARGIN, readyMixL, 0, STRIDE_SAMPLES)
            System.arraycopy(inWindowR, CONTEXT_MARGIN, readyMixR, 0, STRIDE_SAMPLES)
            System.arraycopy(outWindowInstL, CONTEXT_MARGIN, readyInstL, 0, STRIDE_SAMPLES)
            System.arraycopy(outWindowInstR, CONTEXT_MARGIN, readyInstR, 0, STRIDE_SAMPLES)
            hasReadyStems = true
        } else {
            System.arraycopy(inWindowL, CONTEXT_MARGIN, readyMixL, 0, STRIDE_SAMPLES)
            System.arraycopy(inWindowR, CONTEXT_MARGIN, readyMixR, 0, STRIDE_SAMPLES)
            System.arraycopy(inWindowL, CONTEXT_MARGIN, readyInstL, 0, STRIDE_SAMPLES)
            System.arraycopy(inWindowR, CONTEXT_MARGIN, readyInstR, 0, STRIDE_SAMPLES)
        }
        // Slide input window left by STRIDE_SAMPLES (preserving last 2 * CONTEXT_MARGIN + N_FFT - HOP samples)
        val keep = WINDOW_SAMPLES - STRIDE_SAMPLES
        System.arraycopy(inWindowL, STRIDE_SAMPLES, inWindowL, 0, keep)
        System.arraycopy(inWindowR, STRIDE_SAMPLES, inWindowR, 0, keep)
        writePos = keep
        readPos = 0
    }

    @Suppress("NOTHING_TO_INLINE")
    private inline fun processSamplePair(l: Float, r: Float, targetCut: Float): Long {
        inWindowL[writePos] = l
        inWindowR[writePos] = r
        writePos++

        if (writePos >= WINDOW_SAMPLES) {
            runMdxBlockInference()
        }

        smoothCut += (targetCut - smoothCut) * 0.005f
        val vocalGain = (1f - smoothCut).coerceIn(0f, 1f)

        val outL: Float
        val outR: Float
        if (hasReadyStems && readPos < STRIDE_SAMPLES) {
            val instL = readyInstL[readPos]
            val instR = readyInstR[readPos]
            val vocL = readyMixL[readPos] - instL
            val vocR = readyMixR[readPos] - instR
            readPos++
            outL = (instL + vocalGain * vocL).coerceIn(-1f, 1f)
            outR = (instR + vocalGain * vocR).coerceIn(-1f, 1f)
        } else {
            // While initial ~3.5s chunk is filling before first ONNX forward pass
            outL = l
            outR = r
        }
        return (outL.toRawBits().toLong() shl 32) or (outR.toRawBits().toLong() and 0xFFFFFFFFL)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val enabled = AppSettings.vocalReductionEnabled.value
        val targetCut = if (enabled) AppSettings.vocalReductionLevel.value.coerceIn(0f, 1f) else 0f

        if (!enabled) {
            smoothCut = 0f
            if (hasReadyStems) {
                hasReadyStems = false
                writePos = CONTEXT_MARGIN
                readPos = STRIDE_SAMPLES
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.nativeOrder())

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 4) {
                    val l = inputBuffer.short.toFloat() / 32768f
                    val r = inputBuffer.short.toFloat() / 32768f
                    val packed = processSamplePair(l, r, targetCut)
                    val outL = Float.fromBits((packed ushr 32).toInt())
                    val outR = Float.fromBits(packed.toInt())
                    out.putShort((outL * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((outR * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 8) {
                    val l = inputBuffer.float
                    val r = inputBuffer.float
                    val packed = processSamplePair(l, r, targetCut)
                    out.putFloat(Float.fromBits((packed ushr 32).toInt()))
                    out.putFloat(Float.fromBits(packed.toInt()))
                }
            }
            C.ENCODING_PCM_24BIT -> {
                while (inputBuffer.remaining() >= 6) {
                    val lInt = (inputBuffer.get().toInt() and 0xFF) or
                        ((inputBuffer.get().toInt() and 0xFF) shl 8) or
                        (inputBuffer.get().toInt() shl 16)
                    val rInt = (inputBuffer.get().toInt() and 0xFF) or
                        ((inputBuffer.get().toInt() and 0xFF) shl 8) or
                        (inputBuffer.get().toInt() shl 16)
                    val packed = processSamplePair(lInt / 8388608f, rInt / 8388608f, targetCut)
                    val oL = (Float.fromBits((packed ushr 32).toInt()) * 8388607f).toInt().coerceIn(-8388608, 8388607)
                    val oR = (Float.fromBits(packed.toInt()) * 8388607f).toInt().coerceIn(-8388608, 8388607)
                    out.put(oL.toByte()); out.put((oL shr 8).toByte()); out.put((oL shr 16).toByte())
                    out.put(oR.toByte()); out.put((oR shr 8).toByte()); out.put((oR shr 16).toByte())
                }
            }
            C.ENCODING_PCM_32BIT -> {
                while (inputBuffer.remaining() >= 8) {
                    val l = inputBuffer.int.toFloat() / 2147483648f
                    val r = inputBuffer.int.toFloat() / 2147483648f
                    val packed = processSamplePair(l, r, targetCut)
                    val oL = (Float.fromBits((packed ushr 32).toInt()) * 2147483647f).toInt()
                    val oR = (Float.fromBits(packed.toInt()) * 2147483647f).toInt()
                    out.putInt(oL)
                    out.putInt(oR)
                }
            }
        }
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }
}
