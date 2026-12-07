package fr.standstock.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import androidx.core.database.sqlite.transaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Sauvegarde complète dans un .zip :
 *   standstock.json  → toutes les tables
 *   images/xxx.jpg   → photos des articles
 */
object BackupManager {

    private const val JSON_ENTRY = "standstock.json"
    private const val FORMAT = 1

    data class Summary(val products: Int, val sales: Int, val images: Int)

    fun export(context: Context, repo: Repository, target: Uri): Summary {
        val db = repo.db
        val root = JSONObject().put("format", FORMAT).put("app", "StandStock")
            .put("exportedAt", System.currentTimeMillis()).put("dbVersion", DbHelper.VERSION)
        val tables = JSONObject()
        DbHelper.TABLES.forEach { t ->
            tables.put(t, db.rawQuery("SELECT * FROM $t", null).use { dumpCursor(it) })
        }
        root.put("tables", tables)

        val images = ImageStore.dir(context).listFiles()?.filter { it.isFile } ?: emptyList()
        val out = context.contentResolver.openOutputStream(target, "wt")
            ?: error("Impossible d'écrire le fichier de sauvegarde")
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_ENTRY))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            images.forEach { f ->
                zip.putNextEntry(ZipEntry("images/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return Summary(
            products = tables.getJSONArray("products").length(),
            sales = tables.getJSONArray("sales").length(),
            images = images.size,
        )
    }

    /** Remplace TOUTES les données actuelles par celles de la sauvegarde. */
    fun restore(context: Context, repo: Repository, source: Uri): Summary {
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var json: String? = null

        context.contentResolver.openInputStream(source)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        entry.isDirectory -> Unit
                        name == JSON_ENTRY -> json = zip.readBytes().toString(Charsets.UTF_8)
                        name.startsWith("images/") -> {
                            val fileName = name.removePrefix("images/")
                            // protection "zip slip" : uniquement des noms de fichiers simples
                            if (fileName.matches(Regex("[A-Za-z0-9._-]{1,128}")) && !fileName.startsWith(".")) {
                                File(staging, fileName).outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        } ?: error("Impossible de lire le fichier")

        val root = JSONObject(json ?: error("Ce fichier n'est pas une sauvegarde StandStock"))
        if (root.optString("app") != "StandStock") error("Ce fichier n'est pas une sauvegarde StandStock")
        val tables = root.getJSONObject("tables")

        repo.db.transaction {
            DbHelper.TABLES.reversed().forEach { delete(it, null, null) }
            execSQL("DELETE FROM sqlite_sequence")
            DbHelper.TABLES.forEach { t ->
                val rows = tables.optJSONArray(t) ?: JSONArray()
                for (i in 0 until rows.length()) {
                    insertOrThrow(t, null, toValues(rows.getJSONObject(i)))
                }
            }
        }

        // Remplacement des images seulement une fois la base restaurée avec succès
        val imgDir = ImageStore.dir(context)
        imgDir.listFiles()?.forEach { it.delete() }
        val restored = staging.listFiles()?.onEach { it.copyTo(File(imgDir, it.name), overwrite = true) }?.size ?: 0
        staging.deleteRecursively()
        ImageStore.clearCache()
        repo.notifyChanged()

        return Summary(
            products = tables.optJSONArray("products")?.length() ?: 0,
            sales = tables.optJSONArray("sales")?.length() ?: 0,
            images = restored,
        )
    }

    private fun dumpCursor(c: Cursor): JSONArray {
        val arr = JSONArray()
        while (c.moveToNext()) {
            val o = JSONObject()
            for (i in 0 until c.columnCount) {
                val col = c.getColumnName(i)
                when (c.getType(i)) {
                    Cursor.FIELD_TYPE_NULL -> o.put(col, JSONObject.NULL)
                    Cursor.FIELD_TYPE_INTEGER -> o.put(col, c.getLong(i))
                    Cursor.FIELD_TYPE_FLOAT -> o.put(col, c.getDouble(i))
                    else -> o.put(col, c.getString(i))
                }
            }
            arr.put(o)
        }
        return arr
    }

    private fun toValues(o: JSONObject): ContentValues = ContentValues().apply {
        o.keys().forEach { k ->
            when (val v = o.get(k)) {
                JSONObject.NULL -> putNull(k)
                is Int -> put(k, v.toLong())
                is Long -> put(k, v)
                is Double -> put(k, v)
                is Boolean -> put(k, if (v) 1 else 0)
                else -> put(k, v.toString())
            }
        }
    }
}
