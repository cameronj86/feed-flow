package com.prof18.feedflow.shared.domain.readingstats

/** The folder where apps and devices leave their reading history for each other. Calls can fail with any exception. */
interface SharedReadingFolder {

    /** What to call the folder, null if none was chosen. */
    val name: String?

    /** Names this device in the file, for people. */
    val deviceName: String

    /** The only file this installation writes to. Never the same for two installations. */
    suspend fun ownFileName(): String

    suspend fun choose(uri: String)

    suspend fun forget()

    suspend fun list(): List<SharedReadingFile>

    suspend fun read(file: SharedReadingFile): String

    suspend fun write(text: String)
}

data class SharedReadingFile(
    val id: String,
    val name: String,
    val size: Long,
    /** Null if the folder doesn't know. */
    val modifiedAt: Long?,
)

/** What the stats page tells about the shared folder. */
data class SharedReadingStatus(
    val folder: String,
    /** False if the folder is gone or access to it was taken away. */
    val isAvailable: Boolean,
    /** The files that are counted, besides the one of this installation. */
    val files: List<String> = emptyList(),
    val unreadableFiles: List<String> = emptyList(),
)
