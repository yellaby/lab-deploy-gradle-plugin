plugins {
    `kotlin-dsl`
    `maven-publish`
}

allprojects {
    group = "io.github.yeachan05"
    version = providers.gradleProperty("releaseVersion").getOrElse("0.1.0")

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
        kotlinOptions.jvmTarget = "17"
    }

    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "Installer"
                    url = uri(rootProject.layout.buildDirectory.dir("installer-repository"))
                }
                maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/yeachan05/yechan-lab-deploy-gradle-plugin")
                    credentials {
                        username = providers.environmentVariable("GITHUB_ACTOR").orNull
                        password = providers.environmentVariable("GITHUB_TOKEN").orNull
                    }
                }
            }
        }
    }
}

dependencies {
    implementation(project(":service"))
    implementation(project(":infrastructure:git"))
    implementation("com.google.cloud.tools:jib-gradle-plugin:3.5.4")
}

gradlePlugin {
    plugins {
        create("yechanLabDeploy") {
            id = "io.github.yeachan05.yechan-lab-deploy-gradle-plugin"
            implementationClass = "io.github.yeachan05.labdeploy.gradle.YechanLabDeployPlugin"
        }
    }
}
