package com.example.artist.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record ReferenceSessionResponse(
        Long id,
        String name,
        List<ReferenceImageResponse> images,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        int imageCount
) {
    public record ReferenceImageResponse(
            Long id,
            Long faissId,
            String fileName,
            String filePath,
            String source,
            String sourceId,
            String sourceUrl,
            String photographer,
            Double x,
            Double y,
            Double width,
            Double height,
            Integer zIndex,
            Double scale,
            Double offsetX,
            Double offsetY
    ) {
    }
}
