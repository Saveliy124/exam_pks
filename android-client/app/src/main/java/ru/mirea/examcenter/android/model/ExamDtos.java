package ru.mirea.examcenter.android.model;

import java.util.*;

public final class ExamDtos {
    private ExamDtos() {}

    public record Page<T>(
            List<T> content, int page, int totalPages, long totalElements, boolean last) {}

    public record Login(String email, String password, String clientType) {}

    public record Refresh(String refreshToken) {}

    public record Password(String currentPassword, String newPassword) {}

    public record Session(String accessToken, String refreshToken, User user) {}

    public record User(
            String id,
            String displayName,
            String email,
            Set<String> roles,
            boolean passwordChangeRequired,
            boolean enabled,
            long version) {
        public boolean admin() {
            return roles.contains("ADMIN");
        }

        public boolean editor() {
            return admin() || roles.contains("OPERATOR");
        }
    }

    public record UserInput(
            String email,
            String displayName,
            Set<String> roles,
            Boolean enabled,
            String temporaryPassword,
            Long version) {}

    public record Audit(
            String actorEmail,
            String eventType,
            String summary,
            String correlationId,
            String occurredAt,
            String entityType,
            String entityId) {}

    public record Discipline(String id, String code, String name, boolean active, Long version) {
        @Override
        public String toString() {
            return code + " · " + name;
        }
    }

    public record Applicant(
            String id, String fullName, String email, String phone, String status, Long version) {}

    public record Examiner(
            String id,
            String fullName,
            String email,
            String subject,
            String status,
            Long version) {}

    public record ApplicationInput(
            String externalId,
            String applicantId,
            String disciplineId,
            String scheduledAt,
            String status,
            Integer score,
            int preparationPercent,
            boolean documentsVerified,
            Set<String> tags,
            Long version) {}

    public record ExamApplication(
            String id,
            String externalId,
            String applicantId,
            String applicantName,
            String disciplineId,
            String disciplineName,
            String disciplineCode,
            String scheduledAt,
            String status,
            Integer score,
            int preparationPercent,
            boolean documentsVerified,
            String riskLevel,
            boolean archived,
            Set<String> tags,
            long version) {}

    public record Note(
            String id,
            String authorId,
            String authorName,
            String body,
            boolean pinned,
            String createdAt,
            String updatedAt,
            long version) {}

    public record NoteInput(String body, boolean pinned, Long version) {}

    public record Bulk(
            List<String> ids,
            String action,
            Map<String, Long> versions,
            String status,
            Integer score,
            String tag) {}

    public record Failure(String id, String message) {}

    public record BulkResult(List<String> successful, List<Failure> errors) {}

    public record Count(String name, long count) {}

    public record Summary(
            long total,
            long active,
            long archived,
            long documentsVerified,
            Double averagePreparation,
            List<Count> byDiscipline,
            List<Count> byStatus,
            List<Count> byRisk) {}

    public record Issue(long row, String message) {}

    public record Preview(String previewId, int validRows, int errorRows, List<Issue> errors) {
        public boolean canApply() {
            return previewId != null && validRows > 0 && errorRows == 0;
        }
    }

    public record ImportResult(int created, int updated, int failed, List<Issue> errors) {}

    public record ErrorBody(String message, Map<String, String> validationErrors) {}
}
