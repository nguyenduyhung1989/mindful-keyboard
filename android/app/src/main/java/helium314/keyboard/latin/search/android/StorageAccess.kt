// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import helium314.keyboard.latin.R
import java.io.File
import java.util.Locale

object StorageAccess {
    data class ResolvedFileContent(
        val uri: Uri,
        val mimeType: String,
        val displayName: String,
    )

    fun resolveFileContent(context: Context, uriOrPath: String): ResolvedFileContent? {
        return runCatching {
            if (uriOrPath.startsWith("content://", ignoreCase = true) ||
                uriOrPath.startsWith("file://", ignoreCase = true)
            ) {
                val uri = Uri.parse(uriOrPath)
                val mimeType = context.contentResolver.getType(uri) ?: guessMimeType(uriOrPath)
                val name = uri.lastPathSegment ?: context.getString(R.string.quick_search_send_file)
                ResolvedFileContent(uri = uri, mimeType = mimeType, displayName = name)
            } else {
                val file = File(uriOrPath)
                if (!file.exists() || file.isDirectory) return null
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.quicksearch.files",
                    file,
                )
                ResolvedFileContent(uri = uri, mimeType = guessMimeType(file.name), displayName = file.name)
            }
        }.getOrNull()
    }
    fun hasFullStorageAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun createAllFilesAccessIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (appIntent.resolveActivity(context.packageManager) != null) {
                return appIntent
            }
            return Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openLocalFile(context: Context, uriOrPath: String): Boolean {
        return runCatching {
            val uri: Uri
            val mimeType: String
            if (uriOrPath.startsWith("content://", ignoreCase = true) ||
                uriOrPath.startsWith("file://", ignoreCase = true)
            ) {
                uri = Uri.parse(uriOrPath)
                mimeType = context.contentResolver.getType(uri) ?: guessMimeType(uriOrPath)
            } else {
                val file = File(uriOrPath)
                if (!file.exists()) return false
                if (file.isDirectory) {
                    val folderUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.quicksearch.files",
                        file,
                    )
                    val dirIntent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(folderUri, "resource/folder")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (dirIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(dirIntent)
                        return true
                    }
                    return false
                }
                uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.quicksearch.files",
                    file,
                )
                mimeType = guessMimeType(file.name)
            }

            val viewIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    fun shareLocalFile(context: Context, uriOrPath: String): Boolean =
        shareLocalFileToPackage(context, uriOrPath, targetPackage = null)

    fun shareLocalFileToPackage(context: Context, uriOrPath: String, targetPackage: String?): Boolean {
        val resolved = resolveFileContent(context, uriOrPath) ?: return false
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = resolved.mimeType
                putExtra(Intent.EXTRA_STREAM, resolved.uri)
                clipData = ClipData.newRawUri(resolved.displayName, resolved.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!targetPackage.isNullOrBlank()) {
                val direct = Intent(sendIntent).setPackage(targetPackage)
                if (direct.resolveActivity(context.packageManager) != null) {
                    context.grantUriPermission(targetPackage, resolved.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(direct)
                    return true
                }
            }
            val chooser = Intent.createChooser(sendIntent, context.getString(R.string.quick_search_send_file))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun launchApp(context: Context, uriOrPackage: String): Boolean {
        val pkg = uriOrPackage.removePrefix("app://").trim()
        if (pkg.isEmpty()) return false
        return runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    fun buildDialUri(telUriOrNumber: String): String =
        "tel:${normalizePhoneTarget(telUriOrNumber)}"

    fun buildSmsUri(telUriOrNumber: String): String =
        "smsto:${normalizePhoneTarget(telUriOrNumber)}"

    fun buildEmailUri(mailtoUriOrEmail: String): String =
        "mailto:${normalizeEmailTarget(mailtoUriOrEmail)}"

    fun dialPhone(context: Context, telUriOrNumber: String): Boolean {
        val uriStr = buildDialUri(telUriOrNumber)
        if (uriStr == "tel:") return false
        return runCatching {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse(uriStr))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(dialIntent)
            true
        }.getOrDefault(false)
    }

    fun sendSms(context: Context, telUriOrNumber: String): Boolean {
        val uriStr = buildSmsUri(telUriOrNumber)
        if (uriStr == "smsto:") return false
        return runCatching {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse(uriStr))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(smsIntent)
            true
        }.getOrDefault(false)
    }

    fun sendEmail(context: Context, mailtoUriOrEmail: String): Boolean {
        val uriStr = buildEmailUri(mailtoUriOrEmail)
        if (uriStr == "mailto:") return false
        return runCatching {
            val emailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse(uriStr))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(emailIntent)
            true
        }.getOrDefault(false)
    }

    private fun normalizePhoneTarget(telUriOrNumber: String): String {
        var value = telUriOrNumber.trim()
        val lower = value.lowercase(Locale.ROOT)
        value = when {
            lower.startsWith("tel:") -> value.substring(4)
            lower.startsWith("smsto:") -> value.substring(6)
            lower.startsWith("sms:") -> value.substring(4)
            else -> value
        }
        return value.replace("\\s+".toRegex(), "")
    }

    private fun normalizeEmailTarget(mailtoUriOrEmail: String): String {
        var value = mailtoUriOrEmail.trim()
        if (value.lowercase(Locale.ROOT).startsWith("mailto:")) {
            value = value.substring(7)
        }
        return value.replace("\\s+".toRegex(), "")
    }

    private fun guessMimeType(nameOrPath: String): String {
        val ext = nameOrPath.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isEmpty()) return "*/*"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "md", "markdown" -> "text/plain"
            "pdf" -> "application/pdf"
            "apk" -> "application/vnd.android.package-archive"
            else -> "*/*"
        }
    }
}
