package com.otqms.ui;

import com.otqms.model.ChildProfile;
import com.otqms.service.ParentAssessmentService;
import com.otqms.service.TherapistService;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Main Swing shell with role switching and therapist child management. */
public class MainFrame extends JFrame {
    private static final DateTimeFormatter BIRTH_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);
    private final TherapistService therapistService;
    private final TherapistWorkflowPanel therapistWorkflowPanel;
    private final ParentAssessmentPanel parentAssessmentPanel;
    private final CardLayout roleCardLayout = new CardLayout();
    private final JPanel roleCards = new JPanel(roleCardLayout);
    private final JToggleButton therapistRoleButton = new JToggleButton("Therapist", true);
    private final JToggleButton parentRoleButton = new JToggleButton("Parent");
    private final ButtonGroup roleButtonGroup = new ButtonGroup();
    private final JTextField childSearchField = new JTextField(12);
    private final JButton searchButton = new JButton("Search");
    private final JButton createChildButton = new JButton("Add child");
    private final JButton deleteChildButton = new JButton("Delete child");
    private final DefaultListModel<ChildProfile> childListModel = new DefaultListModel<>();
    private final JList<ChildProfile> childList = new JList<>(childListModel);
    private final JLabel activeChildLabel = new JLabel("Active child: none");
    private ChildProfile activeChild;
    private boolean childManagementBusy;
    private boolean updatingChildList;
    private String pendingChildSearch;

    public MainFrame(TherapistService therapistService, ParentAssessmentService parentAssessmentService) {
        super("OT Questionnaire Management System");
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("MainFrame must be created on the Swing Event Dispatch Thread");
        }
        this.therapistService = Objects.requireNonNull(therapistService, "therapistService");
        this.parentAssessmentPanel = new ParentAssessmentPanel(
                Objects.requireNonNull(parentAssessmentService, "parentAssessmentService"));
        this.therapistWorkflowPanel = new TherapistWorkflowPanel(therapistService,
                this::activateImportedResponseChild);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(640, 420));
        setSize(900, 600);
        setLocationByPlatform(true);
        setContentPane(buildContent());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                parentAssessmentPanel.saveBeforeClose(MainFrame.this::dispose);
            }
        });
        therapistRoleButton.addActionListener(event -> showRole(Role.THERAPIST));
        parentRoleButton.addActionListener(event -> showRole(Role.PARENT));
        addPropertyChangeListener("activeChild",
                event -> therapistWorkflowPanel.setActiveChild((ChildProfile) event.getNewValue()));
        therapistWorkflowPanel.setActiveChild(activeChild);
        refreshChildren("");
    }

    public ChildProfile getActiveChild() {
        return activeChild;
    }

    private JPanel buildContent() {
        JPanel content = new JPanel(new BorderLayout(16, 16));
        content.setBorder(BorderFactory.createEmptyBorder(18, 20, 20, 20));
        content.add(buildHeader(), BorderLayout.NORTH);
        roleCards.add(buildTherapistView(), Role.THERAPIST.name());
        roleCards.add(buildParentView(), Role.PARENT.name());
        content.add(roleCards, BorderLayout.CENTER);
        return content;
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 8));
        JPanel titlePanel = new JPanel(new GridLayout(0, 1, 0, 4));
        JLabel title = new JLabel("Questionnaire Management");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        titlePanel.add(title);
        titlePanel.add(new JLabel("Occupational therapy assessment workspace"));
        header.add(titlePanel, BorderLayout.WEST);

        JPanel rolePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        rolePanel.add(new JLabel("Role"));
        rolePanel.add(buildRoleSwitcher());
        header.add(rolePanel, BorderLayout.EAST);
        return header;
    }

    private JPanel buildRoleSwitcher() {
        roleButtonGroup.add(therapistRoleButton);
        roleButtonGroup.add(parentRoleButton);
        JPanel switcher = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        switcher.setOpaque(false);
        styleRoleButton(therapistRoleButton);
        styleRoleButton(parentRoleButton);
        switcher.add(therapistRoleButton);
        switcher.add(parentRoleButton);
        return switcher;
    }

    private void styleRoleButton(JToggleButton button) {
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setContentAreaFilled(true);
        button.setBorderPainted(true);
        Runnable applyState = () -> button.setFont(
                button.getFont().deriveFont(button.isSelected() ? Font.BOLD : Font.PLAIN));
        button.addItemListener(event -> applyState.run());
        applyState.run();
    }

    private static Color colorFromUi(String key, Color fallback) {
        Color color = UIManager.getColor(key);
        return color == null ? fallback : color;
    }

    private JPanel buildTherapistView() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Therapist"),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildChildSelectionPanel(), therapistWorkflowPanel);
        splitPane.setResizeWeight(0.28);
        splitPane.setDividerLocation(230);
        splitPane.setContinuousLayout(true);
        panel.add(splitPane, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildChildSelectionPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createTitledBorder("Children"));
        JPanel top = new JPanel(new BorderLayout(8, 8));
        JPanel searchPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        searchPanel.add(childSearchField);
        searchPanel.add(searchButton);
        top.add(searchPanel, BorderLayout.CENTER);
        panel.add(top, BorderLayout.NORTH);

        childList.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        childList.setCellRenderer(new ChildListCellRenderer());
        childList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                deleteChildButton.setEnabled(!childManagementBusy && childList.getSelectedValue() != null);
                if (!updatingChildList && childList.getSelectedValue() != null) {
                    setActiveChild(childList.getSelectedValue());
                }
            }
        });
        panel.add(new JScrollPane(childList), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new GridLayout(0, 1, 4, 4));
        bottom.add(activeChildLabel);
        bottom.add(createChildButton);
        deleteChildButton.setEnabled(false);
        bottom.add(deleteChildButton);
        panel.add(bottom, BorderLayout.SOUTH);

        searchButton.addActionListener(event -> refreshChildren(childSearchField.getText().strip()));
        childSearchField.addActionListener(event -> refreshChildren(childSearchField.getText().strip()));
        createChildButton.addActionListener(event -> showCreateChildDialog());
        deleteChildButton.addActionListener(event -> confirmDeleteSelectedChild());
        return panel;
    }

    private JPanel buildParentView() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Parent"),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        panel.add(parentAssessmentPanel, BorderLayout.CENTER);
        return panel;
    }

    private void showRole(Role role) {
        if (role != null) {
            if (role == Role.THERAPIST) {
                therapistRoleButton.setSelected(true);
            } else {
                parentRoleButton.setSelected(true);
            }
            roleCardLayout.show(roleCards, role.name());
        }
    }

    private void refreshChildren(String query) {
        if (childManagementBusy) {
            pendingChildSearch = query;
            return;
        }
        runWorker(searchButton, "Search children", () -> therapistService.searchChildren(query), children -> {
            ChildProfile previousActive = activeChild;
            updatingChildList = true;
            childListModel.clear();
            int activeIndex = -1;
            for (ChildProfile child : children) {
                childListModel.addElement(child);
                if (previousActive != null && previousActive.getId().equals(child.getId())) {
                    activeIndex = childListModel.size() - 1;
                }
            }
            if (activeIndex < 0 && previousActive == null && !childListModel.isEmpty()) {
                activeIndex = 0;
            }
            if (activeIndex >= 0) {
                childList.setSelectedIndex(activeIndex);
            } else {
                childList.clearSelection();
            }
            updatingChildList = false;
            if (previousActive == null && activeIndex >= 0) {
                setActiveChild(childListModel.get(activeIndex));
            }
        });
    }

    private void confirmDeleteSelectedChild() {
        ChildProfile selectedChild = childList.getSelectedValue();
        if (selectedChild == null) {
            return;
        }

        String message = "Permanently delete " + selectedChild.getFullName()
                + "'s profile and all associated assessment records and answers? This action cannot be undone.";
        int choice = JOptionPane.showConfirmDialog(this, message, "Delete child profile",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        runWorker(deleteChildButton, "Delete child", () -> therapistService.deleteChild(selectedChild.getId()),
                deleted -> {
                    if (!deleted) {
                        showError("Delete child",
                                new IllegalArgumentException("The selected child profile no longer exists."));
                        return;
                    }
                    if (activeChild != null && activeChild.getId().equals(selectedChild.getId())) {
                        setActiveChild(null);
                    }
                    childSearchField.setText("");
                    refreshChildren("");
                });
    }

    private void showCreateChildDialog() {
        JTextField nameField = new JTextField(22);
        JTextField birthDateField = new JTextField(22);
        birthDateField.setToolTipText("Optional, format: dd-MM-yyyy");
        JTextArea notesArea = new JTextArea(4, 22);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);

        JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
        form.add(new JLabel("Full name"));
        form.add(nameField);
        form.add(new JLabel("Birth date (optional, dd-MM-yyyy)"));
        form.add(birthDateField);
        form.add(new JLabel("Notes (optional)"));
        form.add(new JScrollPane(notesArea));

        int choice = JOptionPane.showConfirmDialog(this, form, "Add child",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        String fullName = nameField.getText().strip();
        if (fullName.isEmpty()) {
            showError("Add child", new IllegalArgumentException("Enter the child's name."));
            return;
        }

        LocalDate birthDate;
        try {
            String value = birthDateField.getText().strip();
            birthDate = value.isEmpty() ? null : LocalDate.parse(value, BIRTH_DATE_FORMATTER);
        } catch (DateTimeParseException exception) {
            showError("Add child", new IllegalArgumentException("Enter a valid birth date in dd-MM-yyyy format."));
            return;
        }

        ChildProfile child = new ChildProfile(null, fullName, birthDate, notesArea.getText().strip(), null);
        runWorker(createChildButton, "Add child", () -> therapistService.createChildProfile(child), created -> {
            setActiveChild(created);
            childSearchField.setText("");
            refreshChildren("");
        });
    }

    private void setActiveChild(ChildProfile child) {
        ChildProfile previous = activeChild;
        activeChild = child;
        activeChildLabel.setText(child == null
                ? "Active child: none"
                : "Active child: " + child.getFullName());
        firePropertyChange("activeChild", previous, child);
    }

    private void activateImportedResponseChild(ChildProfile child) {
        setActiveChild(child);
        childSearchField.setText("");
        refreshChildren("");
    }

    private <T> void runWorker(javax.swing.AbstractButton trigger, String operation,
            Callable<T> task, Consumer<T> onSuccess) {
        if (childManagementBusy || !trigger.isEnabled()) {
            return;
        }
        childManagementBusy = true;
        setChildManagementControlsEnabled(false);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    onSuccess.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(operation, exception);
                } catch (ExecutionException exception) {
                    showError(operation, exception.getCause() == null ? exception : exception.getCause());
                } catch (RuntimeException exception) {
                    showError(operation, exception);
                } finally {
                    childManagementBusy = false;
                    setChildManagementControlsEnabled(true);
                    if (pendingChildSearch != null) {
                        String query = pendingChildSearch;
                        pendingChildSearch = null;
                        refreshChildren(query);
                    }
                }
            }
        }.execute();
    }

    private void setChildManagementControlsEnabled(boolean enabled) {
        childSearchField.setEnabled(enabled);
        searchButton.setEnabled(enabled);
        createChildButton.setEnabled(enabled);
        childList.setEnabled(enabled);
        deleteChildButton.setEnabled(enabled && childList.getSelectedValue() != null);
    }

    private void showError(String operation, Throwable error) {
        String details = error.getMessage();
        if (details == null || details.isBlank()) {
            details = "Please try again or contact support.";
        }
        String message = error instanceof SQLException
                ? "The data could not be saved or loaded."
                : "Please check the provided information.";
        JOptionPane.showMessageDialog(this, operation + " failed. " + message + "\n" + details,
                "Unable to complete operation", JOptionPane.ERROR_MESSAGE);
    }

    private enum Role {
        THERAPIST,
        PARENT
    }

    private static class ChildListCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof ChildProfile child) {
                String birthDate = child.getBirthDate() == null ? ""
                        : ", " + child.getBirthDate().format(BIRTH_DATE_FORMATTER);
                setText(child.getFullName() + birthDate);
            }
            return this;
        }
    }
}
