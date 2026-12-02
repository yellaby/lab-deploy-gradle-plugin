package dev.labdeploy.git

import dev.labdeploy.infrastructure.ImageManifest
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths

class GitImageManifest(
    private val workingDirectory: Path,
    val imageRepository: String,
    private val manifestRepository: String,
    private val manifestBranch: String,
    imagePatch: String,
    private val deploymentName: String,
    private val containerName: String,
) : ImageManifest {
    private val patchPath = Paths.get(imagePatch)

    init {
        require(imageRepository.matches(Regex("[a-z0-9.-]+(?::[0-9]+)?(/[a-z0-9]+(?:[._-][a-z0-9]+)*)+"))) {
            "Set imageRepository to a registry and repository without a tag or digest"
        }
        require(!manifestBranch.startsWith("-") && manifestBranch.isNotBlank()) {
            "Set manifestBranch to a branch name"
        }
        require(manifestRepository.isNotBlank() && !manifestRepository.startsWith("-")) {
            "Set manifestRepository to a Git remote URL"
        }
        require(
            !patchPath.isAbsolute && patchPath == patchPath.normalize() && !patchPath.startsWith("..") &&
                patchPath.toString().endsWith(".yaml"),
        ) {
            "Set imagePatch to a repository-relative .yaml path"
        }
        require(listOf(deploymentName, containerName).all { it.matches(Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?")) }) {
            "Set deploymentName and containerName to Kubernetes resource names"
        }
    }

    private fun checkPatch(checkout: Path): Path {
        val patch = checkout.resolve(patchPath)
        require(Files.isRegularFile(patch, LinkOption.NOFOLLOW_LINKS) && patch.toRealPath().startsWith(checkout.toRealPath())) {
            "Image patch is missing or outside the Git checkout: $patchPath"
        }
        git(checkout, "ls-files", "--error-unmatch", "--", patchPath.toString())
        val text = Files.readString(patch)
        require(
            text.startsWith(MARKER) &&
                text.lineSequence().map { it.trim() }.toList().let {
                    "name: $deploymentName" in it && "- name: $containerName" in it
                },
        ) {
            "Image patch is not managed by this deployment: $patchPath"
        }
        return patch
    }

    override fun snapshot(): String =
        withCheckout { checkout ->
            Files.readString(checkPatch(checkout))
        }

    override fun update(
        digest: String,
        previous: String,
    ): String =
        withCheckout { checkout ->
            val patch = checkPatch(checkout)
            val content = render(digest)
            val current = Files.readString(patch)
            if (current != content) {
                require(current == previous) {
                    "The deployment image changed during this build. Check the current image before deploying again."
                }
                Files.writeString(patch, content)
                git(checkout, "add", "--", patchPath.toString())
                git(checkout, "commit", "-m", "Deploy $deploymentName ${digest.take(19)}")
                // A normal fast-forward push will reject a competing update.
                git(checkout, "push", "origin", "HEAD:refs/heads/$manifestBranch")
            }
            git(checkout, "rev-parse", "HEAD")
        }

    private fun <T> withCheckout(action: (Path) -> T): T {
        Files.createDirectories(workingDirectory)
        val temporary = Files.createTempDirectory(workingDirectory, "manifest-")
        try {
            git(temporary, "check-ref-format", "--branch", manifestBranch)
            git(
                temporary,
                "clone",
                "--quiet",
                "--single-branch",
                "--branch",
                manifestBranch,
                "--",
                manifestRepository,
                "checkout",
            )
            return action(temporary.resolve("checkout"))
        } finally {
            temporary.toFile().deleteRecursively()
        }
    }

    private fun render(digest: String): String =
        """
        $MARKER
        apiVersion: apps/v1
        kind: Deployment
        metadata:
          name: $deploymentName
        spec:
          template:
            spec:
              containers:
                - name: $containerName
                  image: $imageRepository@$digest
        """.trimIndent() + "\n"

    private fun git(
        directory: Path,
        vararg arguments: String,
    ): String {
        val process =
            ProcessBuilder(listOf("git", *arguments))
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .apply { environment()["GIT_TERMINAL_PROMPT"] = "0" }
                .start()
        val output =
            process.inputStream
                .bufferedReader()
                .use { it.readText() }
                .trim()
        if (process.waitFor() != 0) {
            throw IllegalStateException("git ${arguments.first()} failed: $output")
        }
        return output
    }

    companion object {
        private const val MARKER = "# Managed by homelab-deploy-gradle"
    }
}
