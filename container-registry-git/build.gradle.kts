plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
    `maven-publish`
}

dependencies {
    api(project(":infrastructure"))
    testImplementation(project(":service"))
    testImplementation(kotlin("test-junit5"))
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
}

tasks.test {
    useJUnitPlatform()
    environment(mapOf(
        "GIT_AUTHOR_NAME" to "Lab Deploy test",
        "GIT_AUTHOR_EMAIL" to "lab-deploy-test@example.invalid",
        "GIT_COMMITTER_NAME" to "Lab Deploy test",
        "GIT_COMMITTER_EMAIL" to "lab-deploy-test@example.invalid",
    ))
}

publishing {
    publications {
        create<MavenPublication>("library") { from(components["java"]) }
    }
}
