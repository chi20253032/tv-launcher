package com.example.m3etvlauncher.ui.companion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Reads QR codes with the back camera. Pictures are only looked at, never kept. */
private class QrCamera(private val ctx: Context, private val view: TextureView, private val onText: (String) -> Unit, private val onFail: () -> Unit) {
    private val thread = HandlerThread("qr").apply { start() }; private val h = Handler(thread.looper)
    private var device: CameraDevice? = null; private var reader: ImageReader? = null; private var closed = false
    private val W = 1280; private val H = 720

    fun start() {
        if (view.isAvailable) open() else view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = open()
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = fit()
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
        }
    }

    /** The camera's picture is wide; without this it would look squeezed in a tall view. */
    private fun fit() {
        val vw = view.width.toFloat(); val vh = view.height.toFloat(); if (vw == 0f || vh == 0f) return
        val want = if (vh >= vw) H.toFloat() / W else W.toFloat() / H; val have = vw / vh
        view.setTransform(android.graphics.Matrix().apply { if (have > want) setScale(1f, have / want, vw / 2, vh / 2) else setScale(want / have, 1f, vw / 2, vh / 2) })
    }

    @SuppressLint("MissingPermission") @Suppress("DEPRECATION")
    private fun open() { runCatching {
        fit()
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK } ?: cm.cameraIdList.first()
        val r = ImageReader.newInstance(W, H, ImageFormat.YUV_420_888, 2); reader = r
        var last = 0L
        r.setOnImageAvailableListener({ x ->
            val img = runCatching { x.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            val text = try {
                val now = System.currentTimeMillis(); if (now - last < 120) null else { last = now
                    val p = img.planes[0]; val b = ByteArray(p.buffer.remaining()).also { p.buffer.get(it) }; read(b, p.rowStride, img.height, img.width) }
            } catch (_: Exception) { null } finally { img.close() }
            if (text != null && !closed) view.post { if (!closed) onText(text) }
        }, h)
        val tex = view.surfaceTexture!!.apply { setDefaultBufferSize(W, H) }; val show = Surface(tex)
        cm.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(d: CameraDevice) {
                device = d; if (closed) { d.close(); return }
                runCatching { d.createCaptureSession(listOf(show, r.surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) { runCatching {
                        val q = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(show); addTarget(r.surface); set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) }
                        s.setRepeatingRequest(q.build(), null, h) } }
                    override fun onConfigureFailed(s: CameraCaptureSession) { view.post(onFail) }
                }, h) }.onFailure { view.post(onFail) }
            }
            override fun onDisconnected(d: CameraDevice) = d.close()
            override fun onError(d: CameraDevice, e: Int) { d.close(); view.post(onFail) }
        }, h)
    }.onFailure { view.post(onFail) } }

    fun close() { closed = true; runCatching { device?.close() }; runCatching { reader?.close() }; thread.quitSafely() }
}

/** The text in a grey picture, or null. */
internal fun read(luma: ByteArray, stride: Int, height: Int, width: Int): String? = runCatching {
    // The last row may be shorter than the stride.
    val full = if (luma.size >= stride * height) luma else luma.copyOf(stride * height)
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(full, stride, height, 0, 0, width, height, false)))).text
}.getOrNull()

@Composable
fun QrScanner(modifier: Modifier = Modifier, onFail: () -> Unit, onText: (String) -> Unit) {
    val ctx = LocalContext.current; val say by rememberUpdatedState(onText); val fail by rememberUpdatedState(onFail)
    val view = remember { TextureView(ctx) }
    AndroidView({ view }, modifier)
    DisposableEffect(view) { val c = QrCamera(ctx, view, { say(it) }, { fail() }); c.start(); onDispose { c.close() } }
}
