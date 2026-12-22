package com.otqms.ui;

import com.otqms.model.AssessmentAssignment;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.ChildProfile;
import com.otqms.service.AssessmentDetails;
import com.otqms.service.TherapistService;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.event.ListSelectionEvent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

final class AssessmentHistoryPanel extends JPanel {
    private final TherapistService therapistService;
    private final JButton refreshButton = new JButton("Refresh history");
    private final JButton openDetailsButton = new JButton("Open completed assessment");
    private final JLabel childLabel = new JLabel("Select a child to view assessment history.");
    private final JLabel statusLabel = new JLabel(" ");
    private final DefaultListModel<AssessmentAssignment> assessmentListModel = new DefaultListModel<>();
    private final JList<AssessmentAssignment> assessmentList = new JList<>(assessmentListModel);
    private ChildProfile activeChild;
    private boolean refreshPending;
    private boolean refreshBusy;

    AssessmentHistoryPanel(TherapistService therapistService) {
        this.therapistService = therapistService;
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(buildToolbar(), BorderLayout.NORTH);
        assessmentList.setCellRenderer(new AssessmentRenderer());
        assessmentList.addListSelectionListener(this::updateDetailsButton);
        assessmentList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && openDetailsButton.isEnabled()) {
                    openSelectedDetails();
                }
            }
        });
        add(new JScrollPane(assessmentList), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
        refreshButton.addActionListener(event -> refreshHistory());
        openDetailsButton.addActionListener(event -> openSelectedDetails());
        updateDetailsButton(null);
    }

    void setActiveChild(ChildProfile child) {
        activeChild = child;
        childLabel.setText(child == null
                ? "Select a child to view assessment history."
                : "Assessment history for: " + child.getFullName());
        if (!refreshBusy) {
            refreshButton.setEnabled(child != null);
        }
        if (child == null) {
            assessmentListModel.clear();
            statusLabel.setText(" ");
        } else {
            refreshHistory();
        }
        updateDetailsButton(null);
    }

    void refreshHistory() {
        if (activeChild == null) {
            return;
        }
        if (refreshBusy) {
            refreshPending = true;
            return;
        }
        refreshBusy = true;
        refreshButton.setEnabled(false);
        long childId = activeChild.getId();
        SwingWorkerRunner.run(this, refreshButton, statusLabel, "Refresh assessment history",
                "Loading assessment history...", "Assessment history loaded",
                () -> therapistService.getChildAssessmentHistory(childId),
                assessments -> {
                    if (activeChild != null && activeChild.getId() == childId) {
                        setAssessments(assessments);
                    }
                }, this::runPendingRefresh);
    }

    private JPanel buildToolbar() {
        JPanel toolbar = new JPanel(new BorderLayout(8, 8));
        toolbar.add(childLabel, BorderLayout.WEST);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.add(refreshButton);
        actions.add(openDetailsButton);
        toolbar.add(actions, BorderLayout.EAST);
        return toolbar;
    }

    private void setAssessments(List<AssessmentAssignment> assessments) {
        assessmentListModel.clear();
        assessments.forEach(assessmentListModel::addElement);
        updateDetailsButton(null);
    }

    private void openSelectedDetails() {
        AssessmentAssignment selected = assessmentList.getSelectedValue();
        if (selected == null) {
            return;
        }
        if (selected.getStatus() != AssessmentStatus.COMPLETED) {
            statusLabel.setText("Details are available after a response is completed.");
            return;
        }
        SwingWorkerRunner.run(this, openDetailsButton, statusLabel, "Open assessment details",
                "Loading questions and answers...", "Assessment details loaded",
                () -> therapistService.getCompletedAssessmentDetails(selected.getAssessmentId()),
                this::showDetails, () -> updateDetailsButton(null));
    }

    private void showDetails(AssessmentDetails details) {
        AssessmentDetailsDialog dialog = new AssessmentDetailsDialog(
                javax.swing.SwingUtilities.getWindowAncestor(this), details);
        dialog.setVisible(true);
    }

    private void updateDetailsButton(ListSelectionEvent event) {
        AssessmentAssignment selected = assessmentList.getSelectedValue();
        openDetailsButton.setEnabled(selected != null && selected.getStatus() == AssessmentStatus.COMPLETED);
    }

    private void runPendingRefresh() {
        refreshBusy = false;
        refreshButton.setEnabled(activeChild != null);
        if (refreshPending) {
            refreshPending = false;
            refreshHistory();
        }
    }

    private static class AssessmentRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                                                      boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof AssessmentAssignment assessment) {
                setText(assessment.getAssessmentId() + "  —  " + assessment.getStatus()
                        + "  —  " + assessment.getAssignedAt());
            }
            return this;
        }
    }
}
