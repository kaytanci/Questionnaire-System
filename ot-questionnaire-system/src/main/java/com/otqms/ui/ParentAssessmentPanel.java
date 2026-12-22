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
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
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
    private final JButton exportButton = new JButton("Finish and export...");
    private final JButton previousButton = new JButton("Previous");
    private final JButton nextButton = new JButton("Next");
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
    private boolean loadingAnswer;
    private boolean answerDirty;
    private AssessmentAssignment selectedAssessment;
    private Workspace workspace;
    private QuestionItem currentQuestion;
    private Map<Integer, AnswerEntry> answersByQuestion = Map.of();
    private Runnable pendingCloseAction;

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
                String section = (String) sectionSelector.getSelectedItem();
                if (section != null && (currentQuestion == null
                        || !section.equals(sectionOf(currentQuestion)))) {
                    changeQuestion(() -> showSection(section));
                }
            }
        });
        questionSelector.setRenderer(new QuestionRenderer());
        questionSelector.addActionListener(event -> {
            if (!updatingSelectors && questionSelector.getSelectedItem() instanceof QuestionItem question
                    && question != currentQuestion) {
                changeQuestion(() -> showQuestion(question));
            }
        });
        answerText.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                markAnswerDirty();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                markAnswerDirty();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                markAnswerDirty();
            }
        });
        importButton.addActionListener(event -> chooseAssessmentFile());
        refreshButton.addActionListener(event -> refreshAssessments(null));
        resumeButton.addActionListener(event -> openSelectedAssessment());
        exportButton.addActionListener(event -> chooseResponseDestination());
        previousButton.addActionListener(event -> navigate(-1));
        nextButton.addActionListener(event -> navigate(1));
        questionText.setEditable(false);
        questionText.setLineWrap(true);
        questionText.setWrapStyleWord(true);
        answerText.setLineWrap(true);
        answerText.setWrapStyleWord(true);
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
        assessmentPanel.setMinimumSize(new Dimension(150, 100));

        JPanel detailsPanel = new JPanel(new BorderLayout(8, 8));
        detailsPanel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 4));
        detailsPanel.add(buildAssessmentHeader(), BorderLayout.NORTH);
        detailsPanel.add(buildQuestionEditor(), BorderLayout.CENTER);
        detailsPanel.add(buildFooter(), BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, assessmentPanel, detailsPanel);
        splitPane.setResizeWeight(0.25);
        splitPane.setDividerLocation(190);
        splitPane.setContinuousLayout(true);
        splitPane.setOneTouchExpandable(true);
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
        JPanel footer = new JPanel(new GridLayout(0, 1, 4, 4));
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        navigation.add(previousButton);
        navigation.add(nextButton);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actions.add(exportButton);
        footer.add(navigation);
        footer.add(actions);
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
        saveCurrentAnswer(() -> runTask(importButton, "Import assessment", "Importing assessment...",
                "Assessment imported", () -> {
                    AssessmentAssignment imported = parentAssessmentService.importAssessment(source);
                    return loadWorkspace(imported.getAssessmentId());
                }, this::showWorkspace));
    }

    private void refreshAssessments(String preferredAssessmentId) {
        saveCurrentAnswer(() -> runTask(refreshButton, "Refresh assessments", "Loading local assessments...",
                "Assessments loaded", parentAssessmentService::getImportedAssessments,
                assessments -> setAssessments(assessments, preferredAssessmentId)));
    }

    private void openSelectedAssessment() {
        if (selectedAssessment == null) {
            return;
        }
        String assessmentId = selectedAssessment.getAssessmentId();
        saveCurrentAnswer(() -> runTask(resumeButton, "Open assessment", "Loading assessment...",
                "Assessment loaded", () -> loadWorkspace(assessmentId), this::showWorkspace));
    }

    private void chooseResponseDestination() {
        if (workspace == null) {
            return;
        }
        List<QuestionItem> unanswered = findUnansweredQuestions();
        if (!unanswered.isEmpty()) {
            String questionNumbers = unanswered.stream()
                    .map(question -> Integer.toString(question.getQuestionNumber()))
                    .collect(java.util.stream.Collectors.joining(", "));
            String message = "Questions " + questionNumbers + " have no answer. Are you sure you want to finish? "
                    + "They will be recorded as \"No answer\".";
            int choice = JOptionPane.showConfirmDialog(this, message, "Unanswered questions",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Finish and export response");
        chooser.setFileFilter(new FileNameExtensionFilter("JSON files", "json"));
        chooser.setSelectedFile(new java.io.File(SuggestedExportFilename.response(
                workspace.details().child().getFullName(),
                workspace.details().assessment().getAssessmentId())));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path destination = withJsonExtension(chooser.getSelectedFile().toPath());
        String assessmentId = workspace.details().assessment().getAssessmentId();
        String currentAnswer = answerText.getText();
        boolean saveCurrent = answerDirty && currentQuestion != null;
        int currentQuestionNumber = currentQuestion == null ? -1 : currentQuestion.getQuestionNumber();
        List<Integer> unansweredNumbers = unanswered.stream().map(QuestionItem::getQuestionNumber).toList();
        runTask(exportButton, "Export response", "Exporting response...",
                "Response exported", () -> {
                    if (saveCurrent) {
                        parentAssessmentService.saveAnswer(assessmentId, currentQuestionNumber, currentAnswer);
                    }
                    for (int questionNumber : unansweredNumbers) {
                        parentAssessmentService.saveAnswer(assessmentId, questionNumber, "No answer");
                    }
                    parentAssessmentService.exportCompletedResponse(assessmentId, destination);
                    return loadWorkspace(assessmentId);
                }, this::showWorkspace, true);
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
        answerDirty = false;
        currentQuestion = null;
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
            currentQuestion = null;
            loadingAnswer = true;
            questionText.setText("");
            answerText.setText("");
            loadingAnswer = false;
        }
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
        loadingAnswer = true;
        if (question == null) {
            questionText.setText("");
            answerText.setText("");
            answerDirty = false;
            loadingAnswer = false;
            updateControls();
            return;
        }
        questionText.setText(question.getQuestionText());
        AnswerEntry answer = answersByQuestion.get(question.getQuestionNumber());
        answerText.setText(answer == null || answer.getAnswerText() == null ? "" : answer.getAnswerText());
        answerText.setCaretPosition(0);
        answerDirty = false;
        loadingAnswer = false;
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
            changeQuestion(() -> showSectionAndQuestion(target));
        }
    }

    private void showSectionAndQuestion(QuestionItem target) {
        List<QuestionItem> questions = workspace.sections().getOrDefault(sectionOf(target), List.of());
        updatingSelectors = true;
        sectionSelector.setSelectedItem(sectionOf(target));
        questionSelector.removeAllItems();
        questions.forEach(questionSelector::addItem);
        questionSelector.setSelectedItem(target);
        updatingSelectors = false;
        showQuestion(target);
    }

    private void markAnswerDirty() {
        if (loadingAnswer || workspace == null || currentQuestion == null
                || workspace.details().assessment().getStatus() == AssessmentStatus.COMPLETED) {
            return;
        }
        answerDirty = true;
        statusLabel.setText("Answer changes will be saved automatically.");
    }

    private void changeQuestion(Runnable transition) {
        if (busy) {
            return;
        }
        if (answerDirty) {
            saveCurrentAnswer(transition);
        } else {
            transition.run();
        }
    }

    private void saveCurrentAnswer(Runnable afterSave) {
        if (busy) {
            return;
        }
        if (!answerDirty || workspace == null || currentQuestion == null) {
            if (afterSave != null) {
                afterSave.run();
            }
            return;
        }

        String assessmentId = workspace.details().assessment().getAssessmentId();
        int questionNumber = currentQuestion.getQuestionNumber();
        String value = answerText.getText();
        runTask(exportButton, "Save answer", "Saving answer...",
                "Answer saved", () -> {
                    parentAssessmentService.saveAnswer(assessmentId, questionNumber, value);
                    AssessmentDetails details = parentAssessmentService.getAssessmentDetails(assessmentId);
                    AssessmentProgress progress = parentAssessmentService.getProgress(assessmentId);
                    return new SavedAnswer(details, progress);
                }, savedAnswer -> {
                    answerDirty = false;
                    updateSavedAnswer(savedAnswer);
                }, true, afterSave);
    }

    private void updateSavedAnswer(SavedAnswer savedAnswer) {
        workspace = new Workspace(workspace.assessments(), savedAnswer.details(),
                workspace.sections(), savedAnswer.progress());
        answersByQuestion = new HashMap<>();
        for (AnswerEntry answer : savedAnswer.details().answers()) {
            answersByQuestion.put(answer.getQuestionNumber(), answer);
        }
        updateProgress(savedAnswer.progress());
    }

    private List<QuestionItem> findUnansweredQuestions() {
        return workspace.sections().values().stream()
                .flatMap(List::stream)
                .filter(question -> {
                    AnswerEntry savedAnswer = answersByQuestion.get(question.getQuestionNumber());
                    String answer = currentQuestion != null && currentQuestion.getQuestionNumber()
                            == question.getQuestionNumber() && answerDirty
                            ? answerText.getText()
                            : savedAnswer == null ? null : savedAnswer.getAnswerText();
                    return answer == null || answer.isBlank();
                })
                .toList();
    }

    void saveBeforeClose(Runnable closeAction) {
        if (pendingCloseAction != null) {
            return;
        }
        pendingCloseAction = Objects.requireNonNull(closeAction, "closeAction");
        if (!busy) {
            if (answerDirty) {
                saveCurrentAnswer(null);
            } else {
                runPendingClose();
            }
        }
    }

    private void restoreQuestionSelectors() {
        if (currentQuestion == null) {
            return;
        }
        updatingSelectors = true;
        sectionSelector.setSelectedItem(sectionOf(currentQuestion));
        questionSelector.removeAllItems();
        workspace.sections().getOrDefault(sectionOf(currentQuestion), List.of()).forEach(questionSelector::addItem);
        questionSelector.setSelectedItem(currentQuestion);
        updatingSelectors = false;
    }

    private void handlePendingClose(boolean savingAnswer, boolean succeeded) {
        if (pendingCloseAction == null) {
            return;
        }
        if (savingAnswer) {
            if (succeeded) {
                runPendingClose();
            } else {
                pendingCloseAction = null;
            }
        } else if (answerDirty) {
            saveCurrentAnswer(null);
        } else {
            runPendingClose();
        }
    }

    private void runPendingClose() {
        Runnable closeAction = pendingCloseAction;
        pendingCloseAction = null;
        if (closeAction != null) {
            closeAction.run();
        }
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
        assessmentList.setEnabled(true);
        boolean hasWorkspace = workspace != null;
        boolean completed = hasWorkspace
                && workspace.details().assessment().getStatus() == AssessmentStatus.COMPLETED;
        boolean hasQuestion = currentQuestion != null;
        resumeButton.setEnabled(selectedAssessment != null);
        exportButton.setEnabled(hasWorkspace && !completed);
        sectionSelector.setEnabled(hasWorkspace);
        questionSelector.setEnabled(hasWorkspace);
        previousButton.setEnabled(hasWorkspace && hasQuestion && canNavigate(-1));
        nextButton.setEnabled(hasWorkspace && hasQuestion && canNavigate(1));
        answerText.setEditable(hasWorkspace && hasQuestion && !completed);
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
        return List.of(importButton, refreshButton, resumeButton, exportButton, previousButton, nextButton);
    }

    private <T> void runTask(JButton trigger, String operation, String busyMessage, String successMessage,
                             Callable<T> task, Consumer<T> onSuccess) {
        runTask(trigger, operation, busyMessage, successMessage, task, onSuccess, false);
    }

    private <T> void runTask(JButton trigger, String operation, String busyMessage, String successMessage,
                             Callable<T> task, Consumer<T> onSuccess, boolean savingAnswer) {
        runTask(trigger, operation, busyMessage, successMessage, task, onSuccess, savingAnswer, null);
    }

    private <T> void runTask(JButton trigger, String operation, String busyMessage, String successMessage,
                             Callable<T> task, Consumer<T> onSuccess, boolean savingAnswer, Runnable afterTask) {
        if (busy || !trigger.isEnabled()) {
            return;
        }
        busy = true;
        updateControlsForWorker(trigger);
        boolean[] succeeded = {false};
        SwingWorkerRunner.run(this, trigger, statusLabel, operation, busyMessage, successMessage, task,
                result -> {
                    onSuccess.accept(result);
                    succeeded[0] = true;
                }, () -> {
                    busy = false;
                    updateControls();
                    if (savingAnswer && !succeeded[0]) {
                        restoreQuestionSelectors();
                    }
                    if (succeeded[0] && afterTask != null && pendingCloseAction == null) {
                        afterTask.run();
                    }
                    handlePendingClose(savingAnswer, succeeded[0]);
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
