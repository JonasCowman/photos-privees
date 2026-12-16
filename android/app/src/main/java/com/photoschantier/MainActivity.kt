package com.photoschantier

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.imageview.ShapeableImageView
import java.io.File

/** Accueil : dossiers de chantier, recherche, partage et suppression. */
class MainActivity : AppCompatActivity() {
    private lateinit var list: ListView
    private lateinit var search: TextView
    private lateinit var warn: View
    private var all = listOf<File>()
    private var shown = listOf<File>()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_main)
        list = findViewById(R.id.list)
        list.emptyView = findViewById(R.id.empty)
        warn = findViewById(R.id.warn)
        search = findViewById(R.id.search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = filter()
        })
        findViewById<View>(R.id.add).setOnClickListener {
            askName("Nouveau dossier", "") { name ->
                val d = File(Store.root(this), name)
                when {
                    d.exists() -> toast("Un dossier porte déjà ce nom.")
                    d.mkdirs() -> open(d)
                    else -> toast("Impossible de créer le dossier.")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        all = Store.folders(this)
        val total = all.sumOf { Store.toExport(this, it) }
        warn.visibility = if (total > 0) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.warnText).text =
            "${notShared(total)}. Seul ce téléphone en garde une copie : touchez Partager sur le dossier."
        filter()
    }

    private fun filter() {
        val q = search.text.toString().trim()
        shown = all.filter { it.name.contains(q, ignoreCase = true) }
        findViewById<TextView>(R.id.count).text = if (all.isEmpty()) "" else "Dossiers (${shown.size})"
        findViewById<TextView>(R.id.emptyTitle).text = if (all.isEmpty()) "Aucun dossier" else "Aucun résultat"
        findViewById<TextView>(R.id.emptyBody).text =
            if (all.isEmpty()) "Créez un dossier par chantier pour y ranger vos photos." else "Aucun dossier ne contient « $q »."
        list.adapter = Rows()
    }

    private fun open(d: File) = startActivity(Intent(this, FolderActivity::class.java).putExtra("dir", d.path))

    private inner class Rows : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, convert: View?, parent: ViewGroup): View {
            val v = convert ?: layoutInflater.inflate(R.layout.item_folder, parent, false)
            val d = shown[i]
            val photos = Store.photos(d)
            val todo = Store.toExport(this@MainActivity, d)
            v.findViewById<TextView>(R.id.name).text = d.name
            v.findViewById<TextView>(R.id.meta).text = plural(photos.size, "photo") +
                (photos.firstOrNull()?.let { " · " + whenText(it.lastModified()) } ?: "")
            v.findViewById<TextView>(R.id.badge).apply {
                visibility = if (todo > 0) View.VISIBLE else View.GONE
                text = "$todo à partager"
            }
            val cover = v.findViewById<ShapeableImageView>(R.id.cover)
            val last = photos.firstOrNull()
            if (last != null) {
                cover.scaleType = ImageView.ScaleType.CENTER_CROP
                cover.imageTintList = null
                Thumbs.load(cover, last, dp(72))
            } else {
                cover.tag = null
                cover.scaleType = ImageView.ScaleType.CENTER
                cover.setImageResource(R.drawable.ic_folder)
                cover.imageTintList = ContextCompat.getColorStateList(this@MainActivity, R.color.slate)
            }
            v.findViewById<View>(R.id.card).setOnClickListener { open(d) }
            v.findViewById<View>(R.id.share).apply {
                contentDescription = "Partager ${d.name}"
                setOnClickListener { shareFolder(d) }
            }
            v.findViewById<View>(R.id.delete).apply {
                contentDescription = "Supprimer ${d.name}"
                setOnClickListener { deleteFolder(d) { refresh() } }
            }
            return v
        }
    }
}
