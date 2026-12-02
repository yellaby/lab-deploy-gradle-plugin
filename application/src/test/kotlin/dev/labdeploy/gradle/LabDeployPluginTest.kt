package dev.labdeploy.gradle

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LabDeployPluginTest {
    @TempDir
    lateinit var projectDirectory: Path

    @Test
    fun `배포 태스크는 애플리케이션 빌드와 매니페스트 확인과 이미지 게시를 순서대로 연결한다`() {
        createProject(withSpringBoot = true)

        val result = gradle("deploy", "--dry-run").build()

        val expectedOrder = listOf(":bootJar", ":prepareLabImage", ":jib", ":deploy")
        val plannedTasks = result.output.lineSequence()
            .filter { it.startsWith(":") && it.endsWith(" SKIPPED") }
            .map { it.removeSuffix(" SKIPPED") }
            .filter { it in expectedOrder }
            .toList()
        assertEquals(expectedOrder, plannedTasks)
    }

    @Test
    fun `일반 빌드는 배포 태스크를 실행하지 않는다`() {
        createProject(withSpringBoot = true)

        val result = gradle("build").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":build")?.outcome)
        listOf(":prepareLabImage", ":jib", ":deploy").forEach { task ->
            assertNull(result.task(task), task)
        }
    }

    @Test
    fun `스프링 부트 플러그인을 적용하지 않으면 배포 플러그인 설정이 실패한다`() {
        createProject(withSpringBoot = false)

        val result = gradle("tasks").buildAndFail()

        assertContains(result.output, "Apply org.springframework.boot to use the Lab deploy plugin")
    }

    private fun gradle(vararg tasks: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDirectory.toFile())
        .withPluginClasspath()
        .withArguments(*tasks, "--offline", "--console=plain")

    private fun createProject(withSpringBoot: Boolean) {
        writeFixture("settings.gradle", "rootProject.name = 'test-application'")
        if (withSpringBoot) {
            // 배포 태스크 그래프에 필요한 Spring Boot 플러그인 ID와 bootJar만 제공한다.
            writeFixture(
                "buildSrc/build.gradle",
                """
                plugins { id 'java-gradle-plugin' }
                gradlePlugin {
                    plugins {
                        springBootStub {
                            id = 'org.springframework.boot'
                            implementationClass = 'SpringBootStub'
                        }
                    }
                }
                """.trimIndent(),
            )
            writeFixture(
                "buildSrc/src/main/java/SpringBootStub.java",
                """
                import org.gradle.api.Plugin;
                import org.gradle.api.Project;

                public class SpringBootStub implements Plugin<Project> {
                    @Override
                    public void apply(Project project) {
                        project.getTasks().register("bootJar");
                    }
                }
                """.trimIndent(),
            )
        }
        val springBootPlugin = if (withSpringBoot) "id 'org.springframework.boot'" else ""
        writeFixture(
            "build.gradle",
            """
            plugins {
                id 'java'
                $springBootPlugin
                id 'dev.labdeploy.deploy'
            }
            """.trimIndent(),
        )
    }

    private fun writeFixture(path: String, content: String) {
        val file = projectDirectory.resolve(path)
        file.parent.createDirectories()
        file.writeText(content)
    }
}
