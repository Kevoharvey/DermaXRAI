package com.codenytra.amme.dermaxrai.core.data.local

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Keeps the large files of the chat in the app's own folder.
 *
 * Gemma (2.5 GB) is too large for the app itself, and the app has no internet permission. The user
 * downloads it once with the browser and then picks the file, which is copied here.
 */
object ModelFiles {
    /** Where the user downloads Gemma; opened in the browser. */
    const val GEMMA_PAGE =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"

    private const val GEMMA_FILE = "gemma-4-E2B-it.litertlm"

    /** Every LiteRT-LM model file starts with these letters. */
    private const val FILE_START = "LITERTLM"

    enum class ImportProblem { NOT_A_MODEL, NO_SPACE, CANNOT_READ }
    class ImportException(val problem: ImportProblem) : Exception(problem.name)

    /** Files here are not copied to Android's cloud backup. */
    private fun folder(context: Context): File = context.noBackupFilesDir

    fun gemma(context: Context) = File(folder(context), GEMMA_FILE)

    fun hasGemma(context: Context) = gemma(context).exists()

    /** Copies the file the user picked into the app; [onProgress] gets a number from 0 to 1. */
    suspend fun importGemma(context: Context, uri: Uri, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        // The unfinished copy has another name, so a stopped copy is never used as a model
        val unfinished = File(folder(context), "$GEMMA_FILE.part")
        try {
            val size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1
            if (size > folder(context).usableSpace) throw ImportException(ImportProblem.NO_SPACE)
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the file")

            input.use {
                // Check the first letters before copying gigabytes
                val start = ByteArray(FILE_START.length)
                var read = 0
                while (read < start.size) {
                    val count = input.read(start, read, start.size - read)
                    if (count < 0) break
                    read += count
                }
                if (String(start, Charsets.US_ASCII) != FILE_START) throw ImportException(ImportProblem.NOT_A_MODEL)

                unfinished.outputStream().use { output ->
                    output.write(start)
                    var copied = start.size.toLong()
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        copied += count
                        if (size > 0) onProgress(copied.toFloat() / size)
                    }
                    if (size > 0 && copied != size) throw IOException("The file ended too early")
                }
            }
            if (!unfinished.renameTo(gemma(context))) throw IOException("Cannot rename the file")
        } catch (e: IOException) {
            throw ImportException(ImportProblem.CANNOT_READ)
        } catch (e: SecurityException) {
            throw ImportException(ImportProblem.CANNOT_READ)
        } finally {
            unfinished.delete()
        }
    }

    /**
     * Copies a file that is packed inside the app to a normal file, because SQLite and LiteRT-LM need one.
     * It is copied again after an app update, when the packed file may have changed.
     */
    fun unpack(context: Context, assetName: String): File {
        val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val target = File(folder(context), assetName)
        if (target.exists() && target.lastModified() >= updated) return target

        val unfinished = File(folder(context), "$assetName.part")
        context.assets.open(assetName).use { input -> unfinished.outputStream().use { input.copyTo(it) } }
        if (!unfinished.renameTo(target)) throw IOException("Cannot unpack $assetName")
        return target
    }
}
