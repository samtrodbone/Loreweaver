package com.example.data.document

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.SourceType
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PDF_BYTES = 18 * 1024 * 1024 // Stay safely below 20MB inline payload cap
private const val MAX_TEXT_CHARS = 100_000

sealed interface DocumentPayload {
    val displayName: String
    val sourceType: SourceType
    val excerpt: String

    data class PdfBytes(
        override val displayName: String,
        val bytes: ByteArray,
        override val sourceType: SourceType = SourceType.PDF,
        override val excerpt: String
    ) : DocumentPayload {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PdfBytes) return false
            return displayName == other.displayName && bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int {
            var result = displayName.hashCode()
            result = 31 * result + bytes.contentHashCode()
            return result
        }
    }

    data class TextContent(
        override val displayName: String,
        val text: String,
        override val sourceType: SourceType,
        override val excerpt: String
    ) : DocumentPayload
}

object DocumentReader {

    fun fromPastedText(rawText: String, titleHint: String): DocumentPayload.TextContent {
        val cleaned = rawText.trim().take(MAX_TEXT_CHARS)
        val label = titleHint.trim().ifBlank { "Pasted Manuscript" }.take(180)
        val excerpt = cleaned.replace(Regex("\\s+"), " ").take(220)
        return DocumentPayload.TextContent(
            displayName = label,
            text = cleaned,
            sourceType = SourceType.PASTED,
            excerpt = excerpt
        )
    }

    suspend fun readFromUri(context: Context, uri: Uri): Result<DocumentPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val displayName = resolveDisplayName(context, uri)
                val mimeType = resolver.getType(uri)?.lowercase().orEmpty()
                val lowerName = displayName.lowercase()

                when {
                    mimeType == "application/pdf" || lowerName.endsWith(".pdf") -> {
                        val bytes = resolver.openInputStream(uri)?.use { input ->
                            val buffer = ByteArrayOutputStream()
                            val chunk = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = input.read(chunk)
                                if (read == -1) break
                                total += read
                                if (total > MAX_PDF_BYTES) {
                                    throw IllegalArgumentException(
                                        "PDF exceeds 18 MB limit. Please choose a smaller file or paste an excerpt."
                                    )
                                }
                                buffer.write(chunk, 0, read)
                            }
                            buffer.toByteArray()
                        } ?: throw IllegalStateException("Unable to open PDF file.")

                        if (bytes.isEmpty()) {
                            throw IllegalArgumentException("The selected PDF file is empty.")
                        }

                        DocumentPayload.PdfBytes(
                            displayName = displayName.take(200),
                            bytes = bytes,
                            excerpt = "PDF document: ${displayName.take(120)} (${bytes.size / 1024} KB)"
                        )
                    }

                    lowerName.endsWith(".docx") ||
                        mimeType == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> {
                        val extracted = resolver.openInputStream(uri)?.use { input ->
                            extractDocxText(input)
                        }?.trim().orEmpty()

                        if (extracted.isBlank()) {
                            throw IllegalArgumentException(
                                "No readable text found inside this .docx file."
                            )
                        }

                        val truncated = extracted.take(MAX_TEXT_CHARS)
                        DocumentPayload.TextContent(
                            displayName = displayName.take(200),
                            text = truncated,
                            sourceType = SourceType.DOCUMENT,
                            excerpt = truncated.replace(Regex("\\s+"), " ").take(220)
                        )
                    }

                    else -> {
                        val text = resolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).use { reader ->
                                val sb = StringBuilder()
                                val buf = CharArray(4096)
                                while (sb.length < MAX_TEXT_CHARS) {
                                    val count = reader.read(buf)
                                    if (count == -1) break
                                    val remaining = MAX_TEXT_CHARS - sb.length
                                    sb.append(buf, 0, minOf(count, remaining))
                                }
                                sb.toString()
                            }
                        }?.trim().orEmpty()

                        if (text.isBlank()) {
                            throw IllegalArgumentException("The selected file has no readable text.")
                        }

                        val normalized = if (lowerName.endsWith(".html") || lowerName.endsWith(".htm") || lowerName.endsWith(".xml")) {
                            text.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                        } else {
                            text
                        }

                        DocumentPayload.TextContent(
                            displayName = displayName.take(200),
                            text = normalized.take(MAX_TEXT_CHARS),
                            sourceType = SourceType.DOCUMENT,
                            excerpt = normalized.replace(Regex("\\s+"), " ").take(220)
                        )
                    }
                }
            }
        }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Uploaded Document"
    }

    private fun extractDocxText(input: java.io.InputStream): String {
        val sb = StringBuilder()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "word/document.xml") {
                    val xml = zip.bufferedReader(Charsets.UTF_8).readText()
                    val cleaned = xml
                        .replace("</w:p>", "\n")
                        .replace("</w:tr>", "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .replace("&apos;", "'")
                    sb.append(cleaned)
                    break
                }
            }
        }
        return sb.toString()
    }
}
