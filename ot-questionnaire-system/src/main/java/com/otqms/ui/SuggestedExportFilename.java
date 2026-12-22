package com.otqms.ui;

final class SuggestedExportFilename {
    private SuggestedExportFilename() {
    }

    static String assessment(String childName, String questionnaireTitle) {
        return sanitizeSegment(childName, "child") + "_"
                + sanitizeSegment(questionnaireTitle, "questionnaire") + "_assessment.json";
    }

    static String response(String childName, String assessmentId) {
        String shortId;
        if (assessmentId == null || assessmentId.isBlank()) {
            shortId = "assessment";
        } else {
            shortId = sanitizeSegment(assessmentId, "assessment");
            if (shortId.length() > 8) {
                shortId = shortId.substring(0, 8);
            }
        }
        return sanitizeSegment(childName, "child") + "_" + shortId + "_response.json";
    }

    private static String sanitizeSegment(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String sanitized = value.strip()
                .replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]+", "_")
                .replaceAll("\\s+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[._]+|[._]+$", "");
        return sanitized.isBlank() ? fallback : sanitized;
    }
}
