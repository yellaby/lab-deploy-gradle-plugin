package io.github.yellaby.service

interface ImageManifest {
    fun snapshot(): String
    fun update(digest: String, previous: String): String
}

class PublishImage(private val manifest: ImageManifest) {
    fun prepare(): String = manifest.snapshot()

    fun record(digest: String, previous: String): String = manifest.update(digest, previous)
}
