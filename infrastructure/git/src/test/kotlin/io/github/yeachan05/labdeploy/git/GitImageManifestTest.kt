package io.github.yeachan05.labdeploy.git

import io.github.yeachan05.labdeploy.service.PublishImage

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GitImageManifestTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `publishing a digest updates one file and repeating it keeps the same revision`() {
        val repository = seedRepository()
        val delivery = plan(repository)
        val initial = delivery.prepare()
        val digest = "sha256:" + "a".repeat(64)

        val revision = delivery.record(digest, initial)
        assertEquals("image.yaml", git(repository, "diff-tree", "--no-commit-id", "--name-only", "-r", revision))
        assertContains(patch(repository), "registry.example/application/backend@$digest")
        assertEquals(revision, delivery.record(digest, initial))
    }

    @Test
    fun `a build cannot replace an image that changed since it started`() {
        val repository = seedRepository()
        val delivery = plan(repository)
        val initial = delivery.prepare()
        val newer = "sha256:" + "b".repeat(64)
        val stale = "sha256:" + "c".repeat(64)
        val revision = delivery.record(newer, initial)

        assertFailsWith<IllegalArgumentException> { delivery.record(stale, initial) }
        assertEquals(revision, git(repository, "rev-parse", "refs/heads/delivery"))
        assertContains(patch(repository), "@$newer")
    }

    private fun seedRepository(): Path {
        val repository = Files.createDirectory(directory.resolve("remote.git"))
        val seed = Files.createDirectory(directory.resolve("seed"))
        git(repository, "init", "--bare", "--initial-branch=delivery")
        git(seed, "init", "--initial-branch=delivery")
        Files.writeString(seed.resolve("image.yaml"), """
            # Managed by homelab-deploy-gradle
            apiVersion: apps/v1
            kind: Deployment
            metadata:
              name: backend
            spec:
              template:
                spec:
                  containers:
                    - name: backend
                      image: registry.example/application/backend:initial
        """.trimIndent() + "\n")
        git(seed, "add", "image.yaml")
        git(seed, "commit", "-m", "Initialize backend image")
        git(seed, "push", repository.toString(), "HEAD:refs/heads/delivery")
        return repository
    }

    private fun plan(repository: Path) = PublishImage(GitImageManifest(
        directory, "registry.example/application/backend", repository.toString(),
        "delivery", "image.yaml", "backend", "backend",
    ))

    private fun patch(repository: Path) = git(repository, "show", "refs/heads/delivery:image.yaml") + "\n"

    private fun git(directory: Path, vararg args: String): String {
        val process = ProcessBuilder(listOf("git", *args)).directory(directory.toFile()).redirectErrorStream(true).start()
        val result = process.inputStream.bufferedReader().use { it.readText().trim() }
        check(process.waitFor() == 0) { result }
        return result
    }
}
