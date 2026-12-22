package com.otqms.ui;

import com.otqms.model.AnswerEntry;
import com.otqms.model.AssessmentAssignment;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.QuestionItem;
import com.otqms.service.AssessmentDetails;
import com.otqms.service.AssessmentProgress;
import com.otqms.service.ParentAssessmentService;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class ParentAssessmentPanel extends JPanel {
    private final ParentAssessmentService parentAssessmentService;
    private final JButton importButton = new JButton("Import assessment JSON...");
    private final JButton refreshButton = new JButton("Refresh");
    private final JButton resumeButton = new JButton("Open selected");
    private final JButton exportButton = new JButton("Export response JSON...");
    private final JButton previousButton = new JButton("Previous");
    private final JButton nextButton = new JButton("Next");
    private final JButton editButton = new JButton("Edit answer");
    private final JButton saveButton = new JButton("Save answer");
    private final JButton cancelEditButton = new JButton("Cancel edit");
    private final DefaultListModel<AssessmentAssignment> assessmentListModel = new DefaultListModel<>();
    private final JList<AssessmentAssignment> assessmentList = new JList<>(assessmentListModel);
    private final JComboBox<String> sectionSelector = new JComboBox<>();
    private final JComboBox<QuestionItem> questionSelector = new JComboBox<>();
    private final JTextArea questionText = new JTextArea();
    private final JTextArea answerText = new JTextArea();
    private final JLabel assessmentLabel = new JLabel("Import or open an assessment to begin.");
    private final JLabel progressLabel = new JLabel("Answered 0 / 0");
    private final JLabel statusLabel = new JLabel(" ");
    private final JProgressBar progressBar = new JProgressBar();
    private boolean updatingSelectors;
    private boolean busy;
    private boolean editing;
    private AssessmentAssignment selectedAssessment;
    private Workspace workspace;
    private QuestionItem currentQuestion;
    private Map<Integer, AnswerEntry> answersByQuestion = Map.of();

    ParentAssessmentPanel(ParentAssessmentService parentAssessmentService) {
        this.parentAssessmentService = Objects.requireNonNull(parentAssessmentService, "parentAssessmentService");
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        add(buildToolbar(), BorderLayout.NORTH);
        add(buildWorkspace(), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);

        assessmentList.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        assessmentList.setCellRenderer(new AssessmentRenderer());
        assessmentList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !busy) {
                selectedAssessment = assessmentList.getSelectedValue();
                updateControls();
            }
        });
        sectionSelector.addActionListener(event -> {
            if (!updatingSelectors && workspace != null) {
                showSection((String) sectionSelector.getSelectedItem());
            }
        });
        questionSelector.setRenderer(new QuestionRenderer());
        questionSelector.addActionListener(event -> {
            if (!updatingSelectors && questionSelector.getSelectedItem() instanceof QuestionItem question) {
                showQuestion(question);
            }
        });
        importButton.addActionListener(event -> chooseAssessmentFile());
        refreshButton.addActionListener(event -> refreshAssessments(null));
        resumeButton.addActionListener(event -> openSelectedAssessment());
        exportButton.addActionListener(event -> chooseResponseDestination());
        previousButton.addActionListener(event -> navigate(-1));
        nextButton.addActionListener(event -> navigate(1));
        editButton.addActionListener(event -> beginEditing());
        saveButton.addActionListener(event -> saveAnswer());
        cancelEditButton.addActionListener(event -> cancelEditing());
        questionText.setEditable(false);
        questionText.setLineWrap(true);
        questionText.setWrapStyleWord(true);
        answerText.setLineWrap(true);
        answerText.setWrapStyleWord(true);
        saveButton.setVisible(false);
        cancelEditButton.setVisible(false);
        refreshAssessments(null);
        updateControls();
    }

    private JPanel buildToolbar() {
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        toolbar.add(importButton);
        toolbar.add(refreshButton);
        return toolbar;
    }

    private JSplitPane buildWorkspace() {
        JPanel assessmentPanel = new JPanel(new BorderLayout(6, 6));
        assessmentPanel.setBorder(BorderFactory.createTitledBorder("Local assessments"));
        JPanel assessmentActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        assessmentActions.add(resumeButton);
        assessmentPanel.add(assessmentActions, BorderLayout.NORTH);
        assessmentPanel.add(new JScrollPane(assessmentList), BorderLayout.CENTER);
        assessmentPanel.setMinimumSize(new Dimension(220, 300));

        JPanel detailsPanel = new JPanel(new BorderLayout(8, 8));
        detailsPanel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 4));
        detailsPanel.add(buildAssessmentHeader(), BorderLayout.NORTH);
        detailsPanel.add(buildQuestionEditor(), BorderLayout.CENTER);
        detailsPanel.add(buildFooter(), BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, assessmentPanel, detailsPanel);
        splitPane.setResizeWeight(0.28);
        splitPane.setDividerLocation(250);
        splitPane.setContinuousLayout(true);
        return splitPane;
    }

    private JPanel buildAssessmentHeader() {
        JPanel header = new JPanel(new BorderLayout(6, 6));
        header.add(assessmentLabel, BorderLayout.NORTH);
        JPanel progressPanel = new JPanel(new BorderLayout(8, 4));
        progressPanel.add(progressLabel, BorderLayout.WEST);
        progressBar.setStringPainted(true);
        progressPanel.add(progressBar, BorderLayout.CENTER);
        header.add(progressPanel, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildQuestionEditor() {
        JPanel editor = new JPanel(new BorderLayout(8, 8));
        JPanel selectors = new JPanel(new GridLayout(1, 0, 8, 0));
        JPanel sectionPanel = new JPanel(new BorderLayout(4, 4));
        sectionPanel.add(new JLabel("Section"), BorderLayout.NORTH);
        sectionPanel.add(sectionSelector, BorderLayout.CENTER);
        JPanel questionPanel = new JPanel(new BorderLayout(4, 4));
        questionPanel.add(new JLabel("Question"), BorderLayout.NORTH);
        questionPanel.add(questionSelector, BorderLayout.CENTER);
        selectors.add(sectionPanel);
        selectors.add(questionPanel);
        editor.add(selectors, BorderLayout.NORTH);

        JPanel textPanels = new JPanel(new GridLayout(2, 1, 6, 6));
        JPanel promptPanel = new JPanel(new BorderLayout(4, 4));
        promptPanel.add(new JLabel("Question text"), BorderLayout.NORTH);
        promptPanel.add(new JScrollPane(questionText), BorderLayout.CENTER);
        JPanel answerPanel = new JPanel(new BorderLayout(4, 4));
        answerPanel.add(new JLabel("Your answer"), BorderLayout.NORTH);
        answerPanel.add(new JScrollPane(answerText), BorderLayout.CENTER);
        textPanels.add(promptPanel);
        textPanels.add(answerPanel);
        editor.add(textPanels, BorderLayout.CENTER);
        return editor;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(8, 8));
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        navigation.add(previousButton);
        navigation.add(nextButton);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.add(editButton);
        actions.add(saveButton);
        actions.add(cancelEditButton);
        actions.add(exportButton);
        footer.add(navigation, BorderLayout.WEST);
        footer.add(actions, BorderLayout.EAST);
        return footer;
    }

    private void chooseAssessmentFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select an assessment JSON file");
        chooser.setFileFilter(new FileNameExtensionFilter("JSON files", "json"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path source = chooser.getSelectedFile().toPath();
        runTask(importButton, "Import assessment", "Importing assessment...",
                "Assessment imported", () -> {
                    AssessmentAssignment imported = parentAssessmentService.importAssessment(source);
                    return loadWorkspace(imported.getAssessmentId());
                }, this::showWorkspace);
    }

    private void refreshAssessments(String preferredAssessmentId) {
        runTask(refreshButton, "Refresh assessments", "Loading local assessments...",
                "Assessments loaded", parentAssessmentService::getImportedAssessments,
                assessments -> setAssessments(assessments, preferredAssessmentId));
    }

    private void openSelectedAssessment() {
        if (selectedAssessment == null) {
            return;
        }
        String assessmentId = selectedAssessment.getAssessmentId();
        runTask(resumeButton, "Open assessment", "Loading assessment...",
                "Assessment loaded", () -> loadWorkspace(assessmentId), this::showWorkspace);
    }

    private void chooseResponseDestination() {
        if (workspace == null) {
            return;
        }
        if (workspace.progress().unansweredQuestions() > 0) {
            JOptionPane.showMessageDialog(this,
                    workspace.progress().unansweredQuestions()
                            + " question(s) remain unanswered. Complete all answers before exporting.",
                    "Unanswered questions", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export completed response");
        chooser.setFileFilter(new FileNameExtensionFilter("JSON files", "json"));
        chooser.setSelectedFile(new java.io.File("response-" + workspace.details().assessment().getAssessmentId()
                + ".json"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path destination = withJsonExtension(chooser.getSelectedFile().toPath());
        String assessmentId = workspace.details().assessment().getAssessmentId();
        runTask(exportButton, "Export response", "Exporting response...",
                "Response exported", () -> {
                    parentAssessmentService.exportCompletedResponse(assessmentId, destination);
                    return loadWorkspace(assessmentId);
                }, this::showWorkspace);
    }

    private Workspace loadWorkspace(String assessmentId) throws Exception {
        AssessmentDetails details = parentAssessmentService.getAssessmentDetails(assessmentId);
        Map<String, List<QuestionItem>> sections = parentAssessmentService.getQuestionsBySection(assessmentId);
        AssessmentProgress progress = parentAssessmentService.getProgress(assessmentId);
        List<AssessmentAssignment> assessments = parentAssessmentService.getImportedAssessments();
        return new Workspace(assessments, details, sections, progress);
    }

    private void setAssessments(List<AssessmentAssignment> assessments, String preferredAssessmentId) {
        String selectedId = preferredAssessmentId;
        if (selectedId == null && selectedAssessment != null) {
            selectedId = selectedAssessment.getAssessmentId();
        }
        updatingSelectors = true;
        assessmentListModel.clear();
        int selectedIndex = -1;
        for (AssessmentAssignment assessment : assessments) {
            assessmentListModel.addElement(assessment);
            if (selectedId != null && selectedId.equals(assessment.getAssessmentId())) {
                selectedIndex = assessmentListModel.size() - 1;
            }
        }
        if (selectedIndex < 0 && !assessmentListModel.isEmpty()) {
            selectedIndex = 0;
        }
        if (selectedIndex >= 0) {
            assessmentList.setSelectedIndex(selectedIndex);
            selectedAssessment = assessmentListModel.get(selectedIndex);
        } else {
            assessmentList.clearSelection();
            selectedAssessment = null;
        }
        updatingSelectors = false;
        updateControls();
    }

    private void showWorkspace(Workspace loadedWorkspace) {
        workspace = loadedWorkspace;
        selectedAssessment = loadedWorkspace.details().assessment();
        updateAssessmentList(loadedWorkspace.assessments(), selectedAssessment.getAssessmentId());
        answersByQuestion = new HashMap<>();
        for (AnswerEntry answer : loadedWorkspace.details().answers()) {
            answersByQuestion.put(answer.getQuestionNumber(), answer);
        }
        assessmentLabel.setText(loadedWorkspace.details().child().getFullName() + " — "
                + loadedWorkspace.details().questionnaire().getTitle() + " — "
                + loadedWorkspace.details().assessment().getStatus());
        updateProgress(loadedWorkspace.progress());
        updatingSelectors = true;
        sectionSelector.removeAllItems();
        loadedWorkspace.sections().keySet().forEach(sectionSelector::addItem);
        updatingSelectors = false;
        List<String> sections = new ArrayList<>(loadedWorkspace.sections().keySet());
        if (!sections.isEmpty()) {
            showSection(sections.getFirst());
        } else {
            questionSelector.removeAllItems();
            questionText.setText("");
            answerText.setText("");
        }
        editing = false;
        updateControls();
    }

    private void updateAssessmentList(List<AssessmentAssignment> assessments, String preferredAssessmentId) {
        updatingSelectors = true;
        assessmentListModel.clear();
        int selectedIndex = -1;
        for (AssessmentAssignment assessment : assessments) {
            assessmentListModel.addElement(assessment);
            if (preferredAssessmentId.equals(assessment.getAssessmentId())) {
                selectedIndex = assessmentListModel.size() - 1;
            }
        }
        if (selectedIndex >= 0) {
            assessmentList.setSelectedIndex(selectedIndex);
            selectedAssessment = assessmentListModel.get(selectedIndex);
        } else {
            assessmentList.clearSelection();
            selectedAssessment = null;
        }
        updatingSelectors = false;
    }

    private void showSection(String sectionName) {
        if (workspace == null || sectionName == null) {
            return;
        }
        List<QuestionItem> questions = workspace.sections().getOrDefault(sectionName, List.of());
        updatingSelectors = true;
        questionSelector.removeAllItems();
        questions.forEach(questionSelector::addItem);
        QuestionItem firstQuestion = questions.isEmpty() ? null : questions.getFirst();
        questionSelector.setSelectedItem(firstQuestion);
        updatingSelectors = false;
        showQuestion(firstQuestion);
    }

    private void showQuestion(QuestionItem question) {
        currentQuestion = question;
        if (question == null) {
            questionText.setText("");
            answerText.setText("");
            updateControls();
            return;
        }
        questionText.setText(question.getQuestionText());
        AnswerEntry answer = answersByQuestion.get(question.getQuestionNumber());
        answerText.setText(answer == null || answer.getAnswerText() == null ? "" : answer.getAnswerText());
        answerText.setCaretPosition(0);
        updateControls();
    }

    private void navigate(int direction) {
        if (workspace == null || currentQuestion == null) {
            return;
        }
        List<QuestionItem> questions = workspace.sections().values().stream().flatMap(List::stream).toList();
        int currentIndex = questions.indexOf(currentQuestion);
        int targetIndex = currentIndex + direction;
        if (targetIndex >= 0 && targetIndex < questions.size()) {
            QuestionItem target = questions.get(targetIndex);
            updatingSelectors = true;
            sectionSelector.setSelectedItem(sectionOf(target));
            updatingSelectors = false;
            showSectionAndQuestion(target);
        }
    }

    private void showSectionAndQuestion(QuestionItem target) {
        List<QuestionItem> questions = workspace.sections().getOrDefault(sectionOf(target), List.of());
        updatingSelectors = true;
        questionSelector.removeAllItems();
        questions.forEach(questionSelector::addItem);
        questionSelector.setSelectedItem(target);
        updatingSelectors = false;
        showQuestion(target);
    }

    private void beginEditing() {
        if (workspace == null || currentQuestion == null
                || workspace.details().assessment().getStatus() == AssessmentStatus.COMPLETED) {
            return;
        }
        editing = true;
        answerText.setEditable(true);
        answerText.requestFocusInWindow();
        updateControls();
    }

    private void saveAnswer() {
        if (workspace == null || currentQuestion == null || !editing) {
            return;
        }
        String assessmentId = workspace.details().assessment().getAssessmentId();
        int questionNumber = currentQuestion.getQuestionNumber();
        String value = answerText.getText();
        runTask(saveButton, "Save answer", "Saving answer...",
                "Answer saved", () -> {
                    parentAssessmentService.saveAnswer(assessmentId, questionNumber, value);
                    AssessmentDetails details = parentAssessmentService.getAssessmentDetails(assessmentId);
                    AssessmentProgress progress = parentAssessmentService.getProgress(assessmentId);
                    return new SavedAnswer(details, progress);
                }, savedAnswer -> {
                    workspace = new Workspace(workspace.assessments(), savedAnswer.details(),
                            workspace.sections(), savedAnswer.progress());
                    answersByQuestion = new HashMap<>();
                    for (AnswerEntry answer : savedAnswer.details().answers()) {
                        answersByQuestion.put(answer.getQuestionNumber(), answer);
                    }
                    editing = false;
                    showQuestion(currentQuestion);
                    updateProgress(savedAnswer.progress());
                });
    }

    private void cancelEditing() {
        if (!editing) {
            return;
        }
        editing = false;
        showQuestion(currentQuestion);
    }

    private void updateProgress(AssessmentProgress progress) {
        progressLabel.setText("Answered " + progress.answeredQuestions() + " / " + progress.totalQuestions());
        progressBar.setMaximum(Math.max(progress.totalQuestions(), 1));
        progressBar.setValue(progress.answeredQuestions());
        progressBar.setString(progress.answeredQuestions() + " / " + progress.totalQuestions());
    }

    private void updateControls() {
        if (busy) {
            setButtonsEnabled(false, null);
            assessmentList.setEnabled(false);
            sectionSelector.setEnabled(false);
            questionSelector.setEnabled(false);
            answerText.setEditable(false);
            return;
        }
        setButtonsEnabled(true, null);
        assessmentList.setEnabled(!editing);
        boolean hasWorkspace = workspace != null;
        boolean completed = hasWorkspace
                && workspace.details().assessment().getStatus() == AssessmentStatus.COMPLETED;
        boolean hasQuestion = currentQuestion != null;
        refreshButton.setEnabled(!editing);
        importButton.setEnabled(!editing);
        resumeButton.setEnabled(!editing && selectedAssessment != null);
        exportButton.setEnabled(hasWorkspace && !completed && !editing);
        editButton.setEnabled(hasWorkspace && hasQuestion && !completed && !editing);
        saveButton.setVisible(editing);
        cancelEditButton.setVisible(editing);
        saveButton.setEnabled(editing && hasQuestion);
        cancelEditButton.setEnabled(editing);
        sectionSelector.setEnabled(hasWorkspace && !editing);
        questionSelector.setEnabled(hasWorkspace && !editing);
        previousButton.setEnabled(hasWorkspace && hasQuestion && !editing && canNavigate(-1));
        nextButton.setEnabled(hasWorkspace && hasQuestion && !editing && canNavigate(1));
        answerText.setEditable(editing && !completed);
    }

    private boolean canNavigate(int direction) {
        List<QuestionItem> questions = workspace.sections().values().stream().flatMap(List::stream).toList();
        int index = questions.indexOf(currentQuestion);
        return index + direction >= 0 && index + direction < questions.size();
    }

    private void setButtonsEnabled(boolean enabled, JButton exception) {
        for (JButton button : allButtons()) {
            if (button != exception) {
                button.setEnabled(enabled);
            }
        }
    }

    private List<JButton> allButtons() {
        return List.of(importButton, refreshButton, resumeButton, exportButton, previousButton, nextButton,
                editButton, saveButton, cancelEditButton);
    }

    private <T> void runTask(JButton trigger, String operation, String busyMessage, String successMessage,
                             Callable<T> task, Consumer<T> onSuccess) {
        if (busy || !trigger.isEnabled()) {
            return;
        }
        busy = true;
        updateControlsForWorker(trigger);
        SwingWorkerRunner.run(this, trigger, statusLabel, operation, busyMessage, successMessage, task,
                onSuccess, () -> {
                    busy = false;
                    updateControls();
                }, otherButtons(trigger));
    }

    private void updateControlsForWorker(JButton activeButton) {
        setButtonsEnabled(false, activeButton);
        assessmentList.setEnabled(false);
        sectionSelector.setEnabled(false);
        questionSelector.setEnabled(false);
        answerText.setEditable(false);
    }

    private JButton[] otherButtons(JButton activeButton) {
        return allButtons().stream()
                .filter(button -> button != activeButton)
                .toArray(JButton[]::new);
    }

    private static String sectionOf(QuestionItem question) {
        return question.getSectionName() == null || question.getSectionName().isBlank()
                ? "General" : question.getSectionName();
    }

    private static Path withJsonExtension(Path path) {
        return path.getFileName().toString().toLowerCase().endsWith(".json")
                ? path : path.resolveSibling(path.getFileName() + ".json");
    }

    private record Workspace(List<AssessmentAssignment> assessments, AssessmentDetails details,
                             Map<String, List<QuestionItem>> sections, AssessmentProgress progress) {
    }

    private record SavedAnswer(AssessmentDetails details, AssessmentProgress progress) {
    }

    private static class AssessmentRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                                                      boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof AssessmentAssignment assessment) {
                setText(assessment.getAssessmentId() + " — " + assessment.getStatus()
                        + " — " + assessment.getAssignedAt());
            }
            return this;
        }
    }

    private static class QuestionRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                                                      boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof QuestionItem question) {
                setText("Question " + question.getQuestionNumber());
            }
            return this;
        }
    }
}
