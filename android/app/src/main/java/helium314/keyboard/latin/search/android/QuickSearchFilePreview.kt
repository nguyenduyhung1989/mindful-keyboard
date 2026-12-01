// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Xml
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.core.SearchResultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

private const val TEXT_LIMIT = 32 * 1024
private const val IMAGE_LIMIT = 1200
private const val ZIP_ENTRY_LIMIT = 100

private sealed interface FilePreview {
    data class Visual(val bitmap: Bitmap, val pages: Int = 1) : FilePreview
    data class Content(val text: String) : FilePreview
    data class Audio(val title: String?, val artist: String?, val duration: Long) : FilePreview
    data object Unavailable : FilePreview
}

@Composable
internal fun QuickSearchFilePreview(item: SearchResultItem, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable(item.id) { mutableIntStateOf(0) }
    val preview by produceState<FilePreview?>(null, item, page) {
        value = null
        value = withContext(Dispatchers.IO) { loadFilePreview(context, item, page) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            when (val result = preview) {
                null -> CircularProgressIndicator()
                FilePreview.Unavailable -> Text(stringResource(R.string.quick_search_preview_unavailable))
                is FilePreview.Content -> key(item.id) {
                    SelectionContainer {
                        Text(
                            text = result.text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        )
                    }
                }
                is FilePreview.Audio -> Column {
                    result.title?.let { Text(it) }
                    result.artist?.let { Text(it) }
                    Text(stringResource(R.string.quick_search_preview_duration, result.duration / 60, result.duration % 60))
                }
                is FilePreview.Visual -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        bitmap = result.bitmap.asImageBitmap(),
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    )
                    if (result.pages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { page-- }, enabled = page > 0) {
                                Text(stringResource(R.string.quick_search_preview_previous))
                            }
                            Text(stringResource(R.string.quick_search_preview_page, page + 1, result.pages))
                            TextButton(onClick = { page++ }, enabled = page + 1 < result.pages) {
                                Text(stringResource(R.string.quick_search_preview_next))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpen) { Text(stringResource(R.string.quick_search_preview_open)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

private fun loadFilePreview(context: Context, item: SearchResultItem, page: Int): FilePreview {
    val path = item.uriOrPath ?: return FilePreview.Unavailable
    val resolved = StorageAccess.resolveFileContent(context, path) ?: return FilePreview.Unavailable
    val resolver = context.contentResolver
    val uri = resolved.uri
    val extension = item.title.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val mime = resolved.mimeType
    val isImage = mime.startsWith("image/") ||
        extension in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "ico")
    val isMedia = mime.startsWith("video/") || mime.startsWith("audio/") ||
        extension in setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "mp3", "m4a", "wav", "ogg", "flac", "aac")
    val preview = runCatching {
        when {
            mime == "application/pdf" || extension == "pdf" -> renderPdf(context, uri, page)
            isImage -> decodeImage { resolver.openInputStream(uri) }?.let { FilePreview.Visual(it) }
            isMedia -> loadMedia(context, uri)
            extension in setOf("zip", "jar", "apk", "epub", "docx", "xlsx", "pptx", "odt", "ods", "odp", "cbz") ->
                readArchive(context, path, uri, extension)
            else -> null
        }
    }.getOrNull()
    if (preview != null) return preview
    return runCatching {
        resolver.openInputStream(uri)?.use {
            readText(it, mime.startsWith("text/"), extension)?.let { text -> FilePreview.Content(text) }
        }
    }.getOrNull() ?: FilePreview.Unavailable
}

private fun decodeImage(open: () -> InputStream?): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > IMAGE_LIMIT) sample *= 2
    return open()?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

private fun renderPdf(context: Context, uri: Uri, page: Int): FilePreview.Visual? {
    val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
    val renderer = try {
        PdfRenderer(descriptor)
    } catch (error: Exception) {
        descriptor.close()
        throw error
    }
    return renderer.use {
        if (page !in 0 until it.pageCount) return null
        it.openPage(page).use { pdfPage ->
            val scale = IMAGE_LIMIT.toDouble() / maxOf(pdfPage.width, pdfPage.height)
            val bitmap = Bitmap.createBitmap(
                (pdfPage.width * scale).toInt().coerceAtLeast(1),
                (pdfPage.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(android.graphics.Color.WHITE)
            pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            FilePreview.Visual(bitmap, it.pageCount)
        }
    }
}

private fun loadMedia(context: Context, uri: Uri): FilePreview? {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
        if (width != null && height != null && width > 0 && height > 0) {
            val scale = minOf(1.0, IMAGE_LIMIT.toDouble() / maxOf(width, height))
            val frame = if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(
                    -1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    (width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1),
                )
            } else if (scale == 1.0) retriever.frameAtTime else null
            return frame?.let { FilePreview.Visual(it) }
        }
        retriever.embeddedPicture?.let { data ->
            decodeImage { data.inputStream() }?.let { return FilePreview.Visual(it) }
        }
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: return null
        return FilePreview.Audio(
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            duration = duration / 1000,
        )
    } finally {
        retriever.release()
    }
}

private fun readArchive(context: Context, path: String, uri: Uri, extension: String): FilePreview? {
    val document = when (extension) {
        "docx" -> "word/document.xml"
        "pptx" -> "ppt/slides/slide1.xml"
        "xlsx" -> "xl/sharedStrings.xml"
        "odt", "ods", "odp" -> "content.xml"
        else -> null
    }
    val file = File(path)
    if (file.isAbsolute && file.isFile) {
        return ZipFile(file).use { zip ->
            val text = document?.let(zip::getEntry)?.takeIf { it.size in 1L..512L * 1024 }?.let { entry ->
                runCatching { zip.getInputStream(entry).use { readDocumentXml(it, extension) } }.getOrNull()
            }
            if (!text.isNullOrBlank()) return FilePreview.Content(text)

            val entries = zip.entries()
            FilePreview.Content(buildString {
                repeat(minOf(zip.size(), ZIP_ENTRY_LIMIT)) { appendLine(entries.nextElement().name) }
                if (entries.hasMoreElements()) append("…")
            }.take(TEXT_LIMIT))
        }
    }

    val stream = context.contentResolver.openInputStream(uri) ?: return null
    return stream.use { input ->
        ZipInputStream(input).use { zis ->
            val names = ArrayList<String>()
            var hasMore = false
            var docText: String? = null
            var entry = zis.nextEntry
            while (entry != null) {
                if (document != null && entry.name == document && entry.size <= 512L * 1024) {
                    docText = runCatching { readDocumentXml(zis, extension) }.getOrNull()
                    if (!docText.isNullOrBlank()) break
                }
                if (names.size < ZIP_ENTRY_LIMIT) {
                    names.add(entry.name)
                } else {
                    hasMore = true
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
            if (!docText.isNullOrBlank()) {
                FilePreview.Content(docText)
            } else if (names.isEmpty()) {
                null
            } else {
                FilePreview.Content(buildString {
                    names.forEach { appendLine(it) }
                    if (hasMore) append("…")
                }.take(TEXT_LIMIT))
            }
        }
    }
}

private fun readDocumentXml(input: InputStream, extension: String): String {
    val textElements = if (extension in setOf("odt", "ods", "odp")) setOf("p", "h") else setOf("t")
    val parser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        setInput(input, null)
    }
    return buildString {
        while (length < TEXT_LIMIT && parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name in textElements) {
                val startDepth = parser.depth
                do {
                    when (parser.next()) {
                        XmlPullParser.TEXT -> append(parser.text.take(TEXT_LIMIT - length))
                        XmlPullParser.END_DOCUMENT -> break
                    }
                } while (length < TEXT_LIMIT &&
                    !(parser.eventType == XmlPullParser.END_TAG && parser.depth == startDepth))
                if (length < TEXT_LIMIT) appendLine()
            } else {
                parser.next()
            }
        }
        if (length == TEXT_LIMIT) append("…")
    }.trim()
}

private fun readText(input: InputStream, isText: Boolean, extension: String): String? {
    val bytes = ByteArray(TEXT_LIMIT + 1)
    var count = 0
    while (count < bytes.size) {
        val read = input.read(bytes, count, bytes.size - count)
        if (read <= 0) break
        count += read
    }
    if (count == 0) return null
    val utf16 = count >= 2 && (
        (bytes[0] == 0xff.toByte() && bytes[1] == 0xfe.toByte()) ||
            (bytes[0] == 0xfe.toByte() && bytes[1] == 0xff.toByte())
        )
    val length = minOf(count, TEXT_LIMIT)
    val truncated = count > length
    val charset = if (utf16) Charsets.UTF_16 else Charsets.UTF_8
    val decoder = charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
    val buffer = ByteBuffer.wrap(bytes, 0, length)
    val output = java.nio.CharBuffer.allocate(length)
    val decoded = decoder.decode(buffer, output, !truncated)
    val text = if (decoded.isError) {
        if (utf16 || !isText && extension !in setOf("csv", "tsv", "log", "ini", "cfg", "srt", "vtt")) return null
        String(bytes, 0, length, charset("windows-1252"))
    } else {
        output.flip().toString().removePrefix("\uFEFF")
    }
    if (text.isBlank() || text.any { it.isISOControl() && it !in "\t\n\r\u000C" }) return null
    return if (truncated) "$text\n…" else text
}
