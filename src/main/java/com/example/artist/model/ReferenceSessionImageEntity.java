package com.example.artist.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.domain.Persistable;

import java.time.OffsetDateTime;

/**
 * 参考台与图片的关联行，同时保存画布上的位置与层级。
 * 位置字段在图片刚加入、尚未在画布上摆放时为 null，由前端首次铺开时补全。
 */
@Entity
@Table(name = "reference_session_image")
@IdClass(ReferenceSessionImageId.class)
@Getter
@Setter
@NoArgsConstructor
public class ReferenceSessionImageEntity implements Persistable<ReferenceSessionImageId> {

    @Id
    @Column(name = "session_id", updatable = false)
    private Long sessionId;

    @Id
    @Column(name = "image_id", updatable = false)
    private Long imageId;

    @Column(name = "x")
    private Double x;

    @Column(name = "y")
    private Double y;

    @Column(name = "width")
    private Double width;

    @Column(name = "height")
    private Double height;

    @Column(name = "z_index")
    private Integer zIndex;

    /** 框内图片自身的缩放比例，1 表示按 contain 铺满。 */
    @Column(name = "image_scale")
    private Double scale;

    /** 放大后图片相对框中心的平移量（像素）。 */
    @Column(name = "image_offset_x")
    private Double offsetX;

    @Column(name = "image_offset_y")
    private Double offsetY;

    @CreationTimestamp
    @Column(name = "added_at", nullable = false, updatable = false)
    private OffsetDateTime addedAt;

    /** 只读：外键值由 imageId 写入，这里仅供查询取图片信息。 */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "image_id", insertable = false, updatable = false)
    private ImageEntity image;

    public ReferenceSessionImageEntity(Long sessionId, Long imageId) {
        this.sessionId = sessionId;
        this.imageId = imageId;
    }

    @Override
    public ReferenceSessionImageId getId() {
        return new ReferenceSessionImageId(sessionId, imageId);
    }

    /** 复合主键永不为空，用 added_at 是否为空区分新增与已入库的关联行。 */
    @Override
    public boolean isNew() {
        return addedAt == null;
    }
}
