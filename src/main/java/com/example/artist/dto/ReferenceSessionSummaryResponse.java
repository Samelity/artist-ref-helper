package com.example.artist.dto;

import java.time.OffsetDateTime;

public record ReferenceSessionSummaryResponse(
        Long id,
        String name,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        int imageCount
) {
}
