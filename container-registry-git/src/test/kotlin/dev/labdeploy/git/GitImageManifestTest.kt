package dev.labdeploy.git

import dev.labdeploy.service.PublishImage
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
    fun `다이제스트를 기록하면 이미지 패치만 바뀌고 같은 다이제스트를 다시 기록해도 커밋은 유지된다`() {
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
    fun `빌드 중 이미지 패치가 바뀌면 이전 패치를 기준으로 덮어쓸 수 없다`() {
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

    @Test
    fun `관리 대상이 아닌 패치를 지정하면 배포 준비가 실패하고 원격 브랜치가 유지된다`() {
        val repository = seedRepository(marker = "# Unmanaged patch")
        val revision = git(repository, "rev-parse", "refs/heads/delivery")

        val error = assertFailsWith<IllegalArgumentException> { plan(repository).prepare() }

        assertContains(error.message.orEmpty(), "Image patch is not managed by this deployment")
        assertEquals(revision, git(repository, "rev-parse", "refs/heads/delivery"))
    }

    private fun seedRepository(marker: String = "# Managed by homelab-deploy-gradle"): Path {
        val repository = Files.createDirectory(directory.resolve("remote.git"))
        val seed = Files.createDirectory(directory.resolve("seed"))
        git(repository, "init", "--bare", "--initial-branch=delivery")
        git(seed, "init", "--initial-branch=delivery")
        Files.writeString(seed.resolve("image.yaml"), """
            $marker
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
