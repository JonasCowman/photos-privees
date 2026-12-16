package com.photoschantier

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

fun plural(n: Int, w: String) = "$n $w" + if (n > 1) "s" else ""

fun notExported(n: Int) = "⚠️ ${plural(n, "photo")} pas encore ${if (n > 1) "partagées" else "partagée"}. "

fun Activity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Activity.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

fun Activity.warnBox() = TextView(this).apply {
    setBackgroundColor(0xFFFEF3C7.toInt())
    setTextColor(0xFF78350F.toInt())
    setPadding(dp(14), dp(10), dp(14), dp(10))
    visibility = View.GONE
}

fun Activity.askName(title: String, initial: String, ok: (String) -> Unit) {
    val input = EditText(this).apply { setText(initial); setSelection(text.length); isSingleLine = true }
    val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
    AlertDialog.Builder(this).setTitle(title).setView(box)
        .setPositiveButton("OK") { _, _ -> Store.cleanName(input.text.toString())?.let(ok) }
        .setNegativeButton("Annuler", null)
        .show()
}

fun Activity.confirm(msg: String, ok: () -> Unit) {
    AlertDialog.Builder(this).setMessage(msg)
        .setPositiveButton("Supprimer") { _, _ -> ok() }
        .setNegativeButton("Annuler", null)
        .show()
}

/** Partage toutes les photos du dossier (OneDrive, mail, Teams…). */
fun Activity.shareFolder(dir: File) {
    val photos = Store.photos(dir)
    if (photos.isEmpty()) return toast("Dossier vide.")
    val uris = ArrayList<Uri>(photos.map { FileProvider.getUriForFile(this, "$packageName.files", it) })
    val i = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    startActivity(Intent.createChooser(i, "Partager ${plural(photos.size, "photo")}"))
    // shortcut: Android ne dit pas si le partage est allé au bout ; les photos restent ici jusqu'à suppression
    Store.markExported(this, dir)
}

fun Activity.deleteFolder(dir: File, done: () -> Unit) =
    confirm("Supprimer le dossier « ${dir.name} » et ses ${plural(Store.photos(dir).size, "photo")} ?\nC'est définitif : partagez-les avant si besoin.") {
        dir.deleteRecursively()
        Store.forget(this, dir)
        done()
    }
