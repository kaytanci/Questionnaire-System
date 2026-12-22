package com.otqms;

import com.otqms.config.DatabaseManager;
import com.otqms.repository.AssessmentRepository;
import com.otqms.repository.ChildRepository;
import com.otqms.repository.QuestionnaireRepository;
import com.otqms.service.AssessmentExchangeService;
import com.otqms.service.ParentAssessmentService;
import com.otqms.service.PdfQuestionnaireParser;
import com.otqms.service.QuestionGapDetector;
import com.otqms.service.TherapistService;
import com.otqms.ui.MainFrame;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

/** Application entry point. */
public final class MainApp {
    private MainApp() {
    }

    public static void main(String[] args) {
        DatabaseManager databaseManager = new DatabaseManager(Path.of(
                System.getProperty("user.home"), ".ot-questionnaire-system", "otqms.db"));
        try {
            databaseManager.initializeDatabase();
        } catch (IOException | SQLException exception) {
            String message = "Unable to initialize the local database:\n" + exception.getMessage();
            System.err.println(message);
            SwingUtilities.invokeLater(() ->
                    JOptionPane.showMessageDialog(null, message, "Startup error", JOptionPane.ERROR_MESSAGE));
            return;
        }

        ChildRepository childRepository = new ChildRepository(databaseManager);
        QuestionnaireRepository questionnaireRepository = new QuestionnaireRepository(databaseManager);
        AssessmentRepository assessmentRepository = new AssessmentRepository(databaseManager);
        AssessmentExchangeService exchangeService = new AssessmentExchangeService();
        TherapistService therapistService = new TherapistService(
                childRepository,
                questionnaireRepository,
                assessmentRepository,
                new PdfQuestionnaireParser(),
                new QuestionGapDetector(),
                exchangeService);
        ParentAssessmentService parentAssessmentService = new ParentAssessmentService(
                childRepository, questionnaireRepository, assessmentRepository, exchangeService);

        SwingUtilities.invokeLater(() -> {
            applySystemLookAndFeel();
            MainFrame mainFrame = new MainFrame(therapistService, parentAssessmentService);
            mainFrame.setVisible(true);
        });
    }

    private static void applySystemLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException
                 | UnsupportedLookAndFeelException exception) {
            System.err.println("Unable to apply system look and feel: " + exception.getMessage());
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (ClassNotFoundException | InstantiationException | IllegalAccessException
                     | UnsupportedLookAndFeelException fallbackException) {
                System.err.println("Unable to apply fallback look and feel: " + fallbackException.getMessage());
            }
        }
    }
}
