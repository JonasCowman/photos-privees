package com.photoschantier

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.OrientationEventListener
import android.view.Surface
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File

/** Appareil photo intégré : chaque photo va directement dans le dossier, sans étape de validation. */
class CameraActivity : ComponentActivity() {
    private lateinit var dir: File
    private lateinit var preview: PreviewView
    private lateinit var count: TextView
    private lateinit var flashBtn: Button
    private lateinit var zoomBtn: Button
    private lateinit var blink: View
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var flash = false
    private var wide = false
    private var taken = 0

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
        dir = File(intent.getStringExtra("dir")!!)
        flash = getPreferences(MODE_PRIVATE).getBoolean("flash", false)

        preview = PreviewView(this)
        blink = View(this).apply { setBackgroundColor(Color.WHITE); alpha = 0f }
        fun bar() = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x88000000.toInt())
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        fun textButton(label: String, act: () -> Unit) = Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            background = null
            setOnClickListener { act() }
        }
        flashBtn = textButton("") { flash = !flash; applyFlash() }
        zoomBtn = textButton("") { wide = !wide; applyZoom() }.apply { visibility = View.GONE }
        count = TextView(this).apply { setTextColor(Color.WHITE); gravity = Gravity.END }
        val shutter = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE); setStroke(dp(5), Color.GRAY) }
            contentDescription = "Prendre la photo"
            setOnClickListener { snap() }
        }

        val top = bar().apply {
            addView(flashBtn)
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(zoomBtn)
        }
        val bottom = bar().apply {
            addView(textButton("Terminé") { finish() }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(shutter, LinearLayout.LayoutParams(dp(72), dp(72)))
            addView(count, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(preview, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(blink, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(top, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
            addView(bottom, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        })
        applyFlash()

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) start()
        else askCamera.launch(Manifest.permission.CAMERA)
    }

    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) start() else { toast("Autorisez l'appareil photo pour prendre des photos."); finish() }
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
                val min = camera?.cameraInfo?.zoomState?.value?.minZoomRatio ?: 1f
                zoomBtn.visibility = if (min < 0.99f) View.VISIBLE else View.GONE
                applyZoom()
            } catch (e: Exception) {
                toast("Impossible d'ouvrir l'appareil photo : ${e.message}")
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun applyFlash() {
        capture?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        flashBtn.text = if (flash) "⚡ Flash : oui" else "⚡ Flash : non"
        getPreferences(MODE_PRIVATE).edit().putBoolean("flash", flash).apply()
    }

    private fun applyZoom() {
        val min = camera?.cameraInfo?.zoomState?.value?.minZoomRatio ?: 1f
        camera?.cameraControl?.setZoomRatio(if (wide) min else 1f)
        zoomBtn.text = if (wide) "Grand angle" else "Normal (1x)"
    }

    private fun snap() {
        val c = capture ?: return
        val f = Store.newPhoto(dir)
        blink.alpha = 1f
        blink.animate().alpha(0f).setDuration(150).start()
        c.takePicture(ImageCapture.OutputFileOptions.Builder(f).build(), ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(r: ImageCapture.OutputFileResults) {
                    taken++
                    count.text = plural(taken, "photo")
                }

                override fun onError(e: ImageCaptureException) {
                    f.delete()
                    Toast.makeText(this@CameraActivity, "Photo NON enregistrée (espace plein ?) : ${e.message}", Toast.LENGTH_LONG).show()
                }
            })
    }
}
