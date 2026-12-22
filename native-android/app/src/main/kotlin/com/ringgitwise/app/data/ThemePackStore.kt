package com.ringgitwise.app.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.ringgitwise.app.ui.theme.ThemePack
import com.ringgitwise.app.ui.theme.ThemePacks
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** What came in from a theme pack folder. */
data class ImportedPack(val name: String, val pictures: Int, val characters: Int)

/**
 * Theme pack pictures are copied into the app when a folder is chosen, so the folder can be moved
 * or deleted afterwards. A pack.json from the folder is kept beside them.
 */
object ThemePackStore {
    private const val MAX_PACK_FILE = 64 * 1024
    private const val MAX_PICTURE = 40L * 1024 * 1024
    private const val MAX_FILES = 300
    /** Big enough to stay sharp on a card or as a dimmed background. */
    const val PICTURE_SIZE = 1200

    private fun folder(context: Context) = File(context.filesDir, "theme_pack")

    fun picture(context: Context, id: String) = File(folder(context), "$id.webp")

    /** The pack from the last folder that had a pack.json, or the one the app comes with. */
    fun load(context: Context): ThemePack {
        val file = File(folder(context), ThemePacks.PACK_FILE)
        return if (file.exists()) runCatching { ThemePacks.parse(file.readText()) }.getOrNull() ?: ThemePacks.WUTHERING_WAVES
        else ThemePacks.WUTHERING_WAVES
    }

    /** Ids of the characters that have a picture. */
    fun pictures(context: Context, pack: ThemePack): Set<String> =
        pack.characters.map { it.id }.filter { picture(context, it).exists() }.toSet()

    fun clear(context: Context) {
        folder(context).deleteRecursively()
    }

    /**
     * Copies the pictures from a folder the user picked. Pictures are matched to characters by
     * pack.json if the folder has one, or by their file names (jinhsi.png, Changli.jpg). Replaces
     * the pictures from any earlier folder only once this one has worked.
     */
    fun import(context: Context, tree: Uri, open: (Uri) -> Bitmap?): ImportedPack {
        val resolver = context.contentResolver
        val listing = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val files = mutableListOf<Pair<String, Uri>>()
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        resolver.query(listing, columns, null, null, null)?.use { row ->
            while (row.moveToNext() && files.size < MAX_FILES) {
                val name = row.getString(1) ?: continue
                if (row.getString(2) == Document.MIME_TYPE_DIR) continue
                if (!row.isNull(3) && row.getLong(3) > MAX_PICTURE) continue
                files += name to DocumentsContract.buildDocumentUriUsingTree(tree, row.getString(0))
            }
        } ?: throw IllegalStateException("Couldn't open that folder")

        val packFile = files.find { it.first.equals(ThemePacks.PACK_FILE, ignoreCase = true) }
        val pack = packFile?.let { ThemePacks.parse(readSmall(context, it.second)) } ?: ThemePacks.WUTHERING_WAVES
        val found = files.mapNotNull { (name, uri) -> ThemePacks.characterForFile(pack, name)?.let { it to uri } }.distinctBy { it.first.id }
        if (found.isEmpty()) throw IllegalStateException(
            if (packFile != null) "None of the pictures named in pack.json are in that folder"
            else "No pictures named after the characters. Name them like ${pack.characters.first().id}.png"
        )

        val fresh = File(context.filesDir, "theme_pack_new").apply { deleteRecursively(); mkdirs() }
        var saved = 0
        for ((character, uri) in found) {
            val bitmap = open(uri) ?: continue
            FileOutputStream(File(fresh, "${character.id}.webp")).use { out -> bitmap.compress(webp(), 90, out) }
            bitmap.recycle()
            saved++
        }
        if (saved == 0) {
            fresh.deleteRecursively()
            throw IllegalStateException("Couldn't open any of the pictures")
        }
        if (packFile != null) File(fresh, ThemePacks.PACK_FILE).writeText(ThemePacks.write(pack))
        clear(context)
        if (!fresh.renameTo(folder(context))) {
            fresh.deleteRecursively()
            throw IllegalStateException("Couldn't save the pictures")
        }
        return ImportedPack(pack.name, saved, pack.characters.size)
    }

    private fun readSmall(context: Context, uri: Uri): String {
        val bytes = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                bytes.write(buffer, 0, n)
                if (bytes.size() > MAX_PACK_FILE) throw IllegalStateException("pack.json is too big")
            }
        } ?: throw IllegalStateException("Couldn't open pack.json")
        return bytes.toString(Charsets.UTF_8.name())
    }

    @Suppress("DEPRECATION")
    private fun webp() = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
}
