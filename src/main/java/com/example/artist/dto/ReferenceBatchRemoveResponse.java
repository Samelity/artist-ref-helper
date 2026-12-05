package com.example.artist.dto;

public record ReferenceBatchRemoveResponse(
        ReferenceSessionSummaryResponse session,
        int removed
) {
}
