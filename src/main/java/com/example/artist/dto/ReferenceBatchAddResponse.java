package com.example.artist.dto;

public record ReferenceBatchAddResponse(
        ReferenceSessionSummaryResponse session,
        int added,
        int skipped
) {
}
