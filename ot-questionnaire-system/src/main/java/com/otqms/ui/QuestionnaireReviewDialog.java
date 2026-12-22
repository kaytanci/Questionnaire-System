package com.otqms.ui;

import com.otqms.model.QuestionItem;
import com.otqms.service.NumberingGap;
import com.otqms.service.QuestionnaireReview;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.Optional;

final class QuestionnaireReviewDialog extends JDialog {
    private final JTextField titleField;
    private String confirmedTitle;

    QuestionnaireReviewDialog(Window owner, QuestionnaireReview review, String suggestedTitle) {
        super(owner, "Review questionnaire", Dialog.ModalityType.APPLICATION_MODAL);
        titleField = new JTextField(suggestedTitle, 32);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent(review));
        setMinimumSize(new Dimension(760, 500));
        setSize(900, 620);
        setLocationRelativeTo(owner);
    }

    Optional<String> showReview() {
        setVisible(true);
        return Optional.ofNullable(confirmedTitle);
    }

    private JPanel buildContent(QuestionnaireReview review) {
        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

        JPanel titlePanel = new JPanel(new BorderLayout(8, 4));
        titlePanel.add(new JLabel("Questionnaire title"), BorderLayout.NORTH);
        titlePanel.add(titleField, BorderLayout.CENTER);
        content.add(titlePanel, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Number", "Section", "Question"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        for (QuestionItem question : review.questions()) {
            model.addRow(new Object[]{
                    question.getQuestionNumber(),
                    question.getSectionName(),
                    question.getQuestionText()
            });
        }
        JTable questionsTable = new JTable(model);
        questionsTable.setRowHeight(56);
        questionsTable.getColumnModel().getColumn(0).setPreferredWidth(65);
        questionsTable.getColumnModel().getColumn(1).setPreferredWidth(150);
        questionsTable.getColumnModel().getColumn(2).setPreferredWidth(570);
        questionsTable.getColumnModel().getColumn(2).setCellRenderer(new QuestionTextRenderer());
        content.add(new JScrollPane(questionsTable), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        JTextArea warningsArea = new JTextArea(formatGaps(review));
        warningsArea.setEditable(false);
        warningsArea.setLineWrap(true);
        warningsArea.setWrapStyleWord(true);
        warningsArea.setRows(review.gaps().isEmpty() ? 1 : Math.min(review.gaps().size() + 1, 4));
        warningsArea.setBorder(BorderFactory.createTitledBorder("Numbering review"));
        bottom.add(new JScrollPane(warningsArea), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancelButton = new JButton("Cancel");
        JButton saveButton = new JButton("Confirm and save");
        cancelButton.addActionListener(event -> dispose());
        saveButton.addActionListener(event -> confirmAndClose());
        buttons.add(cancelButton);
        buttons.add(saveButton);
        bottom.add(buttons, BorderLayout.SOUTH);
        content.add(bottom, BorderLayout.SOUTH);
        return content;
    }

    private void confirmAndClose() {
        String title = titleField.getText().strip();
        if (title.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter a questionnaire title before saving.",
                    "Title required", JOptionPane.WARNING_MESSAGE);
            return;
        }
        confirmedTitle = title;
        dispose();
    }

    private static String formatGaps(QuestionnaireReview review) {
        if (review.gaps().isEmpty()) {
            return "No numbering gaps detected.";
        }
        StringBuilder text = new StringBuilder("Review the following numbering gaps before confirming:\n");
        for (NumberingGap gap : review.gaps()) {
            if (gap.afterQuestionNumber() == null) {
                text.append("Expected question ").append(gap.expectedNumber())
                        .append(" before question ").append(gap.actualNumber());
            } else {
                text.append("Expected question ").append(gap.expectedNumber())
                        .append(" after question ").append(gap.afterQuestionNumber())
                        .append(" (next found: ").append(gap.actualNumber()).append(')');
            }
            if (gap.sectionName() != null && !gap.sectionName().isBlank()) {
                text.append(" — ").append(gap.sectionName());
            }
            text.append('\n');
        }
        return text.toString().stripTrailing();
    }

    private static class QuestionTextRenderer extends JTextArea implements TableCellRenderer {
        private QuestionTextRenderer() {
            setLineWrap(true);
            setWrapStyleWord(true);
            setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            setText(value == null ? "" : value.toString());
            setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());
            setForeground(isSelected ? table.getSelectionForeground() : table.getForeground());
            return this;
        }
    }
}
