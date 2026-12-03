package com.spotify.spotify_backend.application.dto.Request;

import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.constraints.NotBlank;

public record UpdateArtistSongRequest(
        @NotBlank String name,
        MultipartFile file,
        MultipartFile image,
        @NotBlank String lyrics,
        @NotBlank String duration,
        Long albumId) {}
