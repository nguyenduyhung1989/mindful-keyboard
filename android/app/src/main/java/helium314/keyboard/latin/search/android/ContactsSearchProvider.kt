// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import android.provider.ContactsContract
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import java.util.Locale

class ContactsSearchProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.CONTACTS

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        if (!StorageAccess.hasContactsPermission(context)) {
            return SearchProviderResult(
                source = SearchSource.CONTACTS,
                items = emptyList(),
                statusMessage = context.getString(R.string.quick_search_contacts_permission_hint),
                isError = false,
            )
        }

        val items = ArrayList<SearchResultItem>()
        scanPhoneContacts(parsed, items)
        scanEmailContacts(parsed, items)

        return SearchProviderResult(
            source = SearchSource.CONTACTS,
            items = SearchRanker.rank(items, parsed, limit),
        )
    }

    private fun scanPhoneContacts(parsed: ParsedQuery, items: MutableList<SearchResultItem>) {
        val seen = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                var scanned = 0
                while (cursor.moveToNext() && scanned < MAX_CONTACTS_SCAN) {
                    scanned++
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNum = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (name.isEmpty() && rawNum.isEmpty()) continue
                    val normalizedNum = rawNum.replace("\\s+".toRegex(), "")
                    val dedupKey = "${name.lowercase(Locale.ROOT)}|$normalizedNum"
                    if (!seen.add(dedupKey) || !parsed.matches(name, rawNum)) continue

                    val title = name.ifEmpty { rawNum }
                    items.add(
                        SearchResultItem(
                            id = "contact:phone:$dedupKey",
                            title = title,
                            subtitle = rawNum,
                            insertText = rawNum.ifEmpty { title },
                            uriOrPath = if (normalizedNum.isNotEmpty()) "tel:$normalizedNum" else null,
                            source = SearchSource.CONTACTS,
                        ),
                    )
                }
            }
        }
    }

    private fun scanEmailContacts(parsed: ParsedQuery, items: MutableList<SearchResultItem>) {
        val seen = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Email.ADDRESS,
        )
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
                val emailIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                var scanned = 0
                while (cursor.moveToNext() && scanned < MAX_CONTACTS_SCAN) {
                    scanned++
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val cleanEmail = if (emailIdx >= 0) {
                        cursor.getString(emailIdx)?.trim()?.replace("\\s+".toRegex(), "").orEmpty()
                    } else {
                        ""
                    }
                    if (!cleanEmail.contains("@")) continue
                    val dedupKey = "${name.lowercase(Locale.ROOT)}|${cleanEmail.lowercase(Locale.ROOT)}"
                    if (!seen.add(dedupKey) || !parsed.matches(name, cleanEmail)) continue

                    items.add(
                        SearchResultItem(
                            id = "contact:email:$dedupKey",
                            title = name.ifEmpty { cleanEmail },
                            subtitle = cleanEmail,
                            insertText = cleanEmail,
                            uriOrPath = "mailto:$cleanEmail",
                            source = SearchSource.CONTACTS,
                        ),
                    )
                }
            }
        }
    }

    companion object {
        private const val MAX_CONTACTS_SCAN = 2000
    }
}
