package com.otqms.service;

import com.otqms.model.QuestionItem;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts numbered questions and section headings from selectable-text PDF files. */
public class PdfQuestionnaireParser {
    private static final String DEFAULT_SECTION = "General";
    private static final Pattern QUESTION_START = Pattern.compile(
            "^(?:Q\\s*)?(\\d+)(?:[.)](?!\\d)\\s*|:(?!\\d)\\s*|\\s+-\\s+)(.*)$",
            Pattern.CASE_INSENSITIVE);

    public List<QuestionItem> parse(Path pdfPath) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            PDFTextStripper textStripper = new PDFTextStripper();
            textStripper.setSortByPosition(true);
            return parseText(textStripper.getText(document));
        }
    }

    public List<QuestionItem> parseText(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        String normalizedText = text.replace("\r\n", "\n").replace('\r', '\n').replace('\f', '\n');
        List<QuestionItem> questions = new ArrayList<>();
        List<String> currentText = new ArrayList<>();
        String currentSection = DEFAULT_SECTION;
        int currentNumber = -1;

        for (String rawLine : normalizedText.split("\n")) {
            String line = rawLine.strip();
            if (line.isEmpty()) {
                continue;
            }

            Matcher matcher = QUESTION_START.matcher(line);
            if (matcher.matches()) {
                addQuestion(questions, currentNumber, currentSection, currentText);
                currentNumber = Integer.parseInt(matcher.group(1));
                currentText = new ArrayList<>();
                appendText(currentText, matcher.group(2));
            } else if (looksLikeSectionHeading(line)) {
                addQuestion(questions, currentNumber, currentSection, currentText);
                currentNumber = -1;
                currentText = new ArrayList<>();
                currentSection = line;
            } else if (currentNumber >= 0) {
                appendText(currentText, line);
            }
        }

        addQuestion(questions, currentNumber, currentSection, currentText);
        return List.copyOf(questions);
    }

    private static void addQuestion(List<QuestionItem> questions, int questionNumber, String sectionName,
                                    List<String> questionText) {
        if (questionNumber < 0 || questionText.isEmpty()) {
            return;
        }
        questions.add(new QuestionItem(null, null, sectionName, questionNumber,
                String.join(" ", questionText).strip(), questions.size()));
    }

    private static void appendText(List<String> questionText, String line) {
        String continuation = line.strip();
        if (continuation.isEmpty()) {
            return;
        }
        int lastIndex = questionText.size() - 1;
        if (lastIndex >= 0 && questionText.get(lastIndex).endsWith("-")) {
            questionText.set(lastIndex, questionText.get(lastIndex).substring(0,
                    questionText.get(lastIndex).length() - 1) + continuation);
        } else {
            questionText.add(continuation);
        }
    }

    private static boolean looksLikeSectionHeading(String line) {
        if (line.length() > 80 || line.endsWith(".") || line.endsWith("?") || line.endsWith("!")) {
            return false;
        }
        if (line.endsWith(":")) {
            return true;
        }
        if (line.equals(line.toUpperCase(Locale.ROOT))) {
            return true;
        }
        String[] words = line.split("\\s+");
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            int firstLetter = 0;
            while (firstLetter < word.length() && !Character.isLetter(word.charAt(firstLetter))) {
                firstLetter++;
            }
            if (firstLetter < word.length() && !Character.isUpperCase(word.charAt(firstLetter))) {
                return false;
            }
        }
        return words.length > 1;
    }
}
