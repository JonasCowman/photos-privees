package com.photoschantier

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.io.File

/** Liste des dossiers de chantier, avec recherche, partage et suppression. */
class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var warn: TextView
    private lateinit var search: EditText
    private lateinit var empty: TextView
    private var all = listOf<File>()
    private var shown = listOf<File>()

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
        search = EditText(this).apply {
            hint = "Rechercher un dossier…"
            isSingleLine = true
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filter()
            })
        }
        warn = warnBox()
        empty = TextView(this).apply { setPadding(0, dp(16), 0, 0) }
        list = ListView(this).apply { emptyView = empty }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), 0)
            addView(add)
            addView(search)
            addView(warn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(empty)
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        all = Store.folders(this)
        val total = all.sumOf { Store.toExport(this, it) }
        warn.visibility = if (total > 0) View.VISIBLE else View.GONE
        warn.text = notExported(total) + "Seul ce téléphone en garde une copie : touchez le bouton Partager du dossier."
        filter()
    }

    private fun filter() {
        val q = search.text.toString().trim()
        shown = all.filter { it.name.contains(q, ignoreCase = true) }
        empty.text = if (all.isEmpty()) "Aucun dossier. Créez-en un pour commencer." else "Aucun dossier ne correspond."
        list.adapter = Rows()
    }

    private fun open(d: File) = startActivity(Intent(this, FolderActivity::class.java).putExtra("dir", d.path))

    private inner class Rows : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, convert: View?, parent: ViewGroup): View {
            val d = shown[i]
            val t = Store.toExport(this@MainActivity, d)
            val label = TextView(this@MainActivity).apply {
                text = d.name + "\n" + plural(Store.photos(d).size, "photo") + if (t > 0) "  ·  ⚠️ $t à partager" else ""
                textSize = 16f
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { open(d) }
            }
            fun icon(res: Int, desc: String, act: () -> Unit) = ImageButton(this@MainActivity).apply {
                setImageResource(res)
                contentDescription = desc
                background = null
                isFocusable = false
                setOnClickListener { act() }
            }
            return LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(label, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(icon(android.R.drawable.ic_menu_share, "Partager ${d.name}") { shareFolder(d) })
                addView(icon(android.R.drawable.ic_menu_delete, "Supprimer ${d.name}") { deleteFolder(d) { refresh() } })
            }
        }
    }
}
