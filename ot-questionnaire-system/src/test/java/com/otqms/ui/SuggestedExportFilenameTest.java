package com.otqms.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SuggestedExportFilenameTest {
    @Test
    void createsSanitizedAssessmentFilenameWithChildAndQuestionnaire() {
        assertEquals("Jane_Doe_Daily_Living_assessment.json",
                SuggestedExportFilename.assessment("Jane Doe", "Daily: Living?"));
    }

    @Test
    void createsResponseFilenameWithChildAndShortAssessmentId() {
        assertEquals("Jane_Doe_a1b2c3d4_response.json",
                SuggestedExportFilename.response("Jane Doe", "a1b2c3d4-1234-5678"));
    }

    @Test
    void fallsBackWhenChildNameOrQuestionnaireTitleIsMissingOrUnsafe() {
        assertEquals("child_questionnaire_assessment.json",
                SuggestedExportFilename.assessment(" /:*? ", null));
        assertEquals("child_assessment_response.json",
                SuggestedExportFilename.response("  ", null));
    }
}
