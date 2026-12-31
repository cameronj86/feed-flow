package com.prof18.feedflow.shared.domain.readingstats

import java.io.IOException

internal class FakeSharedReadingFolder : SharedReadingFolder {
    val files = mutableMapOf<String, String>()
    var isBroken = false
    var reads = 0
        private set

    override var name: String? = null
        private set
    override val deviceName = "Tablet"

    override suspend fun ownFileName() = OWN_FILE

    override suspend fun choose(uri: String) {
        name = uri
    }

    override suspend fun forget() {
        name = null
    }

    override suspend fun list(): List<SharedReadingFile> {
        failIfBroken()
        return files.map { (name, text) ->
            SharedReadingFile(
                id = name,
                name = name,
                size = text.length.toLong(),
                modifiedAt = text.hashCode().toLong(),
            )
        }
    }

    override suspend fun read(file: SharedReadingFile): String {
        reads++
        return files.getValue(file.id)
    }

    override suspend fun write(text: String) {
        failIfBroken()
        files[OWN_FILE] = text
    }

    private fun failIfBroken() {
        if (isBroken) throw IOException("No access")
    }

    companion object {
        const val OWN_FILE = "feedflow-tablet-1a2b3c.json"
    }
}
