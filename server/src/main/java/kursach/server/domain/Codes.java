package kursach.server.domain;

public final class Codes {
    private Codes() {
    }

    public enum RoleCode {
        ADMIN, ANALYST, OBSERVER;

        public String authority() {
            return "ROLE_" + name();
        }

        public String title() {
            return switch (this) {
                case ADMIN -> "Администратор";
                case ANALYST -> "Аналитик";
                case OBSERVER -> "Наблюдатель";
            };
        }
    }

    public enum ProcessStatus {
        ACTIVE, PAUSED, ARCHIVED
    }

    public enum SourceType {
        GENERATOR, API, MANUAL
    }

    public enum SourceStatus {
        ACTIVE, DISABLED
    }

    public enum ValueKind {
        DURATION, RATE, COUNT, RATIO
    }

    public enum AggregationType {
        AVG, SUM, MIN, MAX
    }

    public enum ProcessingStatus {
        STORED, ANALYZED, ANALYSIS_UNAVAILABLE
    }

    public enum Severity {
        WARNING, CRITICAL
    }

    public enum AnomalyStatus {
        NEW, IN_REVIEW, RESOLVED
    }

    public enum JobStatus {
        PENDING, RUNNING, COMPLETED, FAILED, UNAVAILABLE
    }
}
