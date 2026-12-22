package com.otqms;

import com.otqms.model.QuestionItem;
import com.otqms.service.PdfQuestionnaireParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PdfQuestionnaireParserTest {
    @TempDir
    Path tempDirectory;

    @Test
    void extractsQuestionFormatsSectionsAndMultilineText() throws Exception {
        Path pdfPath = tempDirectory.resolve("questionnaire.pdf");
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 750);
                for (String line : List.of(
                        "SELF-CARE SKILLS",
                        "1. Can the child dress without",
                        "assistance during the morning?",
                        "2) Can the child prepare a snack?",
                        "Q3: Can the child wash their hands?",
                        "4 - Can the child brush their teeth?")) {
                    content.showText(line);
                    content.newLineAtOffset(0, -18);
                }
                content.endText();
            }
            document.save(pdfPath.toFile());
        }

        List<QuestionItem> questions = new PdfQuestionnaireParser().parse(pdfPath);

        assertEquals(4, questions.size());
        assertEquals("SELF-CARE SKILLS", questions.getFirst().getSectionName());
        assertEquals("Can the child dress without assistance during the morning?",
                questions.getFirst().getQuestionText());
        assertEquals(List.of(1, 2, 3, 4), questions.stream().map(QuestionItem::getQuestionNumber).toList());
    }

    @Test
    void usesGeneralSectionWhenNoHeadingIsPresent() {
        List<QuestionItem> questions = new PdfQuestionnaireParser().parseText(
                "Please complete this form before the appointment.\n1. First question\n2) Second question");

        assertEquals("General", questions.getFirst().getSectionName());
        assertEquals(2, questions.size());
    }
}
