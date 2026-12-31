package com.prof18.feedflow.shared.domain.readingstats

import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import com.prof18.feedflow.shared.data.SettingsRepository
import com.prof18.feedflow.shared.test.KoinTestBase
import com.prof18.feedflow.shared.test.TestDispatcherProvider
import com.prof18.feedflow.shared.test.TestDispatcherProvider.testDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.koin.test.inject
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class AndroidSharedReadingFolderTest : KoinTestBase() {

    private val settingsRepository: SettingsRepository by inject()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val directory = Files.createTempDirectory("db").toFile()
    private val folder by lazy { AndroidSharedReadingFolder(context, settingsRepository, TestDispatcherProvider) }
    private val tree = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT)

    @BeforeTest
    fun setUpProvider() {
        FolderProvider.directory = directory
        val info = ProviderInfo().apply {
            authority = AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        }
        Robolectric.buildContentProvider(FolderProvider::class.java).create(info)
    }

    @Test
    fun `histories are written to one file and replaced as a whole`() = runTest(testDispatcher) {
        folder.choose(tree.toString())
        assertEquals("Sync/cross-devices/db", folder.name)

        folder.write("a long history")
        folder.write("short")

        val file = directory.listFiles().orEmpty().single()
        assertEquals(folder.ownFileName(), file.name)
        assertTrue(file.name.matches(Regex("feedflow-[a-z0-9-]+-[0-9a-f]{6}\\.json")), file.name)
        assertEquals("short", file.readText())
    }

    @Test
    fun `files of other apps are listed and read`() = runTest(testDispatcher) {
        File(directory, "joey-tablet.json").writeText("{}")
        folder.choose(tree.toString())

        val file = folder.list().single()
        assertEquals("joey-tablet.json", file.name)
        assertEquals(2, file.size)
        assertEquals("{}", folder.read(file))
    }

    @Test
    fun `access is given back when sharing stops`() = runTest(testDispatcher) {
        folder.choose(tree.toString())
        assertEquals(listOf(tree), context.contentResolver.persistedUriPermissions.map { it.uri })

        folder.forget()
        assertNull(folder.name)
        assertTrue(context.contentResolver.persistedUriPermissions.isEmpty())
    }

    private companion object {
        const val AUTHORITY = "com.prof18.feedflow.test.documents"
        const val ROOT = "primary:Sync/cross-devices/db"
    }

    /** Stands in for the device's storage. Document IDs are the root's plus the file name, as they are there. */
    class FolderProvider : DocumentsProvider() {
        override fun onCreate() = true

        override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(emptyArray())

        override fun queryDocument(documentId: String, projection: Array<String>?): Cursor =
            MatrixCursor(projection).apply { addFile(file(documentId)) }

        override fun queryChildDocuments(parent: String, projection: Array<String>?, sortOrder: String?): Cursor =
            MatrixCursor(projection).apply { directory.listFiles().orEmpty().forEach { addFile(it) } }

        override fun isChildDocument(parentDocumentId: String, documentId: String) =
            documentId.startsWith(parentDocumentId)

        override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
            assertEquals("application/json", mimeType)
            assertTrue(File(directory, displayName).createNewFile())
            return "$ROOT/$displayName"
        }

        override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
            ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.parseMode(mode))

        private fun MatrixCursor.addFile(file: File) {
            newRow()
                .add(Document.COLUMN_DOCUMENT_ID, "$ROOT/${file.name}")
                .add(Document.COLUMN_DISPLAY_NAME, file.name)
                .add(Document.COLUMN_SIZE, file.length())
                .add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
        }

        private fun file(documentId: String) = File(directory, documentId.removePrefix("$ROOT/"))

        companion object {
            lateinit var directory: File
        }
    }
}
