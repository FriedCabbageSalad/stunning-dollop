package com.example.platform.inventory_service.messaging;

public record ProcessingResult(Status status, String reason) {

    public enum Status { RESERVED, REJECTED, DUPLICATE, IGNORED }

    static ProcessingResult reserved() {
        return new ProcessingResult(Status.RESERVED, null);
    }

    static ProcessingResult rejected(String reason) {
        return new ProcessingResult(Status.REJECTED, reason);
    }

    static ProcessingResult duplicate() {
        return new ProcessingResult(Status.DUPLICATE, null);
    }

    static ProcessingResult ignored(String reason) {
        return new ProcessingResult(Status.IGNORED, reason);
    }
}