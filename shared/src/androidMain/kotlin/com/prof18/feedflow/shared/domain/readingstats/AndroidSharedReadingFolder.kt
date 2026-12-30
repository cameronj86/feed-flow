package com.prof18.feedflow.shared.domain.readingstats

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import com.prof18.feedflow.core.utils.DispatcherProvider
import com.prof18.feedflow.shared.data.SettingsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** A folder from the system's picker, which grants access to it without a storage permission. */
internal class AndroidSharedReadingFolder(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val dispatcherProvider: DispatcherProvider,
) : SharedReadingFolder {

    private val resolver = context.contentResolver
    private val fileNameMutex = Mutex()

    /** The path within the device's storage, such as "Sync/db". */
    override val name: String?
        get() = tree?.let { DocumentsContract.getTreeDocumentId(it) }?.let { it.substringAfter(':').ifEmpty { it } }

    override val deviceName: String = Build.MODEL

    private val tree: Uri? get() = settingsRepository.getReadingStatsFolder()?.toUri()

    /**
     * Android's backup must not carry the name to another device, where a second installation would write to the
     * same file. A new installation starts a new file, so the old one still counts.
     */
    override suspend fun ownFileName(): String = withContext(dispatcherProvider.io) {
        fileNameMutex.withLock {
            val stored = File(context.noBackupFilesDir, "reading_history_file_name")
            if (stored.exists()) {
                stored.readText()
            } else {
                newFileName().also(stored::writeText)
            }
        }
    }

    override suspend fun choose(uri: String) = withContext(dispatcherProvider.io) {
        val previous = tree
        val chosen = uri.toUri()
        resolver.takePersistableUriPermission(chosen, ACCESS)
        settingsRepository.setReadingStatsFolder(uri)
        if (previous != null && previous != chosen) release(previous)
    }

    override suspend fun forget() = withContext(dispatcherProvider.io) {
        val previous = tree
        settingsRepository.setReadingStatsFolder(null)
        if (previous != null) release(previous)
    }

    override suspend fun list(): List<SharedReadingFile> = withContext(dispatcherProvider.io) { query() }

    override suspend fun read(file: SharedReadingFile): String = withContext(dispatcherProvider.io) {
        val document = DocumentsContract.buildDocumentUriUsingTree(requireTree(), file.id)
        val input = resolver.openInputStream(document) ?: throw IOException("Couldn't open ${file.name}")
        input.bufferedReader().use { it.readText() }
    }

    override suspend fun write(text: String) {
        val fileName = ownFileName()
        withContext(dispatcherProvider.io) {
            val tree = requireTree()
            val existing = query().firstOrNull { it.name == fileName }
            val document = if (existing != null) {
                DocumentsContract.buildDocumentUriUsingTree(tree, existing.id)
            } else {
                val parent = DocumentsContract
                    .buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                DocumentsContract.createDocument(resolver, parent, "application/json", fileName)
                    ?: throw IOException("Couldn't create $fileName")
            }
            // Without "t", a shorter text would keep the end of the longer one before it
            val output = resolver.openOutputStream(document, "wt") ?: throw IOException("Couldn't open $fileName")
            output.use { it.write(text.toByteArray()) }
        }
    }

    private fun query(): List<SharedReadingFile> {
        val tree = requireTree()
        val children = DocumentsContract
            .buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val cursor = resolver.query(children, COLUMNS, null, null, null)
            ?: throw IOException("Couldn't list the shared folder")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(
                        SharedReadingFile(
                            id = it.getString(COLUMNS.indexOf(Document.COLUMN_DOCUMENT_ID)),
                            name = it.getString(COLUMNS.indexOf(Document.COLUMN_DISPLAY_NAME)).orEmpty(),
                            size = it.getLong(COLUMNS.indexOf(Document.COLUMN_SIZE)),
                            modifiedAt = COLUMNS.indexOf(Document.COLUMN_LAST_MODIFIED)
                                .let { column -> if (it.isNull(column)) null else it.getLong(column) },
                        ),
                    )
                }
            }
        }
    }

    private fun requireTree(): Uri = tree ?: throw IOException("No shared folder was chosen")

    private fun release(uri: Uri) {
        // It's already gone after the app was restored from a backup, or if the user took it away
        if (resolver.persistedUriPermissions.any { it.uri == uri }) {
            resolver.releasePersistableUriPermission(uri, ACCESS)
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newFileName(): String {
        val device = deviceName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        return "feedflow-$device-${Uuid.random().toHexString().take(ID_LENGTH)}.json"
    }

    private companion object {
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        const val ID_LENGTH = 6
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}
