package com.otqms.ui;

import com.otqms.model.ChildProfile;
import com.otqms.service.TherapistService;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.util.Objects;
import java.util.function.Consumer;

final class TherapistWorkflowPanel extends JPanel {
    private final QuestionnaireWorkflowPanel questionnairePanel;
    private final AwaitingResponsePanel awaitingResponsePanel;
    private final AssessmentHistoryPanel historyPanel;
    private final Consumer<ChildProfile> onImportedResponseChild;

    TherapistWorkflowPanel(TherapistService therapistService, Consumer<ChildProfile> onImportedResponseChild) {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 4));
        this.onImportedResponseChild = Objects.requireNonNull(onImportedResponseChild, "onImportedResponseChild");
        questionnairePanel = new QuestionnaireWorkflowPanel(therapistService, this::refreshAssessmentViews);
        awaitingResponsePanel = new AwaitingResponsePanel(therapistService, this::onResponseImported);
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

    private void onResponseImported(ChildProfile child) {
        onImportedResponseChild.accept(child);
        awaitingResponsePanel.refreshAssessments();
    }
}