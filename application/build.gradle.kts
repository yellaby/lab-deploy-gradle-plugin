plugins {
    `kotlin-dsl`
    `maven-publish`
}

dependencies {
    implementation(project(":service"))
    implementation(project(":container-registry-git"))
    implementation("com.google.cloud.tools:jib-gradle-plugin:3.5.4")
    testImplementation(gradleTestKit())
    testImplementation(kotlin("test-junit5"))
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
}

tasks.test {
    useJUnitPlatform()
}

gradlePlugin {
    plugins {
        create("labDeploy") {
            id = "dev.labdeploy.deploy"
            implementationClass = "dev.labdeploy.gradle.LabDeployPlugin"
        }
    }
}
