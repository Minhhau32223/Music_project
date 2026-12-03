package com.spotify.spotify_backend.application.dto.Request;

import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.constraints.NotBlank;

public record CreateArtistSongRequest(
        @NotBlank String name,
        @NotNull MultipartFile file,
        @NotNull MultipartFile image,
        @NotBlank String lyrics,
        @NotBlank String duration,
        Long albumId) {}
