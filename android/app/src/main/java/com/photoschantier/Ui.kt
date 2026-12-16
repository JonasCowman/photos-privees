package com.photoschantier

import android.app.Activity
import android.content.ClipData
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun plural(n: Int, w: String) = "$n $w" + if (n > 1) "s" else ""

fun notShared(n: Int) = "${plural(n, "photo")} pas encore ${if (n > 1) "partagées" else "partagée"}"

/** « Aujourd'hui 14:32 », « Hier 09:10 » ou « 12 déc. 2026 ». */
fun whenText(ms: Long): String {
    val hour = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(ms))
    return when {
        DateUtils.isToday(ms) -> "Aujourd'hui $hour"
        DateUtils.isToday(ms + DateUtils.DAY_IN_MILLIS) -> "Hier $hour"
        else -> SimpleDateFormat("d MMM yyyy", Locale.FRANCE).format(Date(ms))
    }
}

fun Activity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Activity.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

fun Activity.askName(title: String, initial: String, ok: (String) -> Unit) {
    val v = layoutInflater.inflate(R.layout.dialog_name, null)
    val box = v.findViewById<TextInputLayout>(R.id.box)
    val input = v.findViewById<TextInputEditText>(R.id.input)
    input.setText(initial)
    input.setSelection(initial.length)
    val d = MaterialAlertDialogBuilder(this).setTitle(title).setView(v)
        .setPositiveButton("OK", null)
        .setNegativeButton("Annuler", null)
        .create()
    d.setOnShowListener {
        input.requestFocus()
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val n = Store.cleanName(input.text.toString())
            if (n == null) box.error = "Entrez un nom" else { d.dismiss(); ok(n) }
        }
    }
    d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    d.show()
}

fun Activity.confirm(title: String, msg: String, ok: () -> Unit) {
    val d = MaterialAlertDialogBuilder(this).setTitle(title).setMessage(msg)
        .setPositiveButton("Supprimer") { _, _ -> ok() }
        .setNegativeButton("Annuler", null)
        .show()
    d.getButton(DialogInterface.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(this, R.color.danger))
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
    confirm("Supprimer le dossier ?", "« ${dir.name} » et ses ${plural(Store.photos(dir).size, "photo")} seront effacés du téléphone. C'est définitif : partagez-les avant si besoin.") {
        dir.deleteRecursively()
        Store.forget(this, dir)
        done()
    }
