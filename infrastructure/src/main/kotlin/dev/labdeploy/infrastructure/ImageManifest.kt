package dev.labdeploy.infrastructure

interface ImageManifest {
    fun snapshot(): String

    fun update(
        digest: String,
        previous: String,
    ): String
}
