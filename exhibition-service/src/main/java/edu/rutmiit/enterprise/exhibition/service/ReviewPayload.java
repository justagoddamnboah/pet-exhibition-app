package edu.rutmiit.enterprise.exhibition.service;

import java.util.List;
import java.util.UUID;

public record ReviewPayload(UUID petId, Integer likesCount, List<String> comments) {
    public ReviewPayload {
        if (petId == null || likesCount == null || comments == null) {
            throw new IllegalArgumentException("Неполный ответ отзывов");
        }
        if (likesCount < 0) {
            throw new IllegalArgumentException("Количество лайков не может быть отрицательным");
        }
        comments = List.copyOf(comments);
    }
}