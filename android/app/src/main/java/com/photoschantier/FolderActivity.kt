package com.photoschantier

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors

/** Un dossier de chantier : prise de vue, vignettes, export, suppression. */
class FolderActivity : Activity() {
    private lateinit var dir: File
    private lateinit var grid: GridView
    private lateinit var info: TextView
    private lateinit var warn: TextView
    private var photos = listOf<File>()
    private var pending: File? = null // photo en cours chez l'appareil photo
    private var cell = 0
    private val auth get() = "$packageName.files"
    private val pool = Executors.newFixedThreadPool(2)
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        dir = File(intent.getStringExtra("dir")!!)
        pending = state?.getString("pending")?.let(::File)
        title = dir.name
        cell = (resources.displayMetrics.widthPixels - dp(30)) / 3

        val shoot = Button(this).apply { text = "📷  Photos"; setOnClickListener { shoot() } }
        val share = Button(this).apply { text = "Exporter"; setOnClickListener { share() } }
        info = TextView(this).apply { setPadding(0, dp(8), 0, dp(8)) }
        warn = warnBox()
        grid = GridView(this).apply {
            numColumns = 3
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            horizontalSpacing = dp(3)
            verticalSpacing = dp(3)
            setOnItemClickListener { _, _, i, _ -> view(photos[i]) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), 0)
            addView(LinearLayout(context).apply {
                addView(shoot, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(share, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            })
            addView(info)
            addView(warn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
            addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        pending?.let { out.putString("pending", it.path) }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        pool.shutdownNow()
    }

    private fun refresh() {
        if (!dir.isDirectory) return finish()
        photos = Store.photos(dir)
        info.text = plural(photos.size, "photo") + if (photos.isEmpty()) " : touchez « Photos » pour en prendre." else ""
        val t = Store.toExport(this, dir)
        warn.visibility = if (t > 0) View.VISIBLE else View.GONE
        warn.text = notExported(t) + "Touchez « Exporter » (OneDrive, mail…) ou copiez le dossier sur le PC par câble USB."
        grid.adapter = Thumbs()
    }

    // --- Prise de vue : l'appli Appareil photo du téléphone écrit directement dans notre dossier ---
    private fun shoot() {
        val f = Store.newPhoto(dir)
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, FileProvider.getUriForFile(this, auth, f))
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            pending = f
            startActivityForResult(i, SHOOT)
        } catch (e: ActivityNotFoundException) {
            pending = null
            toast("Aucune appli Appareil photo trouvée.")
        }
    }

    @Deprecated("API Activity simple, sans AndroidX")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req != SHOOT) return
        val f = pending
        pending = null
        if (res == RESULT_OK && f != null && f.length() > 0) return shoot() // en série jusqu'à « Retour »
        if (f != null && f.length() == 0L) f.delete() // jamais une photo prise : seulement le fichier vide
    }

    // --- Export : partage vers OneDrive, mail, Teams… ---
    private fun share() {
        if (photos.isEmpty()) return toast("Dossier vide.")
        val uris = ArrayList<Uri>(photos.map { FileProvider.getUriForFile(this, auth, it) })
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        startActivity(Intent.createChooser(i, "Exporter ${plural(photos.size, "photo")}"))
        // shortcut: Android ne dit pas si le partage est allé au bout ; les photos restent ici jusqu'à suppression
        Store.markExported(this, dir)
    }

    // --- Visionneuse ---
    private fun view(f: File) {
        val iv = ImageView(this).apply { adjustViewBounds = true; setImageBitmap(decode(f, resources.displayMetrics.widthPixels)) }
        AlertDialog.Builder(this).setView(iv)
            .setPositiveButton("Fermer", null)
            .setNegativeButton("Supprimer") { _, _ ->
                confirm("Supprimer définitivement cette photo ?") { f.delete(); cache.remove(f.path); refresh() }
            }
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, RENAME, 0, "Renommer le dossier")
        menu.add(0, DELETE, 0, "Supprimer le dossier")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            RENAME -> askName("Nouveau nom du dossier", dir.name) { n ->
                if (n == dir.name) return@askName
                val d = Store.rename(this, dir, n) ?: return@askName toast("Un dossier porte déjà ce nom.")
                dir = d
                intent.putExtra("dir", d.path) // si l'écran est recréé (rotation)
                title = d.name
                cache.evictAll()
                refresh()
            }
            DELETE -> confirm("Supprimer le dossier « ${dir.name} » et ses ${plural(photos.size, "photo")} ?\nC'est définitif : exportez-les avant si besoin.") {
                dir.deleteRecursively()
                Store.forget(this, dir)
                finish()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    // ImageDecoder applique l'orientation EXIF : les photos prises en portrait s'affichent droites.
    private fun decode(f: File, size: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            d.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / size))
        }
    } catch (e: Exception) {
        null
    }

    private inner class Thumbs : BaseAdapter() {
        override fun getCount() = photos.size
        override fun getItem(i: Int) = photos[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, convert: View?, parent: ViewGroup): View {
            val iv = convert as? ImageView ?: ImageView(this@FolderActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = AbsListView.LayoutParams(MATCH_PARENT, cell)
                setBackgroundColor(0xFFEDE6DC.toInt())
            }
            val f = photos[i]
            iv.tag = f.path
            val b = cache.get(f.path)
            iv.setImageBitmap(b)
            if (b == null) pool.execute {
                val bm = decode(f, cell) ?: return@execute
                cache.put(f.path, bm)
                runOnUiThread { if (iv.tag == f.path) iv.setImageBitmap(bm) }
            }
            return iv
        }
    }

    private companion object {
        const val SHOOT = 1
        const val RENAME = 1
        const val DELETE = 2
    }
}
