package com.music.bitchord.playback

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.nio.FloatBuffer
import java.util.Arrays
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * KUIELab-MDX-Net (UVR_MDXNET_KARA.onnx, 29.7 MB) Neural Vocal Stem Separator.
 *
 * Per UVR's official mdx_model_data.json specification (MD5: 26d308f91f3423a67dc69a6d12a8793d):
 * - n_fft = 6144 (3 x 2048), hop_length = 1024, dim_f = 2048, dim_t = 256, compensate = 1.035
 * - primary_stem = "Vocals" (the network outputs the separated Lead Vocal stem;
 *   the Karaoke Instrumental stem is Mix - ModelOutput).
 */
object SingAlongAiEngine {
    private const val TAG = "SingAlongAiEngine"
    private const val MODEL_ASSET_NAME = "UVR_MDXNET_KARA.onnx"
    const val N_FFT = 6144          // 3 * 2048
    private const val SUB_FFT = 2048 // 2^11
    const val HOP_SIZE = 1024       // 6x overlap (6144 / 1024 = 6)
    const val DIM_F = 2048
    const val DIM_T = 256
    private const val COMPENSATE = 1.035f
    // Periodic Hann^2 sum at 6x overlap (6144 / 1024 = 6): (3/8) * 6 = 2.25
    private const val COLA_NORM = 2.25f

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var appContext: Context? = null
    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var inputName: String = "input"

    @Volatile var modelReady: Boolean = false
        private set

    private val hannWindow = FloatArray(N_FFT) { n ->
        (0.5 * (1.0 - cos(2.0 * PI * n / N_FFT))).toFloat()
    }

    private val bitRev2048 = IntArray(SUB_FFT).apply {
        for (i in 0 until SUB_FFT) {
            var rev = 0
            var v = i
            for (b in 0 until 11) {
                rev = (rev shl 1) or (v and 1)
                v = v ushr 1
            }
            this[i] = rev
        }
    }
    private val cos2048 = FloatArray(SUB_FFT / 2) { i -> cos(-2.0 * PI * i / SUB_FFT).toFloat() }
    private val sin2048 = FloatArray(SUB_FFT / 2) { i -> sin(-2.0 * PI * i / SUB_FFT).toFloat() }

    private val tw1Cos = FloatArray(N_FFT) { k -> cos(-2.0 * PI * k / N_FFT).toFloat() }
    private val tw1Sin = FloatArray(N_FFT) { k -> sin(-2.0 * PI * k / N_FFT).toFloat() }
    private val tw2Cos = FloatArray(N_FFT) { k -> cos(-4.0 * PI * k / N_FFT).toFloat() }
    private val tw2Sin = FloatArray(N_FFT) { k -> sin(-4.0 * PI * k / N_FFT).toFloat() }

    private const val PLANE_STRIDE = DIM_F * DIM_T
    private val tensorFloats = FloatArray(4 * PLANE_STRIDE)
    private val outFloats = FloatArray(4 * PLANE_STRIDE)
    private val subRe0 = FloatArray(SUB_FFT); private val subIm0 = FloatArray(SUB_FFT)
    private val subRe1 = FloatArray(SUB_FFT); private val subIm1 = FloatArray(SUB_FFT)
    private val subRe2 = FloatArray(SUB_FFT); private val subIm2 = FloatArray(SUB_FFT)
    private val zRe = FloatArray(N_FFT)
    private val zIm = FloatArray(N_FFT)

    fun init(context: Context) {
        appContext = context.applicationContext
        scope.launch {
            ensureLoaded(appContext)
        }
    }

    private fun resolveContext(passed: Context?): Context? {
        if (passed != null) return passed.applicationContext
        if (appContext != null) return appContext
        return runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val app = at.getMethod("currentApplication").invoke(null) as? Context
            app?.applicationContext?.also { appContext = it }
        }.getOrNull()
    }

    @Synchronized
    fun ensureLoaded(context: Context? = null): Boolean {
        if (modelReady && ortSession != null) return true
        return runCatching {
            val ctx = resolveContext(context) ?: return false
            val modelFile = File(ctx.filesDir, MODEL_ASSET_NAME)
            if (!modelFile.exists() || modelFile.length() < 25_000_000L) {
                val tmp = File(ctx.filesDir, "$MODEL_ASSET_NAME.tmp")
                ctx.assets.open(MODEL_ASSET_NAME).use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output, 65_536) }
                }
                if (modelFile.exists()) modelFile.delete()
                tmp.renameTo(modelFile)
            }
            val env = OrtEnvironment.getEnvironment()
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(4, 8)
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                runCatching { addXnnpack(mapOf("intra_op_num_threads" to threads.toString())) }
            }
            val session = env.createSession(modelFile.absolutePath, opts)
            inputName = session.inputNames.firstOrNull() ?: "input"
            val info = session.inputInfo[inputName]?.info as? TensorInfo
            Log.i(TAG, "Loaded $MODEL_ASSET_NAME input=$inputName shape=${info?.shape?.contentToString()}")
            ortEnv = env
            ortSession = session
            modelReady = true
            true
        }.onFailure { e ->
            Log.e(TAG, "Failed to load $MODEL_ASSET_NAME: ${e.message}", e)
        }.getOrDefault(false)
    }

    private fun fft2048(re: FloatArray, im: FloatArray, invert: Boolean) {
        for (i in 0 until SUB_FFT) {
            val j = bitRev2048[i]
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        val sign = if (invert) -1f else 1f
        var len = 2
        while (len <= SUB_FFT) {
            val half = len ushr 1
            val step = SUB_FFT / len
            var i = 0
            while (i < SUB_FFT) {
                var k = 0
                for (j in 0 until half) {
                    val wr = cos2048[k]
                    val wi = sin2048[k] * sign
                    val u = i + j
                    val v = u + half
                    val vr = re[v] * wr - im[v] * wi
                    val vi = re[v] * wi + im[v] * wr
                    re[v] = re[u] - vr
                    im[v] = im[u] - vi
                    re[u] += vr
                    im[u] += vi
                    k += step
                }
                i += len
            }
            len = len shl 1
        }
    }

    /**
     * Runs UVR_MDXNET_KARA.onnx on a 267,264-sample stereo window and reconstructs the
     * separated time-domain LEAD VOCAL stem into [outVocalL] and [outVocalR].
     */
    @Synchronized
    fun separateVocalBlock(
        inL: FloatArray,
        inR: FloatArray,
        outVocalL: FloatArray,
        outVocalR: FloatArray,
    ): Boolean {
        if (!modelReady && !ensureLoaded()) return false
        val session = ortSession ?: return false
        val env = ortEnv ?: return false

        val ch0 = 0
        val ch1 = PLANE_STRIDE
        val ch2 = 2 * PLANE_STRIDE
        val ch3 = 3 * PLANE_STRIDE

        // 1. Forward 6144-point STFT across DIM_T = 256 frames
        for (t in 0 until DIM_T) {
            val base = t * HOP_SIZE
            for (m in 0 until SUB_FFT) {
                val idx0 = base + 3 * m
                val idx1 = idx0 + 1
                val idx2 = idx0 + 2
                val w0 = hannWindow[3 * m]
                val w1 = hannWindow[3 * m + 1]
                val w2 = hannWindow[3 * m + 2]

                subRe0[m] = inL[idx0] * w0; subIm0[m] = inR[idx0] * w0
                subRe1[m] = inL[idx1] * w1; subIm1[m] = inR[idx1] * w1
                subRe2[m] = inL[idx2] * w2; subIm2[m] = inR[idx2] * w2
            }

            fft2048(subRe0, subIm0, invert = false)
            fft2048(subRe1, subIm1, invert = false)
            fft2048(subRe2, subIm2, invert = false)

            for (k in 0 until DIM_F) {
                val m = k
                val w1r = tw1Cos[k]; val w1i = tw1Sin[k]
                val w2r = tw2Cos[k]; val w2i = tw2Sin[k]

                val a1r = subRe1[m] * w1r - subIm1[m] * w1i
                val a1i = subRe1[m] * w1i + subIm1[m] * w1r
                val a2r = subRe2[m] * w2r - subIm2[m] * w2i
                val a2i = subRe2[m] * w2i + subIm2[m] * w2r

                val zReK = subRe0[m] + a1r + a2r
                val zImK = subIm0[m] + a1i + a2i

                val zReMir: Float
                val zImMir: Float
                if (k == 0) {
                    zReMir = zReK
                    zImMir = zImK
                } else {
                    val mirK = N_FFT - k
                    val mirM = SUB_FFT - k
                    val mw1r = tw1Cos[mirK]; val mw1i = tw1Sin[mirK]
                    val mw2r = tw2Cos[mirK]; val mw2i = tw2Sin[mirK]

                    val ma1r = subRe1[mirM] * mw1r - subIm1[mirM] * mw1i
                    val ma1i = subRe1[mirM] * mw1i + subIm1[mirM] * mw1r
                    val ma2r = subRe2[mirM] * mw2r - subIm2[mirM] * mw2i
                    val ma2i = subRe2[mirM] * mw2i + subIm2[mirM] * mw2r

                    zReMir = subRe0[mirM] + ma1r + ma2r
                    zImMir = subIm0[mirM] + ma1i + ma2i
                }

                val lRe = 0.5f * (zReK + zReMir)
                val lIm = 0.5f * (zImK - zImMir)
                val rRe = 0.5f * (zImK + zImMir)
                val rIm = -0.5f * (zReK - zReMir)

                val offset = k * DIM_T + t
                tensorFloats[ch0 + offset] = lRe
                tensorFloats[ch1 + offset] = lIm
                tensorFloats[ch2 + offset] = rRe
                tensorFloats[ch3 + offset] = rIm
            }
        }

        // 2. Run UVR_MDXNET_KARA.onnx Neural Inference: [1, 4, 2048, 256] -> [1, 4, 2048, 256] (Vocals Stem)
        val shape = longArrayOf(1L, 4L, DIM_F.toLong(), DIM_T.toLong())
        val ok = runCatching {
            OnnxTensor.createTensor(env, FloatBuffer.wrap(tensorFloats), shape).use { inTensor ->
                session.run(mapOf(inputName to inTensor)).use { res ->
                    val outTensor = res.firstOrNull()?.value as? OnnxTensor ?: return false
                    val fb = outTensor.floatBuffer
                    fb.rewind()
                    fb.get(outFloats)
                }
            }
            true
        }.onFailure { e ->
            Log.e(TAG, "ONNX inference failed: ${e.message}", e)
        }.getOrDefault(false)
        if (!ok) return false

        // 3. Inverse 6144-point STFT & Hann Overlap-Add to reconstruct the separated Vocal waveform
        Arrays.fill(outVocalL, 0f)
        Arrays.fill(outVocalR, 0f)
        val invScale = COMPENSATE / (N_FFT.toFloat() * COLA_NORM)

        for (t in 0 until DIM_T) {
            Arrays.fill(zRe, 0f)
            Arrays.fill(zIm, 0f)

            for (k in 0 until DIM_F) {
                val offset = k * DIM_T + t
                val lRe = outFloats[ch0 + offset]
                val lIm = outFloats[ch1 + offset]
                val rRe = outFloats[ch2 + offset]
                val rIm = outFloats[ch3 + offset]

                zRe[k] = lRe - rIm
                zIm[k] = lIm + rRe

                if (k > 0) {
                    val mir = N_FFT - k
                    zRe[mir] = lRe + rIm
                    zIm[mir] = -lIm + rRe
                }
            }

            for (m in 0 until SUB_FFT) {
                val idx0 = 3 * m
                val idx1 = idx0 + 1
                val idx2 = idx0 + 2
                subRe0[m] = zRe[idx0]; subIm0[m] = zIm[idx0]
                subRe1[m] = zRe[idx1]; subIm1[m] = zIm[idx1]
                subRe2[m] = zRe[idx2]; subIm2[m] = zIm[idx2]
            }

            fft2048(subRe0, subIm0, invert = true)
            fft2048(subRe1, subIm1, invert = true)
            fft2048(subRe2, subIm2, invert = true)

            val base = t * HOP_SIZE
            for (n in 0 until N_FFT) {
                val m = n and (SUB_FFT - 1)
                val w1r = tw1Cos[n]; val w1i = -tw1Sin[n]
                val w2r = tw2Cos[n]; val w2i = -tw2Sin[n]

                val a1r = subRe1[m] * w1r - subIm1[m] * w1i
                val a1i = subRe1[m] * w1i + subIm1[m] * w1r
                val a2r = subRe2[m] * w2r - subIm2[m] * w2i
                val a2i = subRe2[m] * w2i + subIm2[m] * w2r

                val vocL = (subRe0[m] + a1r + a2r) * hannWindow[n] * invScale
                val vocR = (subIm0[m] + a1i + a2i) * hannWindow[n] * invScale

                val outIdx = base + n
                outVocalL[outIdx] += vocL
                outVocalR[outIdx] += vocR
            }
        }
        return true
    }
}
