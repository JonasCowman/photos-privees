package com.photoschantier

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Bundle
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
import java.io.File
import java.util.concurrent.Executors

/** Un dossier de chantier : prise de vue, vignettes, partage, suppression. */
class FolderActivity : Activity() {
    private lateinit var dir: File
    private lateinit var grid: GridView
    private lateinit var info: TextView
    private lateinit var warn: TextView
    private var photos = listOf<File>()
    private var cell = 0
    private val pool = Executors.newFixedThreadPool(2)
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        dir = File(intent.getStringExtra("dir")!!)
        title = dir.name
        cell = (resources.displayMetrics.widthPixels - dp(30)) / 3

        fun button(label: String, act: () -> Unit) = Button(this).apply { text = label; setOnClickListener { act() } }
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
                val w = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
                addView(button("📷 Photos") {
                    startActivity(Intent(this@FolderActivity, CameraActivity::class.java).putExtra("dir", dir.path))
                }, w)
                addView(button("Partager") { shareFolder(dir); refresh() }, LinearLayout.LayoutParams(w))
                addView(button("Supprimer") { deleteFolder(dir) { finish() } }, LinearLayout.LayoutParams(w))
            })
            addView(info)
            addView(warn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
            addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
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
        warn.text = notExported(t) + "Touchez « Partager » (OneDrive, mail…) ou copiez le dossier sur le PC par câble USB."
        grid.adapter = Thumbs()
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
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != RENAME) return super.onOptionsItemSelected(item)
        askName("Nouveau nom du dossier", dir.name) { n ->
            if (n == dir.name) return@askName
            val d = Store.rename(this, dir, n) ?: return@askName toast("Un dossier porte déjà ce nom.")
            dir = d
            intent.putExtra("dir", d.path) // si l'écran est recréé (rotation)
            title = d.name
            cache.evictAll()
            refresh()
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
        const val RENAME = 1
    }
}
