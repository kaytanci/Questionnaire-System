package com.otqms.ui;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

final class SwingWorkerRunner {
    private SwingWorkerRunner() {
    }

    static <T> void run(Component parent, JButton button, JLabel status, String operation, String busyMessage,
                        String successMessage, Callable<T> task, Consumer<T> onSuccess, Runnable onFinished,
                        JButton... additionalButtons) {
        if (!button.isEnabled()) {
            return;
        }
        button.setEnabled(false);
        for (JButton additionalButton : additionalButtons) {
            additionalButton.setEnabled(false);
        }
        status.setText(busyMessage);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    status.setText(successMessage);
                    onSuccess.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError(parent, operation, exception);
                    status.setText(operation + " failed");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                    showError(parent, operation, cause);
                    status.setText(operation + " failed");
                } catch (RuntimeException exception) {
                    showError(parent, operation, exception);
                    status.setText(operation + " failed");
                } finally {
                    button.setEnabled(true);
                    for (JButton additionalButton : additionalButtons) {
                        additionalButton.setEnabled(true);
                    }
                    onFinished.run();
                }
            }
        }.execute();
    }

    private static void showError(Component parent, String operation, Throwable error) {
        String details = error.getMessage();
        if (details == null || details.isBlank()) {
            details = error.getClass().getSimpleName();
        }
        JOptionPane.showMessageDialog(parent, operation + " failed:\n" + details,
                "Unable to complete operation", JOptionPane.ERROR_MESSAGE);
    }
}
