// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.File

object GnhFilesBridgeClient {
    const val ACTION_GNH_FILES_PICK = "vn.gnh.files.action.PICK"
    const val URI_GNH_FILES_PICK = "gnh://files/pick"
    const val EXTRA_DISPLAY_NAME = "vn.gnh.bridge.DISPLAY_NAME"
    const val GNH_FILES_DOWNLOAD_URL = "https://laughingface.org/gnh-files"

    private const val PKG_GNH_FILES_RELEASE = "vn.gnh.files"
    private const val PKG_GNH_FILES_DEBUG = "vn.gnh.files.debug"
    private const val BRIDGE_PICK_DIR = "bridge_pick"
    private const val DEFAULT_FILE_NAME = "shared_file"
    private const val STALE_AGE_MS = 2L * 60L * 60L * 1000L
    private const val MAX_FILE_NAME_CHARS = 120
    private const val IO_BUFFER_BYTES = 8192
    private val INVALID_FILE_CHARS_REGEX = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun sanitizePickedFileName(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_FILE_NAME
        val base = trimmed.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base
            .replace(INVALID_FILE_CHARS_REGEX, "_")
            .trim { it == '.' || it.isWhitespace() }
        if (cleaned.isEmpty()) return DEFAULT_FILE_NAME
        return truncatePreservingExtension(cleaned)
    }

    fun resolveGnhFilesPackage(installedPackages: Collection<String>): String? = when {
        PKG_GNH_FILES_RELEASE in installedPackages -> PKG_GNH_FILES_RELEASE
        PKG_GNH_FILES_DEBUG in installedPackages -> PKG_GNH_FILES_DEBUG
        else -> null
    }

    fun findInstalledGnhFilesPackage(context: Context): String? {
        val pm = context.packageManager
        val installed = listOf(PKG_GNH_FILES_RELEASE, PKG_GNH_FILES_DEBUG).filter { pkg ->
            isPackageInstalled(pm, pkg)
        }
        return resolveGnhFilesPackage(installed)
    }

    fun buildPickFileIntent(targetPackage: String?): Intent {
        if (!targetPackage.isNullOrBlank()) {
            return Intent(ACTION_GNH_FILES_PICK, Uri.parse(URI_GNH_FILES_PICK))
                .setPackage(targetPackage)
        }
        return Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
    }

    fun buildInstallGnhFilesIntents(): List<Intent> = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PKG_GNH_FILES_RELEASE"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        Intent(Intent.ACTION_VIEW, Uri.parse(GNH_FILES_DOWNLOAD_URL))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    fun openGnhFilesInstallPage(context: Context): Boolean {
        for (intent in buildInstallGnhFilesIntents()) {
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    fun stagePickedUriToCache(
        context: Context,
        uri: Uri,
        displayNameHint: String? = null,
        maxBytes: Long = 50L * 1024L * 1024L,
    ): File? {
        if (maxBytes <= 0L) return null
        val stageDir = File(context.cacheDir, BRIDGE_PICK_DIR)
        if (!stageDir.exists() && !stageDir.mkdirs()) return null
        cleanStaleStagedFiles(stageDir)

        val safeName = sanitizePickedFileName(resolveDisplayName(context, uri, displayNameHint))
        val destFile = resolveUniqueDestFile(stageDir, safeName) ?: return null
        return copyUriToFile(context, uri, destFile, maxBytes)
    }

    private fun truncatePreservingExtension(name: String): String {
        if (name.length <= MAX_FILE_NAME_CHARS) return name
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return name.take(MAX_FILE_NAME_CHARS)
        val ext = name.substring(dot)
        if (ext.length >= MAX_FILE_NAME_CHARS - 1) return name.take(MAX_FILE_NAME_CHARS)
        return name.substring(0, MAX_FILE_NAME_CHARS - ext.length) + ext
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
    }.isSuccess

    private fun resolveDisplayName(context: Context, uri: Uri, displayNameHint: String?): String? {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: displayNameHint?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment
    }

    private fun cleanStaleStagedFiles(stageDir: File) {
        val cutoff = System.currentTimeMillis() - STALE_AGE_MS
        stageDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    private fun resolveUniqueDestFile(stageDir: File, safeName: String): File? {
        val stageCanonical = runCatching { stageDir.canonicalPath }.getOrNull() ?: return null
        val dot = safeName.lastIndexOf('.')
        val stem = if (dot > 0) safeName.substring(0, dot) else safeName
        val ext = if (dot > 0) safeName.substring(dot) else ""

        var candidate = File(stageDir, safeName)
        var suffix = 1
        while (candidate.exists() && suffix <= 50) {
            candidate = File(stageDir, "${stem}_$suffix$ext")
            suffix++
        }
        if (candidate.exists()) {
            candidate = File(stageDir, "${stem}_${System.currentTimeMillis()}$ext")
        }
        val candCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        return if (candCanonical.startsWith(stageCanonical + File.separator)) candidate else null
    }

    private fun copyUriToFile(context: Context, uri: Uri, destFile: File, maxBytes: Long): File? {
        var exceeded = false
        val copied = runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            var totalBytes = 0L
            input.use { src ->
                destFile.outputStream().use { dst ->
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxBytes) {
                            exceeded = true
                            break
                        }
                        dst.write(buffer, 0, read)
                    }
                    if (!exceeded) dst.flush()
                }
            }
            !exceeded
        }.getOrDefault(false)
        if (!copied) {
            destFile.delete()
            return null
        }
        return destFile
    }
}
