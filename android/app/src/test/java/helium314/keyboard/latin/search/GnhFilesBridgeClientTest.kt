// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.search.android.ContactsSearchProvider
import helium314.keyboard.latin.search.android.GnhFilesBridgeClient
import helium314.keyboard.latin.search.android.StorageAccess
import helium314.keyboard.latin.search.core.QueryParser
import helium314.keyboard.latin.search.core.SearchSource
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class GnhFilesBridgeClientTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun sanitizesPickedFileNames() {
        assertEquals("secret.pdf", GnhFilesBridgeClient.sanitizePickedFileName("../../secret.pdf"))
        assertEquals("báo cáo.docx", GnhFilesBridgeClient.sanitizePickedFileName("C:\\Users\\a\\báo cáo.docx"))
        assertEquals("shared_file", GnhFilesBridgeClient.sanitizePickedFileName(null))
        assertEquals("shared_file", GnhFilesBridgeClient.sanitizePickedFileName("   "))
        assertEquals("shared_file", GnhFilesBridgeClient.sanitizePickedFileName("../.."))
        assertEquals("a_b_c.txt", GnhFilesBridgeClient.sanitizePickedFileName("a:b*c.txt"))
    }

    @Test fun resolvesGnhFilesPackagePriority() {
        assertEquals(
            "vn.gnh.files",
            GnhFilesBridgeClient.resolveGnhFilesPackage(listOf("vn.gnh.files.debug", "vn.gnh.files")),
        )
        assertEquals(
            "vn.gnh.files.debug",
            GnhFilesBridgeClient.resolveGnhFilesPackage(listOf("com.example", "vn.gnh.files.debug")),
        )
        assertNull(GnhFilesBridgeClient.resolveGnhFilesPackage(emptyList()))
        assertNull(GnhFilesBridgeClient.resolveGnhFilesPackage(listOf("com.example.other")))
    }

    @Test fun normalizesDialSmsAndEmailUris() {
        assertEquals("tel:+84909123456", StorageAccess.buildDialUri("tel:+84 909 123 456"))
        assertEquals("tel:0909123456", StorageAccess.buildDialUri("0909 123 456"))
        assertEquals("smsto:+84909123456", StorageAccess.buildSmsUri("tel:+84 909 123 456"))
        assertEquals("smsto:0909123456", StorageAccess.buildSmsUri("smsto:0909 123 456"))
        assertEquals("mailto:hung@example.com", StorageAccess.buildEmailUri("MAILTO: hung@example.com "))
        assertEquals("mailto:hung@example.com", StorageAccess.buildEmailUri("  hung@example.com  "))
    }

    @Test fun buildsGnhPickAndFallbackDocumentIntents() {
        val gnhIntent = GnhFilesBridgeClient.buildPickFileIntent("vn.gnh.files")
        assertEquals(GnhFilesBridgeClient.ACTION_GNH_FILES_PICK, gnhIntent.action)
        assertEquals(Uri.parse(GnhFilesBridgeClient.URI_GNH_FILES_PICK), gnhIntent.data)
        assertEquals("vn.gnh.files", gnhIntent.`package`)
        assertEquals(0, gnhIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)

        val fallbackIntent = GnhFilesBridgeClient.buildPickFileIntent(null)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, fallbackIntent.action)
        assertTrue(fallbackIntent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals("*/*", fallbackIntent.type)

        val installIntents = GnhFilesBridgeClient.buildInstallGnhFilesIntents()
        assertEquals(2, installIntents.size)
        assertEquals(Intent.ACTION_VIEW, installIntents[0].action)
        assertEquals(Uri.parse("market://details?id=vn.gnh.files"), installIntents[0].data)
        assertEquals(Uri.parse(GnhFilesBridgeClient.GNH_FILES_DOWNLOAD_URL), installIntents[1].data)
    }

    @Test fun stagesUriToBridgePickCacheAndEnforcesCapAndCleanup() {
        val stageDir = File(context.cacheDir, "bridge_pick").apply { mkdirs() }
        val stale = File(stageDir, "stale_old.txt").apply {
            writeText("old")
            setLastModified(System.currentTimeMillis() - 3L * 60L * 60L * 1000L)
        }
        val sourceFile = File(context.cacheDir, "raw_source.bin").apply {
            writeText("hello gnh bridge")
        }

        val staged = GnhFilesBridgeClient.stagePickedUriToCache(
            context = context,
            uri = Uri.fromFile(sourceFile),
            displayNameHint = "../../báo cáo.txt",
        )
        assertNotNull(staged)
        assertEquals("báo cáo.txt", staged.name)
        assertEquals(stageDir.canonicalPath, staged.parentFile?.canonicalPath)
        assertEquals("hello gnh bridge", staged.readText())
        assertFalse(stale.exists())

        val rejected = GnhFilesBridgeClient.stagePickedUriToCache(
            context = context,
            uri = Uri.fromFile(sourceFile),
            displayNameHint = "too_big.bin",
            maxBytes = 4L,
        )
        assertNull(rejected)
        assertFalse(File(stageDir, "too_big.bin").exists())
    }

    @Test fun contactsSearchProviderScansPhoneAndEmail() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(
            ContactsContract.AUTHORITY,
            FakeContactsProvider(),
        )

        val result = ContactsSearchProvider(context).search(QueryParser.parse("hung"), limit = 20)
        assertEquals(SearchSource.CONTACTS, result.source)
        val ids = result.items.map { it.id }.toSet()
        assertTrue(ids.any { it.startsWith("contact:phone:") })
        assertTrue(ids.any { it.startsWith("contact:email:") })

        val phoneItem = result.items.first { it.id.startsWith("contact:phone:") }
        assertEquals("tel:+84909123456", phoneItem.uriOrPath)
        assertEquals("+84 909 123 456", phoneItem.insertText)

        val emailItem = result.items.first { it.id.startsWith("contact:email:") }
        assertEquals("mailto:hung@gnh.vn", emailItem.uriOrPath)
        assertEquals("hung@gnh.vn", emailItem.insertText)
    }

    private class FakeContactsProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            return when (uri) {
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI -> MatrixCursor(
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ),
                ).apply {
                    addRow(arrayOf("Hưng Nguyễn", "+84 909 123 456"))
                    addRow(arrayOf("Hưng Nguyễn", "+84 909 123 456"))
                }
                ContactsContract.CommonDataKinds.Email.CONTENT_URI -> MatrixCursor(
                    arrayOf(
                        ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Email.ADDRESS,
                    ),
                ).apply {
                    addRow(arrayOf("Hưng Nguyễn", "hung@gnh.vn"))
                    addRow(arrayOf("Hưng Nguyễn", "hung@gnh.vn"))
                    addRow(arrayOf("Invalid", "not-an-email"))
                }
                else -> MatrixCursor(emptyArray())
            }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
