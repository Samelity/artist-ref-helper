package com.example.artist.dto;

import java.util.List;

public record ReferenceLayoutRequest(List<LayoutItem> items) {

    public record LayoutItem(
            Long imageId,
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
