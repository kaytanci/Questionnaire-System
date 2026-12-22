package com.otqms.ui;

import com.otqms.model.AssessmentAssignment;
import com.otqms.model.ChildProfile;
import com.otqms.service.TherapistService;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

final class AwaitingResponsePanel extends JPanel {
    private final TherapistService therapistService;
    private final Consumer<ChildProfile> onResponseImported;
    private final JButton refreshButton = new JButton("Refresh");
    private final JButton importResponseButton = new JButton("Import response JSON...");
    private final JLabel statusLabel = new JLabel(" ");
    private final DefaultListModel<AssessmentAssignment> assessmentListModel = new DefaultListModel<>();
    private final JList<AssessmentAssignment> assessmentList = new JList<>(assessmentListModel);
    private boolean refreshPending;

    AwaitingResponsePanel(TherapistService therapistService, Consumer<ChildProfile> onResponseImported) {
        this.therapistService = therapistService;
        this.onResponseImported = onResponseImported;
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(buildToolbar(), BorderLayout.NORTH);
        assessmentList.setCellRenderer(new AssessmentRenderer());
        add(new JScrollPane(assessmentList), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
        refreshButton.addActionListener(event -> refreshAssessments());
        importResponseButton.addActionListener(event -> chooseResponseFile());
        refreshAssessments();
    }

    void refreshAssessments() {
        if (!refreshButton.isEnabled()) {
            refreshPending = true;
            return;
        }
        SwingWorkerRunner.run(this, refreshButton, statusLabel, "Refresh awaiting responses",
                "Loading assessments...", "Assessments loaded", therapistService::findAssessmentsAwaitingResponse,
                this::setAssessments, this::runPendingRefresh);
    }

    private JPanel buildToolbar() {
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        toolbar.add(refreshButton);
        toolbar.add(importResponseButton);
        return toolbar;
    }

    private void chooseResponseFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select a returned response JSON file");
        chooser.setFileFilter(new FileNameExtensionFilter("JSON files", "json"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path responsePath = chooser.getSelectedFile().toPath();
        SwingWorkerRunner.run(this, importResponseButton, statusLabel, "Import response",
                "Validating and importing response...", "Response imported",
                () -> {
                    AssessmentAssignment assessment = therapistService.importResponse(responsePath);
                    ChildProfile child = therapistService.getCompletedAssessmentDetails(
                            assessment.getAssessmentId()).child();
                    return new ImportedResponse(assessment, child);
                },
                imported -> {
                    statusLabel.setText("Completed assessment " + imported.assessment().getAssessmentId());
                    onResponseImported.accept(imported.child());
                },
                () -> {
                });
    }

    private void setAssessments(List<AssessmentAssignment> assessments) {
        assessmentListModel.clear();
        assessments.forEach(assessmentListModel::addElement);
    }

    private void runPendingRefresh() {
        if (refreshPending) {
            refreshPending = false;
            refreshAssessments();
        }
    }

    private record ImportedResponse(AssessmentAssignment assessment, ChildProfile child) {
    }

    private static class AssessmentRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                                                      boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof AssessmentAssignment assessment) {
                setText(assessment.getAssessmentId() + "  —  Assigned "
                        + assessment.getAssignedAt() + "  —  " + assessment.getStatus());
            }
            return this;
        }
    }
}
