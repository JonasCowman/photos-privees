package com.photoschantier

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

fun plural(n: Int, w: String) = "$n $w" + if (n > 1) "s" else ""

fun notExported(n: Int) = "⚠️ ${plural(n, "photo")} pas encore ${if (n > 1) "exportées" else "exportée"}. "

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
