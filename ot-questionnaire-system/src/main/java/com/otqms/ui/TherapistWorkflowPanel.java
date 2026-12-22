package com.otqms.ui;

import com.otqms.model.ChildProfile;
import com.otqms.service.TherapistService;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;

final class TherapistWorkflowPanel extends JPanel {
    private final QuestionnaireWorkflowPanel questionnairePanel;
    private final AwaitingResponsePanel awaitingResponsePanel;
    private final AssessmentHistoryPanel historyPanel;

    TherapistWorkflowPanel(TherapistService therapistService) {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
        questionnairePanel = new QuestionnaireWorkflowPanel(therapistService, this::refreshAssessmentViews);
        awaitingResponsePanel = new AwaitingResponsePanel(therapistService, this::refreshAssessmentViews);
        historyPanel = new AssessmentHistoryPanel(therapistService);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Questionnaires", questionnairePanel);
        tabs.addTab("Awaiting response", awaitingResponsePanel);
        tabs.addTab("Assessment history", historyPanel);
        add(tabs, BorderLayout.CENTER);
    }

    void setActiveChild(ChildProfile child) {
        questionnairePanel.setActiveChild(child);
        historyPanel.setActiveChild(child);
    }

    private void refreshAssessmentViews() {
        awaitingResponsePanel.refreshAssessments();
        historyPanel.refreshHistory();
    }
}
