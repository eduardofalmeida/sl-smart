package com.slsmart.media.controller;

import com.slsmart.media.service.MediaService;
import com.slsmart.shared.exception.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/media")
@Tag(name = "Mídia pública", description = "Imagens de produtos e logos (conteúdo público do cardápio)")
public class PublicMediaController {

    private final MediaService mediaService;

    public PublicMediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @GetMapping("/{fileName:.+}")
    @Operation(summary = "Obter imagem", description = "Os nomes são imutáveis: a resposta pode ficar em cache por um ano.")
    public ResponseEntity<byte[]> get(@PathVariable String fileName) {
        return mediaService.read(fileName)
                .map(object -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(object.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(object.content()))
                .orElseThrow(() -> new ResourceNotFoundException("Imagem"));
    }
}
