package hu.receptesch.storage

import org.springframework.beans.factory.annotation.Value
import org.springframework.core.io.Resource
import org.springframework.core.io.UrlResource
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID

data class LoadedImage(
    val resource: Resource,
    val mediaType: MediaType,
)

@Service
class ImageStorageService(
    @Value("\${receptesch.upload-dir:./data/uploads}")
    uploadDir: String,
) {
    private val rootDir: Path = Paths.get(uploadDir).toAbsolutePath().normalize()

    companion object {
        const val MAX_SIZE_BYTES: Long = 5L * 1024 * 1024
        private val SAFE_FILENAME = Regex("^[a-fA-F0-9-]+\\.(jpg|png|webp)$")
    }

    fun store(file: MultipartFile): String {
        if (file.isEmpty) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "A feltöltött fájl üres.")
        }
        if (file.size > MAX_SIZE_BYTES) {
            throw ResponseStatusException(
                HttpStatus.CONTENT_TOO_LARGE,
                "A kép mérete legfeljebb 5 MB lehet.",
            )
        }

        val bytes = file.bytes
        val ext = detectImageExtension(bytes)
            ?: throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Csak JPEG, PNG vagy WebP képek tölthetők fel.",
            )

        Files.createDirectories(rootDir)
        val filename = "${UUID.randomUUID()}.$ext"
        val target = rootDir.resolve(filename).normalize()
        Files.write(target, bytes)
        return filename
    }

    fun load(filename: String): LoadedImage {
        if (!SAFE_FILENAME.matches(filename)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Érvénytelen fájlnév.")
        }
        val path = rootDir.resolve(filename).normalize()
        if (!path.startsWith(rootDir) || !Files.exists(path) || !Files.isRegularFile(path)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "A kép nem található.")
        }
        val mediaType = when {
            filename.endsWith(".jpg") -> MediaType.IMAGE_JPEG
            filename.endsWith(".png") -> MediaType.IMAGE_PNG
            filename.endsWith(".webp") -> MediaType.parseMediaType("image/webp")
            else -> MediaType.APPLICATION_OCTET_STREAM
        }
        return LoadedImage(resource = UrlResource(path.toUri()), mediaType = mediaType)
    }

    fun copy(filename: String?): String? {
        if (filename.isNullOrBlank() || !SAFE_FILENAME.matches(filename)) return null
        val source = rootDir.resolve(filename).normalize()
        if (!source.startsWith(rootDir) || !Files.exists(source) || !Files.isRegularFile(source)) {
            return null
        }
        val ext = filename.substringAfterLast('.')
        val copyName = "${UUID.randomUUID()}.$ext"
        val target = rootDir.resolve(copyName).normalize()
        Files.copy(source, target)
        return copyName
    }

    fun delete(filename: String?) {
        if (filename.isNullOrBlank() || !SAFE_FILENAME.matches(filename)) return
        val path = rootDir.resolve(filename).normalize()
        if (path.startsWith(rootDir)) {
            Files.deleteIfExists(path)
        }
    }

    fun toPublicUrl(filename: String?): String? =
        filename?.takeIf { it.isNotBlank() }?.let { "/api/uploads/$it" }

    private fun detectImageExtension(bytes: ByteArray): String? {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "jpg"
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return "png"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return "webp"
        }
        return null
    }
}
