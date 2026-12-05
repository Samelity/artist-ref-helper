package com.example.artist.service;

import com.example.artist.dto.ReferenceBatchAddResponse;
import com.example.artist.dto.ReferenceBatchRemoveResponse;
import com.example.artist.dto.ReferenceLayoutRequest;
import com.example.artist.dto.ReferenceSessionCreateRequest;
import com.example.artist.dto.ReferenceSessionRenameRequest;
import com.example.artist.dto.ReferenceSessionResponse;
import com.example.artist.dto.ReferenceSessionSummaryResponse;
import com.example.artist.model.ImageEntity;
import com.example.artist.model.ReferenceSessionEntity;
import com.example.artist.model.ReferenceSessionImageEntity;
import com.example.artist.repository.ImageRepository;
import com.example.artist.repository.ReferenceSessionImageRepository;
import com.example.artist.repository.ReferenceSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 参考台服务：管理成组的暂存参考图、历史记录与画布布局。
 */
@Slf4j
@Service
public class ReferenceSessionService {

    private static final int NAME_MAX_LENGTH = 60;
    private static final String DEFAULT_NAME = "未命名参考台";
    private static final double MIN_IMAGE_SCALE = 0.25;
    private static final double MAX_IMAGE_SCALE = 8.0;

    private final ReferenceSessionRepository sessionRepository;
    private final ReferenceSessionImageRepository itemRepository;
    private final ImageRepository imageRepository;
    private final int maxImages;

    public ReferenceSessionService(
            ReferenceSessionRepository sessionRepository,
            ReferenceSessionImageRepository itemRepository,
            ImageRepository imageRepository,
            @Value("${reference.session.max-images}") int maxImages) {
        this.sessionRepository = sessionRepository;
        this.itemRepository = itemRepository;
        this.imageRepository = imageRepository;
        this.maxImages = maxImages;
    }

    @Transactional
    public ReferenceSessionSummaryResponse create(ReferenceSessionCreateRequest request) {
        ReferenceSessionEntity session = new ReferenceSessionEntity();
        session.setName(normalizeName(request == null ? null : request.name()));
        ReferenceSessionEntity saved = sessionRepository.save(session);
        log.info("Created reference session {} ({})", saved.getId(), saved.getName());
        return toSummary(saved, 0);
    }

    public List<ReferenceSessionSummaryResponse> listSessions() {
        List<ReferenceSessionEntity> sessions = sessionRepository.findAllOrdered();
        if (sessions.isEmpty()) {
            return List.of();
        }
        List<Long> sessionIds = sessions.stream().map(ReferenceSessionEntity::getId).toList();
        Map<Long, Integer> counts = new HashMap<>();
        for (ReferenceSessionImageRepository.SessionImageCount row
                : itemRepository.countBySessionIds(sessionIds)) {
            counts.put(row.getSessionId(), Math.toIntExact(row.getImageCount()));
        }
        return sessions.stream()
                .map(session -> toSummary(session, counts.getOrDefault(session.getId(), 0)))
                .toList();
    }

    public ReferenceSessionResponse getSession(Long sessionId) {
        ReferenceSessionEntity session = requireSession(sessionId);
        return toResponse(session, itemRepository.findOrderedBySessionId(sessionId));
    }

    @Transactional
    public ReferenceSessionSummaryResponse rename(Long sessionId, ReferenceSessionRenameRequest request) {
        ReferenceSessionEntity session = requireSession(sessionId);
        session.setName(normalizeName(request == null ? null : request.name()));
        touch(session);
        return toSummary(session, Math.toIntExact(itemRepository.countBySessionId(sessionId)));
    }

    @Transactional
    public void deleteSession(Long sessionId) {
        requireSession(sessionId);
        // reference_session_image 对 reference_session 有外键约束，必须先删关联再删会话
        itemRepository.deleteBySessionId(sessionId);
        sessionRepository.deleteById(sessionId);
        log.info("Deleted reference session {}", sessionId);
    }

    @Transactional
    public ReferenceBatchAddResponse addImages(Long sessionId, List<Long> imageIds) {
        Set<Long> uniqueIds = uniqueIds(imageIds);
        ReferenceSessionEntity session = requireSession(sessionId);
        Set<Long> existingIds = itemRepository.findImageIdsBySessionId(sessionId);

        List<ReferenceSessionImageEntity> toAdd = new ArrayList<>();
        for (ImageEntity image : imageRepository.findAllById(uniqueIds)) {
            if (existingIds.add(image.getId())) {
                toAdd.add(new ReferenceSessionImageEntity(sessionId, image.getId()));
            }
        }
        if (existingIds.size() > maxImages) {
            throw new IllegalArgumentException("单个参考台最多添加 " + maxImages + " 张图片");
        }
        if (!toAdd.isEmpty()) {
            itemRepository.saveAll(toAdd);
        }

        int added = toAdd.size();
        int skipped = uniqueIds.size() - added;
        touch(session);
        log.info("Batch add to reference session {}: requested={}, added={}, skipped={}",
                sessionId, uniqueIds.size(), added, skipped);
        return new ReferenceBatchAddResponse(toSummary(session, existingIds.size()), added, skipped);
    }

    @Transactional
    public ReferenceBatchRemoveResponse removeImages(Long sessionId, List<Long> imageIds) {
        Set<Long> uniqueIds = uniqueIds(imageIds);
        ReferenceSessionEntity session = requireSession(sessionId);
        int removed = itemRepository.deleteBySessionIdAndImageIdIn(sessionId, uniqueIds);
        touch(session);
        log.info("Batch remove from reference session {}: requested={}, removed={}",
                sessionId, uniqueIds.size(), removed);
        return new ReferenceBatchRemoveResponse(
                toSummary(session, Math.toIntExact(itemRepository.countBySessionId(sessionId))),
                removed);
    }

    @Transactional
    public ReferenceSessionSummaryResponse updateLayout(Long sessionId, ReferenceLayoutRequest request) {
        ReferenceSessionEntity session = requireSession(sessionId);
        List<ReferenceSessionImageEntity> rows = itemRepository.findAllBySessionId(sessionId);
        if (request != null && request.items() != null && !request.items().isEmpty()) {
            Map<Long, ReferenceSessionImageEntity> byImageId = new HashMap<>();
            for (ReferenceSessionImageEntity row : rows) {
                byImageId.put(row.getImageId(), row);
            }
            List<ReferenceSessionImageEntity> changed = new ArrayList<>();
            for (ReferenceLayoutRequest.LayoutItem item : request.items()) {
                if (item == null || item.imageId() == null) {
                    continue;
                }
                ReferenceSessionImageEntity row = byImageId.get(item.imageId());
                if (row == null) {
                    continue;
                }
                if (item.x() != null) {
                    row.setX(Math.max(0, item.x()));
                }
                if (item.y() != null) {
                    row.setY(Math.max(0, item.y()));
                }
                if (item.width() != null) {
                    row.setWidth(Math.max(40, item.width()));
                }
                if (item.height() != null) {
                    row.setHeight(Math.max(40, item.height()));
                }
                if (item.zIndex() != null) {
                    row.setZIndex(item.zIndex());
                }
                if (item.scale() != null) {
                    row.setScale(clamp(item.scale(), MIN_IMAGE_SCALE, MAX_IMAGE_SCALE));
                }
                double scale = row.getScale() == null ? 1.0 : row.getScale();
                if (item.offsetX() != null) {
                    double limitX = Math.max(40, row.getWidth() == null ? 0 : row.getWidth()) * scale;
                    row.setOffsetX(clamp(item.offsetX(), -limitX, limitX));
                }
                if (item.offsetY() != null) {
                    double limitY = Math.max(40, row.getHeight() == null ? 0 : row.getHeight()) * scale;
                    row.setOffsetY(clamp(item.offsetY(), -limitY, limitY));
                }
                changed.add(row);
            }
            if (!changed.isEmpty()) {
                itemRepository.saveAll(changed);
            }
        }
        touch(session);
        return toSummary(session, rows.size());
    }

    private Set<Long> uniqueIds(List<Long> imageIds) {
        if (imageIds == null || imageIds.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一张图片");
        }
        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Long imageId : imageIds) {
            if (imageId != null) {
                uniqueIds.add(imageId);
            }
        }
        if (uniqueIds.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一张图片");
        }
        return uniqueIds;
    }

    private ReferenceSessionEntity requireSession(Long sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("参考台不存在: " + sessionId));
    }

    private void touch(ReferenceSessionEntity session) {
        session.setUpdatedAt(OffsetDateTime.now());
        sessionRepository.save(session);
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }

    private String normalizeName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            return DEFAULT_NAME;
        }
        return trimmed.length() > NAME_MAX_LENGTH ? trimmed.substring(0, NAME_MAX_LENGTH) : trimmed;
    }

    private ReferenceSessionSummaryResponse toSummary(ReferenceSessionEntity session, int imageCount) {
        return new ReferenceSessionSummaryResponse(
                session.getId(),
                session.getName(),
                session.getCreatedAt(),
                session.getUpdatedAt(),
                imageCount
        );
    }

    private ReferenceSessionResponse toResponse(ReferenceSessionEntity session,
                                                List<ReferenceSessionImageEntity> items) {
        List<ReferenceSessionResponse.ReferenceImageResponse> images = items.stream()
                .map(item -> {
                    ImageEntity img = item.getImage();
                    return new ReferenceSessionResponse.ReferenceImageResponse(
                            img.getId(),
                            img.getFaissId(),
                            img.getFileName(),
                            img.getFilePath(),
                            img.getSource(),
                            img.getSourceId(),
                            img.getSourceUrl(),
                            img.getPhotographer(),
                            item.getX(),
                            item.getY(),
                            item.getWidth(),
                            item.getHeight(),
                            item.getZIndex(),
                            item.getScale(),
                            item.getOffsetX(),
                            item.getOffsetY()
                    );
                })
                .toList();

        return new ReferenceSessionResponse(
                session.getId(),
                session.getName(),
                images,
                session.getCreatedAt(),
                session.getUpdatedAt(),
                images.size()
        );
    }
}
