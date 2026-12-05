package com.example.artist.repository;

import com.example.artist.model.ReferenceSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ReferenceSessionRepository extends JpaRepository<ReferenceSessionEntity, Long> {

    @Query("SELECT s FROM ReferenceSessionEntity s ORDER BY s.updatedAt DESC, s.id DESC")
    List<ReferenceSessionEntity> findAllOrdered();
}
