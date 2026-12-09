package io.github.yellaby.gradle

import com.google.cloud.tools.jib.gradle.JibExtension
import com.google.cloud.tools.jib.gradle.JibPlugin
import io.github.yellaby.git.GitImageManifest
import io.github.yellaby.service.PublishImage
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Property
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import java.util.UUID

abstract class LabDeployExtension {
    abstract val imageRepository: Property<String>
    abstract val manifestRepository: Property<String>
    abstract val manifestBranch: Property<String>
    abstract val imagePatch: Property<String>
    abstract val deploymentName: Property<String>
    abstract val containerName: Property<String>
}

class LabDeployPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply(JibPlugin::class.java)
        val jib = project.extensions.getByType<JibExtension>()
        val extension = project.extensions.create<LabDeployExtension>("labDeploy")
        val runId = UUID.randomUUID().toString()
        val digest = project.layout.buildDirectory.file("lab-deploy/$runId.digest")
        val workingDirectory = project.layout.buildDirectory.dir("lab-deploy/git")
        val sourceRevision = project.providers.environmentVariable("HOMELAB_SOURCE_REVISION")

        val imageRepository = extension.imageRepository
        jib.to.setImage(imageRepository.map { "$it:homelab-$runId" })
        sourceRevision.orNull?.let {
            require(it.matches(Regex("[0-9a-f]{40}"))) { "HOMELAB_SOURCE_REVISION must be a full Git commit SHA" }
            jib.container.labels.put("org.opencontainers.image.revision", it)
        }

        val publish = lazy {
            PublishImage(
                GitImageManifest(
                    workingDirectory.get().asFile.toPath(),
                    imageRepository.get(),
                    extension.manifestRepository.get(),
                    extension.manifestBranch.get(),
                    extension.imagePatch.get(),
                    extension.deploymentName.get(),
                    extension.containerName.get(),
                ),
            )
        }
        lateinit var previous: String
        val prepare = project.tasks.register("prepareLabImage") {
            notCompatibleWithConfigurationCache("Reads the deployment manifest from Git")
            doLast {
                require(System.getProperty("jib.to.image") == null && System.getProperty("jib.outputPaths.digest") == null) {
                    "Set the target with labDeploy.imageRepository. The plugin owns the Jib digest file."
                }
                previous = publish.value.prepare()
                val output = digest.get().asFile
                output.parentFile.mkdirs()
                jib.outputPaths.digest = output.absolutePath
            }
        }
        val jibTask = project.tasks.named("jib")
        jibTask.configure { dependsOn(prepare) }
        val record = project.tasks.register("recordLabImage") {
            notCompatibleWithConfigurationCache("Updates the deployment manifest in Git")
            dependsOn(jibTask)
            doLast {
                val imageDigest = digest.get().asFile.readText().trim()
                require(imageDigest.matches(Regex("sha256:[0-9a-f]{64}"))) {
                    "Jib did not produce a valid SHA-256 digest"
                }
                val commit = publish.value.record(imageDigest, previous)
                logger.lifecycle("Argo CD desired image: ${imageRepository.get()}@$imageDigest")
                logger.lifecycle("Git deployment revision: $commit")
            }
        }

        project.afterEvaluate {
            if (!project.pluginManager.hasPlugin("org.springframework.boot")) {
                throw GradleException("Apply org.springframework.boot to use the Lab deploy plugin")
            }
            val bootJar = project.tasks.named("bootJar")
            bootJar.configure { finalizedBy(record) }
            // Finalizers are scheduled on failure. This dependency blocks publication if bootJar fails.
            prepare.configure { dependsOn(bootJar) }
        }
    }
}
