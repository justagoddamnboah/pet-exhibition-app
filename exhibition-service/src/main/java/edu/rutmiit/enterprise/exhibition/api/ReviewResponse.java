package edu.rutmiit.enterprise.exhibition.api;

import java.util.List;
import java.util.UUID;

public record ReviewResponse(UUID petId, Integer likesCount, List<String> comments, boolean degraded, String reason) {
    public ReviewResponse(UUID petId, Integer likesCount, List<String> comments) {
        this(petId, likesCount, comments, false, null);
    }
}