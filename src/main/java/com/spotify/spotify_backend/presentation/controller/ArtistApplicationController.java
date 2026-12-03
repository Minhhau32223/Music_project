package com.spotify.spotify_backend.presentation.controller;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.spotify.spotify_backend.application.dto.Request.CreateArtistApplicationRequest;
import com.spotify.spotify_backend.application.dto.Response.ArtistApplicationResponse;
import com.spotify.spotify_backend.application.usecase.usecaseimpl.ArtistApplicationService;
import jakarta.validation.Valid; import lombok.RequiredArgsConstructor; import org.springframework.http.MediaType;
@RestController @RequestMapping("/api/artist-applications") @RequiredArgsConstructor
public class ArtistApplicationController {
 private final ArtistApplicationService service;
 @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public ArtistApplicationResponse apply(Authentication authentication,@Valid @ModelAttribute CreateArtistApplicationRequest request){return service.apply((Long)authentication.getPrincipal(),request);}
 @GetMapping("/me") public List<ArtistApplicationResponse> mine(Authentication authentication){return service.mine((Long)authentication.getPrincipal());}
}
