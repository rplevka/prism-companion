package cz.plevka.photoprismcompanion.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.IOException

class SafMediaScanner(
    private val context: Context,
    private val treeUri: Uri
) : MediaScanner {

    override fun scan(): List<SourceFile> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val files = mutableListOf<SourceFile>()
        walk(root, "", files)
        return files
    }

    private fun walk(dir: DocumentFile, relative: String, out: MutableList<SourceFile>) {
        for (child in dir.listFiles()) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val childPath = if (relative.isEmpty()) name else "$relative/$name"
            if (child.isDirectory) {
                walk(child, childPath, out)
            } else {
                val extension = name.substringAfterLast('.', "").lowercase()
                if (extension !in MEDIA_EXTENSIONS) continue
                out += SourceFile(
                    path = child.uri.toString(),
                    relativePath = childPath,
                    size = child.length(),
                    mtime = child.lastModified(),
                    mime = child.type ?: "application/octet-stream",
                    open = {
                        context.contentResolver.openInputStream(child.uri)
                            ?: throw IOException("Cannot open $childPath")
                    }
                )
            }
        }
    }

    private companion object {
        val MEDIA_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif",
            "tif", "tiff", "dng", "cr2", "cr3", "nef", "arw", "raf",
            "orf", "rw2", "mp4", "mov", "avi", "mkv", "wmv", "m4v", "3gp"
        )
    }
}
