package com.photoschantier

import android.app.Dialog
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import java.io.File

/** Un dossier de chantier : grille de photos, prise de vue, partage, suppression. */
class FolderActivity : AppCompatActivity() {
    private lateinit var dir: File
    private lateinit var grid: GridView
    private lateinit var toolbar: MaterialToolbar
    private var photos = listOf<File>()
    private var cell = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_folder)
        dir = File(intent.getStringExtra("dir")!!)
        toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }
        grid = findViewById(R.id.grid)
        grid.emptyView = findViewById(R.id.empty)
        grid.setOnItemClickListener { _, _, i, _ -> view(photos[i]) }
        cell = (resources.displayMetrics.widthPixels - dp(32 + 8)) / 3
        findViewById<View>(R.id.share).setOnClickListener { shareFolder(dir); refresh() }
        findViewById<View>(R.id.delete).setOnClickListener { deleteFolder(dir) { finish() } }
        findViewById<View>(R.id.shoot).setOnClickListener {
            startActivity(Intent(this, CameraActivity::class.java).putExtra("dir", dir.path))
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        if (!dir.isDirectory) return finish()
        photos = Store.photos(dir)
        toolbar.title = dir.name
        toolbar.subtitle = plural(photos.size, "photo") + (photos.firstOrNull()?.let { " · " + whenText(it.lastModified()) } ?: "")
        val t = Store.toExport(this, dir)
        findViewById<View>(R.id.warn).visibility = if (t > 0) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.warnText).text = "${notShared(t)}. Partagez-les (OneDrive, mail…) ou copiez le dossier sur le PC par câble USB."
        grid.adapter = Grid()
    }

    // --- Visionneuse plein écran ---
    private fun view(f: File) {
        val d = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.setContentView(R.layout.dialog_viewer)
        d.findViewById<ImageView>(R.id.big).setImageBitmap(Thumbs.decode(f, resources.displayMetrics.widthPixels))
        d.findViewById<TextView>(R.id.date).text = whenText(f.lastModified())
        d.findViewById<View>(R.id.close).setOnClickListener { d.dismiss() }
        d.findViewById<View>(R.id.delete).setOnClickListener {
            confirm("Supprimer la photo ?", "Elle sera effacée définitivement du téléphone.") { f.delete(); d.dismiss(); refresh() }
        }
        d.show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, RENAME, 0, "Renommer le dossier").setIcon(R.drawable.ic_edit)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != RENAME) return super.onOptionsItemSelected(item)
        askName("Renommer le dossier", dir.name) { n ->
            if (n == dir.name) return@askName
            val d = Store.rename(this, dir, n) ?: return@askName toast("Un dossier porte déjà ce nom.")
            dir = d
            intent.putExtra("dir", d.path) // si l'écran est recréé (rotation)
            refresh()
        }
        return true
    }

    private inner class Grid : BaseAdapter() {
        override fun getCount() = photos.size
        override fun getItem(i: Int) = photos[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, convert: View?, parent: ViewGroup): View {
            val v = convert ?: layoutInflater.inflate(R.layout.item_photo, parent, false).apply {
                layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cell)
            }
            val f = photos[i]
            Thumbs.load(v.findViewById(R.id.img), f, cell)
            v.findViewById<TextView>(R.id.time).text = whenText(f.lastModified())
            v.contentDescription = "Photo du " + whenText(f.lastModified())
            return v
        }
    }

    private companion object {
        const val RENAME = 1
    }
}
