package com.example.artist.dto;

import java.util.List;

public record ReferenceBatchAddRequest(List<Long> imageIds) {
}
