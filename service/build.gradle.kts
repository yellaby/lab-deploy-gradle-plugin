plugins {
    id("org.jetbrains.kotlin.jvm")
    `maven-publish`
}

publishing {
    publications {
        create<MavenPublication>("library") { from(components["java"]) }
    }
}
