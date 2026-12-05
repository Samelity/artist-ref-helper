package com.example.artist.repository;

import com.example.artist.model.ReferenceSessionImageEntity;
import com.example.artist.model.ReferenceSessionImageId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 参考台内图片：暂存列表按加入时间倒序，画布布局由前端整批回写。
 */
public interface ReferenceSessionImageRepository
        extends JpaRepository<ReferenceSessionImageEntity, ReferenceSessionImageId> {

    interface SessionImageCount {
        Long getSessionId();

        long getImageCount();
    }

    @Query("""
            SELECT rsi FROM ReferenceSessionImageEntity rsi JOIN FETCH rsi.image
            WHERE rsi.sessionId = :sessionId
            ORDER BY rsi.addedAt DESC, rsi.imageId DESC
            """)
    List<ReferenceSessionImageEntity> findOrderedBySessionId(@Param("sessionId") Long sessionId);

    @Query("""
            SELECT rsi.sessionId AS sessionId, COUNT(rsi) AS imageCount
            FROM ReferenceSessionImageEntity rsi
            WHERE rsi.sessionId IN :sessionIds
            GROUP BY rsi.sessionId
            """)
    List<SessionImageCount> countBySessionIds(@Param("sessionIds") Collection<Long> sessionIds);

    @Query("SELECT COUNT(rsi) FROM ReferenceSessionImageEntity rsi WHERE rsi.sessionId = :sessionId")
    long countBySessionId(@Param("sessionId") Long sessionId);

    @Query("SELECT rsi.imageId FROM ReferenceSessionImageEntity rsi WHERE rsi.sessionId = :sessionId")
    Set<Long> findImageIdsBySessionId(@Param("sessionId") Long sessionId);

    @Query("SELECT rsi FROM ReferenceSessionImageEntity rsi WHERE rsi.sessionId = :sessionId")
    List<ReferenceSessionImageEntity> findAllBySessionId(@Param("sessionId") Long sessionId);

    @Modifying
    @Query("""
            DELETE FROM ReferenceSessionImageEntity rsi
            WHERE rsi.sessionId = :sessionId AND rsi.imageId IN :imageIds
            """)
    int deleteBySessionIdAndImageIdIn(@Param("sessionId") Long sessionId,
                                      @Param("imageIds") Collection<Long> imageIds);

    @Modifying
    @Query("DELETE FROM ReferenceSessionImageEntity rsi WHERE rsi.sessionId = :sessionId")
    void deleteBySessionId(@Param("sessionId") Long sessionId);
}
