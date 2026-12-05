package com.example.artist.controller;

import com.example.artist.dto.ReferenceBatchAddRequest;
import com.example.artist.dto.ReferenceBatchAddResponse;
import com.example.artist.dto.ReferenceBatchRemoveRequest;
import com.example.artist.dto.ReferenceBatchRemoveResponse;
import com.example.artist.dto.ReferenceLayoutRequest;
import com.example.artist.dto.ReferenceSessionCreateRequest;
import com.example.artist.dto.ReferenceSessionRenameRequest;
import com.example.artist.dto.ReferenceSessionResponse;
import com.example.artist.dto.ReferenceSessionSummaryResponse;
import com.example.artist.service.ReferenceSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 参考台接口：成组管理临时参考图与画布布局，作为灵感板之外的独立模块。
 */
@RestController
@RequestMapping("/api/reference-sessions")
@RequiredArgsConstructor
public class ReferenceSessionController {

    private final ReferenceSessionService sessionService;

    @GetMapping
    public ResponseEntity<List<ReferenceSessionSummaryResponse>> list() {
        return ResponseEntity.ok(sessionService.listSessions());
    }

    @PostMapping
    public ResponseEntity<ReferenceSessionSummaryResponse> create(
            @RequestBody(required = false) ReferenceSessionCreateRequest request) {
        return ResponseEntity.ok(sessionService.create(request));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<ReferenceSessionResponse> get(@PathVariable Long sessionId) {
        return ResponseEntity.ok(sessionService.getSession(sessionId));
    }

    @PutMapping("/{sessionId}")
    public ResponseEntity<ReferenceSessionSummaryResponse> rename(
            @PathVariable Long sessionId,
            @RequestBody ReferenceSessionRenameRequest request) {
        return ResponseEntity.ok(sessionService.rename(sessionId, request));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> delete(@PathVariable Long sessionId) {
        sessionService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{sessionId}/images/batch")
    public ResponseEntity<ReferenceBatchAddResponse> addImages(
            @PathVariable Long sessionId,
            @RequestBody ReferenceBatchAddRequest request) {
        return ResponseEntity.ok(sessionService.addImages(sessionId, request.imageIds()));
    }

    @PostMapping("/{sessionId}/images/remove-batch")
    public ResponseEntity<ReferenceBatchRemoveResponse> removeImages(
            @PathVariable Long sessionId,
            @RequestBody ReferenceBatchRemoveRequest request) {
        return ResponseEntity.ok(sessionService.removeImages(sessionId, request.imageIds()));
    }

    @PutMapping("/{sessionId}/layout")
    public ResponseEntity<ReferenceSessionSummaryResponse> updateLayout(
            @PathVariable Long sessionId,
            @RequestBody ReferenceLayoutRequest request) {
        return ResponseEntity.ok(sessionService.updateLayout(sessionId, request));
    }
}
