package com.stormvr.app.vrroom

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Range
import android.view.Surface
import com.stormvr.app.core.CamGeom

/**
 * PLANO B quando o ARCore não existe no aparelho (ex.: Poco X7 normal, "UnavailableDeviceNotCompatibleException").
 * Abre a câmera traseira direto pela Camera2 e entrega:
 *  - quadros YUV (~640x480) para o rastreador de MÃOS (MediaPipe não precisa do ARCore);
 *  - a imagem da câmera numa SurfaceTexture para o MODO CÂMERA (passthrough).
 * O que se perde sem ARCore é só a POSIÇÃO (6DoF): a rotação continua vindo do giroscópio.
 *
 * Linhas de execução: a câmera roda numa HandlerThread própria; o VrRenderer (thread do GL) pega o quadro mais novo
 * com [acquireLatest] e atualiza a textura com [updateTexImage].
 */
class CameraFallback(private val ctx: Context) {

    @Volatile var running = false
        private set
    @Volatile var lastError = ""
        private set
    /** Tamanho do quadro das mãos e da imagem do passthrough (eixos do SENSOR, antes de girar). */
    @Volatile var handW = 0
        private set
    @Volatile var handH = 0
        private set
    @Volatile var previewW = 0
        private set
    @Volatile var previewH = 0
        private set
    /** Intrínsecos {fx, fy, cx, cy} em pixels do quadro das mãos e do preview. */
    @Volatile var handK = floatArrayOf(500f, 500f, 320f, 240f)
        private set
    @Volatile var previewK = floatArrayOf(1000f, 1000f, 640f, 480f)
        private set
    @Volatile var sensorOrientation = 90
        private set
    /** true = o carimbo de tempo dos quadros está no relógio elapsedRealtimeNanos (o mesmo dos sensores de rotação). */
    @Volatile var realtimeClock = false
        private set
    @Volatile var fps = 0
        private set

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var wantHands = false
    private var previewTex: SurfaceTexture? = null
    @Volatile private var frameNew = false
    private var fpsCount = 0
    private var fpsT = 0L

    /** true se o aparelho tem câmera traseira acessível pela Camera2. */
    fun available(): Boolean = try { pickCamera(cm()) != null } catch (_: Exception) { false }

    /**
     * Liga a câmera. [hands] = gerar quadros para o rastreador de mãos; [tex] = SurfaceTexture (criada na thread do GL,
     * com a textura OES do VrRenderer) para o modo câmera, ou null. Chamar de novo com outra combinação reinicia a sessão.
     */
    @SuppressLint("MissingPermission")   // a Sala VR pede CAMERA antes de chegar aqui
    @Synchronized
    fun start(hands: Boolean, tex: SurfaceTexture?) {
        if (running && hands == wantHands && tex === previewTex) return
        stop()
        if (!hands && tex == null) return
        wantHands = hands
        previewTex = tex
        val th = HandlerThread("StormVR-Camera2").also { it.start() }
        thread = th
        val h = Handler(th.looper)
        handler = h
        try {
            val m = cm()
            val id = pickCamera(m) ?: run { lastError = "sem câmera traseira"; return }
            val ch = m.getCameraCharacteristics(id)
            sensorOrientation = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            realtimeClock = ch.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) ==
                CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?: run { lastError = "câmera sem configurações"; return }
            val yuv = map.getOutputSizes(ImageFormat.YUV_420_888)?.flatMap { listOf(it.width, it.height) }?.toIntArray() ?: IntArray(0)
            val prv = map.getOutputSizes(SurfaceTexture::class.java)?.flatMap { listOf(it.width, it.height) }?.toIntArray() ?: IntArray(0)
            val hs = CamGeom.pickSize(yuv, 4f / 3f, 640L * 480L) ?: intArrayOf(640, 480)
            val ps = CamGeom.pickSize(prv, 4f / 3f, 1280L * 960L) ?: intArrayOf(1280, 960)
            handW = hs[0]; handH = hs[1]; previewW = ps[0]; previewH = ps[1]
            val active = ch.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            val aw = active?.width() ?: 4000
            val ah = active?.height() ?: 3000
            val calib = ch.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION)
            val focal = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
            val phys = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            handK = CamGeom.intrinsicsFor(handW, handH, calib, aw, ah, focal, phys?.width ?: 0f, phys?.height ?: 0f)
            previewK = CamGeom.intrinsicsFor(previewW, previewH, calib, aw, ah, focal, phys?.width ?: 0f, phys?.height ?: 0f)
            val fpsRange = pickFps(ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))

            if (hands) reader = ImageReader.newInstance(handW, handH, ImageFormat.YUV_420_888, 3)
            if (tex != null) {
                tex.setDefaultBufferSize(previewW, previewH)
                tex.setOnFrameAvailableListener({ frameNew = true }, h)
                previewSurface = Surface(tex)
            }
            m.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    device = d
                    createSession(d, fpsRange)
                }
                override fun onDisconnected(d: CameraDevice) { lastError = "câmera desconectada"; d.close(); device = null; running = false }
                override fun onError(d: CameraDevice, error: Int) { lastError = "erro da câmera $error"; d.close(); device = null; running = false }
            }, h)
            running = true
            lastError = ""
        } catch (e: Exception) {
            lastError = "${e.javaClass.simpleName}: ${e.message ?: ""}"
            stop()
        }
    }

    @Suppress("DEPRECATION")   // createCaptureSession(List<Surface>) funciona do Android 8 ao 16
    private fun createSession(d: CameraDevice, fpsRange: Range<Int>?) {
        val targets = ArrayList<Surface>()
        reader?.surface?.let { targets.add(it) }
        previewSurface?.let { targets.add(it) }
        if (targets.isEmpty()) return
        try {
            d.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    session = s
                    try {
                        val rb = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                        for (t in targets) rb.addTarget(t)
                        // mãos a 20-60 cm: foco contínuo; exposição curta reduz o borrão das mãos em movimento
                        rb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                        rb.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                        if (fpsRange != null) rb.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
                        s.setRepeatingRequest(rb.build(), null, handler)
                    } catch (e: Exception) {
                        lastError = "pedido da câmera: ${e.javaClass.simpleName}"
                    }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) { lastError = "a câmera recusou a configuração" }
            }, handler)
        } catch (e: Exception) {
            lastError = "sessão da câmera: ${e.javaClass.simpleName}"
        }
    }

    /** Quadro YUV mais novo para as mãos (ou null). Quem chama FECHA a imagem. Chamar na thread do GL. */
    fun acquireLatest(): Image? {
        val r = reader ?: return null
        val img = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return null
        fpsCount++
        val now = System.nanoTime()
        if (now - fpsT > 1_000_000_000L) { fps = fpsCount; fpsCount = 0; fpsT = now }
        return img
    }

    /** Carimbo de um quadro no relógio dos sensores (elapsedRealtimeNanos). Se a câmera usa outro relógio, usa "agora". */
    fun frameTimeNs(img: Image): Long = if (realtimeClock) img.timestamp else SystemClock.elapsedRealtimeNanos()

    /** Atualiza a textura do passthrough se chegou imagem nova. Thread do GL. Devolve true se atualizou. */
    fun updateTexImage(mat: FloatArray): Boolean {
        val t = previewTex ?: return false
        if (!frameNew) return false
        frameNew = false
        return try { t.updateTexImage(); t.getTransformMatrix(mat); lastTexTs = t.timestamp; true } catch (_: Exception) { false }
    }

    /** Carimbo (relógio da câmera) da última imagem posta na textura do passthrough. */
    @Volatile var lastTexTs = 0L
        private set

    @Synchronized
    fun stop() {
        running = false
        try { session?.close() } catch (_: Exception) {}
        session = null
        try { device?.close() } catch (_: Exception) {}
        device = null
        try { reader?.close() } catch (_: Exception) {}
        reader = null
        try { previewSurface?.release() } catch (_: Exception) {}
        previewSurface = null
        previewTex?.setOnFrameAvailableListener(null)
        previewTex = null
        thread?.quitSafely()
        thread = null
        handler = null
        frameNew = false
    }

    private fun cm() = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    /** Câmera traseira principal (a primeira traseira listada costuma ser a principal/lógica). */
    private fun pickCamera(m: CameraManager): String? {
        for (id in m.cameraIdList) {
            val f = m.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
            if (f == CameraCharacteristics.LENS_FACING_BACK) return id
        }
        return null
    }

    /** Maior taxa fixa disponível até 60 fps (mais quadros = mãos mais fluidas). */
    private fun pickFps(ranges: Array<Range<Int>>?): Range<Int>? {
        if (ranges == null) return null
        var best: Range<Int>? = null
        for (r in ranges) {
            if (r.upper > 60) continue
            if (best == null || r.upper > best.upper || (r.upper == best.upper && r.lower > best.lower)) best = r
        }
        return best
    }
}
