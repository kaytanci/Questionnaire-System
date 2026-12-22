package com.otqms.ui;

import com.otqms.model.AssessmentAssignment;
import com.otqms.model.ChildProfile;
import com.otqms.model.Questionnaire;
import com.otqms.service.QuestionnaireReview;
import com.otqms.service.TherapistService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

final class QuestionnaireWorkflowPanel extends JPanel {
    private final TherapistService therapistService;
    private final Runnable onAssessmentChanged;
    private final JButton importPdfButton = new JButton("Import PDF...");
    private final JButton refreshButton = new JButton("Refresh");
    private final JButton assignExportButton = new JButton("Assign and export JSON...");
    private final JComboBox<Questionnaire> questionnaireSelector = new JComboBox<>();
    private final JLabel activeChildLabel = new JLabel("Select a child to assign a questionnaire.");
    private final JLabel statusLabel = new JLabel(" ");
    private ChildProfile activeChild;
    private boolean refreshPending;

    QuestionnaireWorkflowPanel(TherapistService therapistService, Runnable onAssessmentChanged) {
        this.therapistService = therapistService;
        this.onAssessmentChanged = onAssessmentChanged;
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(buildControls(), BorderLayout.NORTH);
        add(buildQuestionnaireSelector(), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
        questionnaireSelector.setRenderer((list, value, index, isSelected, cellHasFocus) -> {
            JLabel label = new JLabel(value == null ? "" : value.getTitle());
            if (isSelected) {
                label.setOpaque(true);
                label.setBackground(list.getSelectionBackground());
                label.setForeground(list.getSelectionForeground());
            }
            return label;
        });
        importPdfButton.addActionListener(event -> choosePdf());
        refreshButton.addActionListener(event -> refreshQuestionnaires());
        assignExportButton.addActionListener(event -> chooseExportDestination());
        refreshQuestionnaires();
        updateControls();
    }

    void setActiveChild(ChildProfile child) {
        activeChild = child;
        activeChildLabel.setText(child == null
                ? "Select a child to assign a questionnaire."
                : "Assigning to: " + child.getFullName());
        updateControls();
    }

    private JPanel buildControls() {
        JPanel controls = new JPanel(new BorderLayout(8, 8));
        JPanel importControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        importControls.add(importPdfButton);
        importControls.add(refreshButton);
        controls.add(importControls, BorderLayout.NORTH);
        controls.add(activeChildLabel, BorderLayout.SOUTH);
        return controls;
    }

    private JPanel buildQuestionnaireSelector() {
        JPanel selector = new JPanel(new BorderLayout(8, 8));
        selector.setBorder(BorderFactory.createTitledBorder("Saved questionnaires"));
        selector.add(questionnaireSelector, BorderLayout.CENTER);
        selector.add(assignExportButton, BorderLayout.EAST);
        return selector;
    }

    private void choosePdf() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select a questionnaire PDF");
        chooser.setFileFilter(new FileNameExtensionFilter("PDF files", "pdf"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path pdfPath = chooser.getSelectedFile().toPath();
        SwingWorkerRunner.run(this, importPdfButton, statusLabel, "Read PDF",
                "Extracting questions...", "PDF parsed", () -> therapistService.reviewQuestionnairePdf(pdfPath),
                review -> confirmQuestionnaire(review, suggestedTitle(chooser.getSelectedFile())),
                () -> {
                });
    }

    private void confirmQuestionnaire(QuestionnaireReview review, String suggestedTitle) {
        Window owner = SwingUtilities.getWindowAncestor(this);
        QuestionnaireReviewDialog dialog = new QuestionnaireReviewDialog(owner, review, suggestedTitle);
        Optional<String> title = dialog.showReview();
        title.ifPresent(value -> SwingUtilities.invokeLater(() -> saveQuestionnaire(value, review)));
    }

    private void saveQuestionnaire(String title, QuestionnaireReview review) {
        SwingWorkerRunner.run(this, importPdfButton, statusLabel, "Save questionnaire",
                "Saving questionnaire...", "Questionnaire saved", () -> therapistService.saveQuestionnaire(title, review),
                questionnaire -> {
                    addQuestionnaire(questionnaire);
                    refreshQuestionnaires();
                }, () -> {
                });
    }

    private void refreshQuestionnaires() {
        if (!refreshButton.isEnabled()) {
            refreshPending = true;
            return;
        }
        SwingWorkerRunner.run(this, refreshButton, statusLabel, "Load questionnaires",
                "Loading questionnaires...", "Questionnaires loaded", therapistService::getQuestionnaires,
                this::setQuestionnaires, this::runPendingRefresh);
    }

    private void setQuestionnaires(List<Questionnaire> questionnaires) {
        Questionnaire selected = (Questionnaire) questionnaireSelector.getSelectedItem();
        questionnaireSelector.removeAllItems();
        for (Questionnaire questionnaire : questionnaires) {
            questionnaireSelector.addItem(questionnaire);
        }
        selectQuestionnaire(selected == null ? null : selected.getId());
        updateControls();
    }

    private void addQuestionnaire(Questionnaire questionnaire) {
        questionnaireSelector.addItem(questionnaire);
        questionnaireSelector.setSelectedItem(questionnaire);
        updateControls();
    }

    private void selectQuestionnaire(Long questionnaireId) {
        if (questionnaireId == null) {
            return;
        }
        for (int index = 0; index < questionnaireSelector.getItemCount(); index++) {
            Questionnaire questionnaire = questionnaireSelector.getItemAt(index);
            if (questionnaireId.equals(questionnaire.getId())) {
                questionnaireSelector.setSelectedIndex(index);
                return;
            }
        }
    }

    private void chooseExportDestination() {
        Questionnaire questionnaire = (Questionnaire) questionnaireSelector.getSelectedItem();
        if (activeChild == null || questionnaire == null) {
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export assessment");
        chooser.setFileFilter(new FileNameExtensionFilter("JSON files", "json"));
        chooser.setSelectedFile(new File(SuggestedExportFilename.assessment(
                activeChild.getFullName(), questionnaire.getTitle())));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path destination = withJsonExtension(chooser.getSelectedFile().toPath());
        long childId = activeChild.getId();
        long questionnaireId = questionnaire.getId();
        SwingWorkerRunner.run(this, assignExportButton, statusLabel, "Assign and export",
                "Creating assessment and exporting JSON...", "Assessment exported",
                () -> {
                    AssessmentAssignment assignment = therapistService.assignQuestionnaire(childId, questionnaireId);
                    return therapistService.exportAssessment(assignment.getAssessmentId(), destination);
                },
                exported -> {
                    statusLabel.setText("Exported assessment " + exported.getAssessmentId()
                            + " to " + destination.getFileName());
                    onAssessmentChanged.run();
                },
                () -> {
                });
    }

    private void updateControls() {
        assignExportButton.setEnabled(activeChild != null && questionnaireSelector.getSelectedItem() != null);
    }

    private void runPendingRefresh() {
        if (refreshPending) {
            refreshPending = false;
            refreshQuestionnaires();
        }
    }

    private static Path withJsonExtension(Path path) {
        return path.getFileName().toString().toLowerCase().endsWith(".json")
                ? path : path.resolveSibling(path.getFileName() + ".json");
    }

    private static String suggestedTitle(File pdfFile) {
        String fileName = pdfFile.getName();
        return fileName.replaceFirst("(?i)\\.pdf$", "");
    }
}
