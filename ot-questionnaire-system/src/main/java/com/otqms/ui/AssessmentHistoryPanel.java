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
import javax.swing.SwingConstants;
import javax.swing.event.ListSelectionEvent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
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
    private String childContextText = "Select a child to view assessment history.";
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
        setChildContext(child == null
                ? "Select a child to view assessment history."
                : "Assessment history for: " + child.getFullName());
        refreshButton.setEnabled(child != null && !refreshBusy);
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
        JPanel toolbar = new JPanel(new BorderLayout(8, 6));
        childLabel.setHorizontalAlignment(SwingConstants.LEADING);
        childLabel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                updateChildContextLabel();
            }
        });
        toolbar.add(childLabel, BorderLayout.NORTH);
        JPanel actions = new JPanel(new GridLayout(0, 1, 4, 4));
        actions.add(refreshButton);
        actions.add(openDetailsButton);
        toolbar.add(actions, BorderLayout.CENTER);
        return toolbar;
    }

    private void setChildContext(String text) {
        childContextText = text;
        childLabel.setToolTipText(text);
        updateChildContextLabel();
    }

    private void updateChildContextLabel() {
        int availableWidth = childLabel.getWidth();
        if (availableWidth <= 0) {
            childLabel.setText(childContextText);
            return;
        }
        FontMetrics metrics = childLabel.getFontMetrics(childLabel.getFont());
        childLabel.setText(truncate(childContextText, availableWidth, metrics));
    }

    private static String truncate(String text, int availableWidth, FontMetrics metrics) {
        if (metrics.stringWidth(text) <= availableWidth) {
            return text;
        }
        String ellipsis = "...";
        int textWidth = availableWidth - metrics.stringWidth(ellipsis);
        if (textWidth <= 0) {
            int dotWidth = Math.max(metrics.charWidth('.'), 1);
            return ".".repeat(Math.min(3, availableWidth / dotWidth));
        }
        int end = text.length();
        while (end > 0 && metrics.stringWidth(text.substring(0, end)) > textWidth) {
            end--;
        }
        return text.substring(0, end).stripTrailing() + ellipsis;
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
