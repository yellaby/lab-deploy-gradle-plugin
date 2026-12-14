import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    base
    `kotlin-dsl` apply false
}

subprojects {
    group = "dev.labdeploy"
    version = providers.gradleProperty("releaseVersion").getOrElse("0.2.0")

    repositories {
        gradlePluginPortal()
        mavenCentral()
    }

    pluginManager.withPlugin("java") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        tasks.withType<JavaCompile>().configureEach { options.release.set(17) }
    }
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "Installer"
                    url = uri(rootProject.layout.buildDirectory.dir("installer-repository"))
                }
                providers.environmentVariable("GITHUB_REPOSITORY").orNull?.let { repository ->
                    maven {
                        name = "GitHubPackages"
                        url = uri("https://maven.pkg.github.com/$repository")
                        credentials {
                            username = providers.environmentVariable("GITHUB_ACTOR").orNull
                            password = providers.environmentVariable("GITHUB_TOKEN").orNull
                        }
                    }
                }
            }
        }
    }
}
