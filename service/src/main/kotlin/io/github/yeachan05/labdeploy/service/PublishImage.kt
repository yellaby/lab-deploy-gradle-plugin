package io.github.yeachan05.labdeploy.service

interface ImageManifest {
    fun snapshot(): String
    fun update(digest: String, previous: String): String
}

class PublishImage(private val manifest: ImageManifest) {
    fun prepare(): String = manifest.snapshot()

    fun record(digest: String, previous: String): String {
        require(digest.matches(Regex("sha256:[0-9a-f]{64}"))) {
            "Jib did not produce a valid SHA-256 digest"
        }
        return manifest.update(digest, previous)
    }
}
