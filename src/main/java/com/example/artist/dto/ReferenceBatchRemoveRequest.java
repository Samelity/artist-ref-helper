package com.example.artist.dto;

import java.util.List;

public record ReferenceBatchRemoveRequest(List<Long> imageIds) {
}
