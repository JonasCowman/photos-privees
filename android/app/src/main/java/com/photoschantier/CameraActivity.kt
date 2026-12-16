package com.photoschantier

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.OrientationEventListener
import android.view.Surface
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import java.io.File

/** Appareil photo intégré : chaque photo va directement dans le dossier, sans étape de validation. */
class CameraActivity : AppCompatActivity() {
    private lateinit var dir: File
    private lateinit var preview: PreviewView
    private lateinit var flashBtn: MaterialButton
    private lateinit var zoomBtn: MaterialButton
    private lateinit var last: ShapeableImageView
    private lateinit var count: TextView
    private lateinit var blink: View
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var flash = false
    private var wide = false
    private var taken = 0

    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) start() else { toast("Autorisez l'appareil photo pour prendre des photos."); finish() }
    }

    // L'écran reste en portrait : on suit la façon dont le téléphone est tenu pour orienter les photos.
    private val orientation by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(deg: Int) {
                if (deg == ORIENTATION_UNKNOWN) return
                capture?.targetRotation = when (deg) {
                    in 45 until 135 -> Surface.ROTATION_270
                    in 135 until 225 -> Surface.ROTATION_180
                    in 225 until 315 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
            }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_camera)
        dir = File(intent.getStringExtra("dir")!!)
        flash = getPreferences(MODE_PRIVATE).getBoolean("flash", false)
        preview = findViewById(R.id.preview)
        flashBtn = findViewById(R.id.flash)
        zoomBtn = findViewById(R.id.zoom)
        last = findViewById(R.id.last)
        count = findViewById(R.id.count)
        blink = findViewById(R.id.blink)
        flashBtn.setOnClickListener { flash = !flash; applyFlash() }
        zoomBtn.setOnClickListener { wide = !wide; applyZoom() }
        findViewById<View>(R.id.done).setOnClickListener { finish() }
        findViewById<View>(R.id.shutter).setOnClickListener { snap(it) }
        applyFlash()

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) start()
        else askCamera.launch(Manifest.permission.CAMERA)
    }

    override fun onStart() { super.onStart(); orientation.enable() }
    override fun onStop() { super.onStop(); orientation.disable() }

    private fun start() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val prev = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                    .build()
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, prev, capture)
                // Grand angle : possible si le téléphone donne aux applis un zoom inférieur à 1.
                zoomBtn.visibility = if (minZoom() < 0.99f) View.VISIBLE else View.GONE
                applyZoom()
            } catch (e: Exception) {
                toast("Impossible d'ouvrir l'appareil photo : ${e.message}")
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun minZoom() = camera?.cameraInfo?.zoomState?.value?.minZoomRatio ?: 1f

    private fun applyFlash() {
        capture?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        flashBtn.setIconResource(if (flash) R.drawable.ic_flash_on else R.drawable.ic_flash_off)
        flashBtn.text = if (flash) "Flash" else "Sans flash"
        getPreferences(MODE_PRIVATE).edit().putBoolean("flash", flash).apply()
    }

    private fun applyZoom() {
        val min = minZoom()
        camera?.cameraControl?.setZoomRatio(if (wide) min else 1f)
        zoomBtn.text = if (wide) "Grand angle" else "1×"
    }

    private fun snap(button: View) {
        val c = capture ?: return
        val f = Store.newPhoto(dir)
        button.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).withEndAction {
            button.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        }.start()
        blink.alpha = 0.8f
        blink.animate().alpha(0f).setDuration(180).start()
        c.takePicture(ImageCapture.OutputFileOptions.Builder(f).build(), ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(r: ImageCapture.OutputFileResults) {
                    taken++
                    count.text = taken.toString()
                    count.visibility = View.VISIBLE
                    last.visibility = View.VISIBLE
                    Thumbs.load(last, f, dp(54))
                }

                override fun onError(e: ImageCaptureException) {
                    f.delete()
                    toast("Photo NON enregistrée (espace plein ?) : ${e.message}")
                }
            })
    }
}
