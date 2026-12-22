package com.otqms.ui;

import com.otqms.model.AnswerEntry;
import com.otqms.model.QuestionItem;
import com.otqms.service.AssessmentDetails;

import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Window;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

final class AssessmentDetailsDialog extends JDialog {
    AssessmentDetailsDialog(Window owner, AssessmentDetails details) {
        super(owner, "Completed assessment", JDialog.ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(buildContent(details));
        setMinimumSize(new Dimension(760, 460));
        setSize(920, 600);
        setLocationRelativeTo(owner);
    }

    private JPanel buildContent(AssessmentDetails details) {
        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        String summary = details.child().getFullName() + " — " + details.questionnaire().getTitle()
                + " — " + details.assessment().getAssessmentId();
        content.add(new JLabel(summary), BorderLayout.NORTH);

        Map<Integer, AnswerEntry> answersByQuestion = details.answers().stream()
                .collect(Collectors.toMap(AnswerEntry::getQuestionNumber, Function.identity()));
        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Number", "Section", "Question", "Parent answer"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        for (QuestionItem question : details.questionnaire().getQuestions()) {
            AnswerEntry answer = answersByQuestion.get(question.getQuestionNumber());
            model.addRow(new Object[]{
                    question.getQuestionNumber(),
                    question.getSectionName(),
                    question.getQuestionText(),
                    answer == null || answer.getAnswerText() == null ? "" : answer.getAnswerText()
            });
        }

        JTable table = new JTable(model);
        table.setRowHeight(54);
        table.setDefaultRenderer(Object.class, new MultiLineCellRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(60);
        table.getColumnModel().getColumn(1).setPreferredWidth(130);
        table.getColumnModel().getColumn(2).setPreferredWidth(340);
        table.getColumnModel().getColumn(3).setPreferredWidth(330);
        content.add(new JScrollPane(table), BorderLayout.CENTER);
        return content;
    }

    private static class MultiLineCellRenderer extends JTextArea implements TableCellRenderer {
        private MultiLineCellRenderer() {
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
