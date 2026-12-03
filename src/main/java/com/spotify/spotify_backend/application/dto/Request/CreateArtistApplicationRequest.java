package com.spotify.spotify_backend.application.dto.Request;
import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
public record CreateArtistApplicationRequest(@NotBlank String artistName, @NotBlank String bio, @NotNull MultipartFile profileImage) {}
