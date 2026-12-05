package com.example.artist.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * reference_session_image 的复合主键，字段名与类型必须和实体里的 @Id 字段一致。
 */
public class ReferenceSessionImageId implements Serializable {

    private Long sessionId;
    private Long imageId;

    public ReferenceSessionImageId() {
    }

    public ReferenceSessionImageId(Long sessionId, Long imageId) {
        this.sessionId = sessionId;
        this.imageId = imageId;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public void setSessionId(Long sessionId) {
        this.sessionId = sessionId;
    }

    public Long getImageId() {
        return imageId;
    }

    public void setImageId(Long imageId) {
        this.imageId = imageId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ReferenceSessionImageId other)) {
            return false;
        }
        return Objects.equals(sessionId, other.sessionId) && Objects.equals(imageId, other.imageId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sessionId, imageId);
    }
}
