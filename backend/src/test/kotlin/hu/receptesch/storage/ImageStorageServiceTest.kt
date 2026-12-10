package hu.receptesch.storage

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.web.server.ResponseStatusException
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageStorageServiceTest {

    @TempDir
    lateinit var tempDir: Path

    private val minimalPng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00,
    )

    private val minimalJpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10,
    )

    private val minimalWebp = "RIFF0000WEBP".toByteArray()

    @Test
    fun `stores, loads, and deletes valid PNG, JPEG, and WebP files`() {
        val service = ImageStorageService(tempDir.toString())

        val pngName = service.store(MockMultipartFile("file", "pic.png", "image/png", minimalPng))
        assertTrue(pngName.endsWith(".png"))
        assertEquals(MediaType.IMAGE_PNG, service.load(pngName).mediaType)

        val jpgName = service.store(MockMultipartFile("file", "pic.jpg", "image/jpeg", minimalJpeg))
        assertTrue(jpgName.endsWith(".jpg"))
        assertEquals(MediaType.IMAGE_JPEG, service.load(jpgName).mediaType)

        val webpName = service.store(MockMultipartFile("file", "pic.webp", "image/webp", minimalWebp))
        assertTrue(webpName.endsWith(".webp"))
        assertEquals(MediaType.parseMediaType("image/webp"), service.load(webpName).mediaType)

        service.delete(pngName)
        val notFound = assertThrows<ResponseStatusException> { service.load(pngName) }
        assertEquals(HttpStatus.NOT_FOUND, notFound.statusCode)
    }

    @Test
    fun `rejects non-image payload even if filename claims png`() {
        val service = ImageStorageService(tempDir.toString())
        val fake = MockMultipartFile("file", "evil.png", "image/png", "not an image".toByteArray())

        val ex = assertThrows<ResponseStatusException> { service.store(fake) }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun `rejects path traversal on load`() {
        val service = ImageStorageService(tempDir.toString())

        val ex = assertThrows<ResponseStatusException> { service.load("../application.yml") }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun `rejects files larger than 5 MB`() {
        val service = ImageStorageService(tempDir.toString())
        val oversized = ByteArray((5 * 1024 * 1024) + 1)
        minimalPng.copyInto(oversized)
        val file = MockMultipartFile("file", "huge.png", "image/png", oversized)

        val ex = assertThrows<ResponseStatusException> { service.store(file) }
        assertEquals(HttpStatus.CONTENT_TOO_LARGE, ex.statusCode)
    }
}
