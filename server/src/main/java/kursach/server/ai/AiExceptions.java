package kursach.server.ai;

public final class AiExceptions {
    private AiExceptions() {
    }

    public static class AiUnavailableException extends RuntimeException {
        public AiUnavailableException(String message) {
            super(message);
        }
    }

    public static class AiRejectedException extends RuntimeException {
        public AiRejectedException(String message) {
            super(message);
        }
    }
}
