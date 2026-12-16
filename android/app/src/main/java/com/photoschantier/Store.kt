package com.photoschantier

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Les photos sont de simples fichiers JPEG dans Android/data/com.photoschantier/files/Photos Chantier/<dossier>/ :
// jamais dans la galerie ni Google Photos, visibles depuis le PC par câble USB.
object Store {
    fun root(c: Context): File {
        val r = File(c.getExternalFilesDir(null) ?: c.filesDir, "Photos Chantier")
        r.mkdirs()
        File(r, ".nomedia").createNewFile() // la galerie ignore déjà Android/data : sécurité en plus
        return r
    }

    fun folders(c: Context): List<File> =
        root(c).listFiles { f -> f.isDirectory }.orEmpty().sortedByDescending { lastActivity(it) }

    // length > 0 : un fichier vide reste si l'appareil photo a été fermé sans prendre de photo
    fun photos(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") && f.length() > 0 }.orEmpty()
            .sortedByDescending { it.name }

    private fun lastActivity(dir: File) = photos(dir).firstOrNull()?.lastModified() ?: dir.lastModified()

    /** Nom de dossier utilisable, ou null s'il est vide. */
    fun cleanName(s: String): String? =
        s.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('.', ' ').ifEmpty { null }

    fun newPhoto(dir: File) =
        File(dir, SimpleDateFormat("yyyy-MM-dd_HH-mm-ss_SSS", Locale.FRANCE).format(Date()) + ".jpg")

    // Rappel d'export : on retient l'heure du dernier partage de chaque dossier.
    private fun prefs(c: Context) = c.getSharedPreferences("export", Context.MODE_PRIVATE)

    fun toExport(c: Context, dir: File): Int {
        val t = prefs(c).getLong(dir.name, 0)
        return photos(dir).count { it.lastModified() > t }
    }

    fun markExported(c: Context, dir: File) = prefs(c).edit().putLong(dir.name, System.currentTimeMillis()).apply()

    fun forget(c: Context, dir: File) = prefs(c).edit().remove(dir.name).apply()

    /** Renomme le dossier ; null si le nom est déjà pris. */
    fun rename(c: Context, dir: File, name: String): File? {
        val dest = File(dir.parentFile, name)
        if (dest.exists() || !dir.renameTo(dest)) return null
        val p = prefs(c)
        p.edit().putLong(name, p.getLong(dir.name, 0)).remove(dir.name).apply()
        return dest
    }
}
