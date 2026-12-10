package hu.receptesch.storage

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.core.io.Resource
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration

@RestController
@RequestMapping("/api/uploads")
@Tag(name = "Uploads", description = "Publicly served uploaded recipe cover photos")
class UploadController(
    private val imageStorageService: ImageStorageService,
) {

    @GetMapping("/{filename:.+}")
    @Operation(summary = "Fetch an uploaded recipe cover image by filename")
    fun getImage(@PathVariable filename: String): ResponseEntity<Resource> {
        val loaded = imageStorageService.load(filename)
        return ResponseEntity.ok()
            .contentType(loaded.mediaType)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
            .body(loaded.resource)
    }
}
