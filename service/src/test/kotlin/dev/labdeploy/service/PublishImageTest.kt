package dev.labdeploy.service

import dev.labdeploy.infrastructure.ImageManifest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PublishImageTest {
    private val manifest = RecordingManifest()
    private val publish = PublishImage(manifest)

    @Test
    fun `배포 준비 시 현재 매니페스트를 반환한다`() {
        assertEquals("current patch", publish.prepare())
        assertNull(manifest.updateRequest)
    }

    @Test
    fun `유효한 다이제스트와 이전 매니페스트를 전달하고 커밋을 반환한다`() {
        val digest = "sha256:" + "a".repeat(64)
        val previous = publish.prepare()

        assertEquals("deployment commit", publish.record(digest, previous))
        assertEquals(digest to previous, manifest.updateRequest)
    }

    @Test
    fun `잘못된 다이제스트는 매니페스트에 기록하지 않는다`() {
        val invalidDigests = listOf(
            "",
            "sha512:" + "a".repeat(64),
            "sha256:" + "a".repeat(63),
            "sha256:" + "a".repeat(65),
            "sha256:" + "A".repeat(64),
            "sha256:" + "g".repeat(64),
        )

        invalidDigests.forEach { digest ->
            assertFailsWith<IllegalArgumentException>(digest) { publish.record(digest, "previous patch") }
            assertNull(manifest.updateRequest)
        }
    }

    private class RecordingManifest : ImageManifest {
        var updateRequest: Pair<String, String>? = null
            private set

        override fun snapshot(): String = "current patch"

        override fun update(digest: String, previous: String): String {
            updateRequest = digest to previous
            return "deployment commit"
        }
    }
}
