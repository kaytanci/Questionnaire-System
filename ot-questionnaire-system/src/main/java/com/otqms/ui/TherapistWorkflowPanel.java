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
        setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 4));
        questionnairePanel = new QuestionnaireWorkflowPanel(therapistService, this::refreshAssessmentViews);
        awaitingResponsePanel = new AwaitingResponsePanel(therapistService, this::refreshAssessmentViews);
        historyPanel = new AssessmentHistoryPanel(therapistService);

        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP);
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.addTab("Questionnaires", wrapTabContent(questionnairePanel));
        tabs.addTab("Awaiting response", wrapTabContent(awaitingResponsePanel));
        tabs.addTab("Assessment history", wrapTabContent(historyPanel));
        add(tabs, BorderLayout.CENTER);
    }

    private static JPanel wrapTabContent(JPanel content) {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        wrapper.add(content, BorderLayout.CENTER);
        return wrapper;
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