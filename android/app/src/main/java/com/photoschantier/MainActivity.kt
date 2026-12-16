package com.photoschantier

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.io.File

/** Liste des dossiers de chantier. */
class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var warn: TextView
    private var folders = listOf<File>()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val add = Button(this).apply {
            text = "+ Nouveau dossier"
            setOnClickListener {
                askName("Nom du dossier", "") { name ->
                    val d = File(Store.root(this@MainActivity), name)
                    when {
                        d.exists() -> toast("Un dossier porte déjà ce nom.")
                        d.mkdirs() -> open(d)
                        else -> toast("Impossible de créer le dossier.")
                    }
                }
            }
        }
        warn = warnBox()
        val empty = TextView(this).apply {
            text = "Aucun dossier. Créez-en un pour commencer."
            setPadding(0, dp(16), 0, 0)
        }
        list = ListView(this).apply {
            setOnItemClickListener { _, _, i, _ -> open(folders[i]) }
            emptyView = empty
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), 0)
            addView(add)
            addView(warn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
            addView(empty)
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        folders = Store.folders(this)
        var total = 0
        val rows = folders.map { d ->
            val t = Store.toExport(this, d)
            total += t
            d.name + "\n" + plural(Store.photos(d).size, "photo") + if (t > 0) "  ·  ⚠️ $t à exporter" else ""
        }
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        warn.visibility = if (total > 0) View.VISIBLE else View.GONE
        warn.text = notExported(total) + "Seul ce téléphone en garde une copie : ouvrez le dossier et touchez « Exporter »."
    }

    private fun open(d: File) = startActivity(Intent(this, FolderActivity::class.java).putExtra("dir", d.path))
}
