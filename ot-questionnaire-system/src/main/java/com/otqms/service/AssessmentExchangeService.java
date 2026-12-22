package com.otqms.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Serializes and validates assessment and response packages for file exchange. */
public class AssessmentExchangeService {
    private final ObjectMapper objectMapper;

    public AssessmentExchangeService() {
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
    }

    public void exportAssessment(AssessmentExportPackage assessment, Path destination) throws IOException {
        ensureAssessmentId(assessment);
        validateAssessment(assessment);
        objectMapper.writeValue(destination.toFile(), assessment);
    }

    public String exportAssessment(AssessmentExportPackage assessment) throws IOException {
        ensureAssessmentId(assessment);
        validateAssessment(assessment);
        return objectMapper.writeValueAsString(assessment);
    }

    public AssessmentExportPackage importAssessment(Path source) throws IOException {
        return importAssessment(objectMapper.readTree(source.toFile()));
    }

    public AssessmentExportPackage importAssessment(String json) throws IOException {
        return importAssessment(objectMapper.readTree(json));
    }

    public void exportResponse(ResponseExportPackage response, Path destination) throws IOException {
        validateResponse(response);
        objectMapper.writeValue(destination.toFile(), response);
    }

    public String exportResponse(ResponseExportPackage response) throws IOException {
        validateResponse(response);
        return objectMapper.writeValueAsString(response);
    }

    public ResponseExportPackage importResponse(Path source) throws IOException {
        return importResponse(objectMapper.readTree(source.toFile()));
    }

    public ResponseExportPackage importResponse(String json) throws IOException {
        return importResponse(objectMapper.readTree(json));
    }

    public ResponseExportPackage importResponse(Path source, AssessmentExportPackage assessment) throws IOException {
        return validateResponseForAssessment(importResponse(source), assessment);
    }

    public ResponseExportPackage importResponse(String json, AssessmentExportPackage assessment) throws IOException {
        return validateResponseForAssessment(importResponse(json), assessment);
    }

    private AssessmentExportPackage importAssessment(JsonNode root) throws IOException {
        requireObject(root, "assessment package");
        requireNonBlankText(root, "assessmentId");
        requireNonBlankText(root, "childName");
        requireNonBlankText(root, "questionnaireTitle");
        requireNonBlankText(root, "assignedAt");
        validateQuestionEntries(requireArray(root, "questions"));

        AssessmentExportPackage assessment = objectMapper.treeToValue(root, AssessmentExportPackage.class);
        validateAssessment(assessment);
        return assessment;
    }

    private ResponseExportPackage importResponse(JsonNode root) throws IOException {
        requireObject(root, "response package");
        requireNonBlankText(root, "assessmentId");
        requireNonBlankText(root, "submittedAt");
        validateAnswerEntries(requireArray(root, "answers"));

        ResponseExportPackage response = objectMapper.treeToValue(root, ResponseExportPackage.class);
        validateResponse(response);
        return response;
    }

    private static ResponseExportPackage validateResponseForAssessment(ResponseExportPackage response,
                                                                        AssessmentExportPackage assessment)
            throws ExchangeValidationException {
        validateAssessment(assessment);
        if (!response.getAssessmentId().equals(assessment.getAssessmentId())) {
            throw new ExchangeValidationException("Response assessmentId does not match the assessment");
        }

        Set<Integer> questionNumbers = new HashSet<>();
        for (AssessmentExportPackage.Question question : assessment.getQuestions()) {
            questionNumbers.add(question.getQuestionNumber());
        }
        for (ResponseExportPackage.Answer answer : response.getAnswers()) {
            if (!questionNumbers.contains(answer.getQuestionNumber())) {
                throw new ExchangeValidationException("Response contains unknown questionNumber: "
                        + answer.getQuestionNumber());
            }
        }
        return response;
    }

    private static void ensureAssessmentId(AssessmentExportPackage assessment)
            throws ExchangeValidationException {
        if (assessment == null) {
            throw new ExchangeValidationException("Assessment package is required");
        }
        if (assessment.getAssessmentId() == null || assessment.getAssessmentId().isBlank()) {
            assessment.setAssessmentId(UUID.randomUUID().toString());
        } else {
            assessment.setAssessmentId(assessment.getAssessmentId().trim());
        }
    }

    private static void validateAssessment(AssessmentExportPackage assessment) throws ExchangeValidationException {
        if (assessment == null) {
            throw new ExchangeValidationException("Assessment package is required");
        }
        requireNonBlank(assessment.getAssessmentId(), "assessmentId");
        requireNonBlank(assessment.getChildName(), "childName");
        requireNonBlank(assessment.getQuestionnaireTitle(), "questionnaireTitle");
        if (assessment.getAssignedAt() == null) {
            throw new ExchangeValidationException("assignedAt is required");
        }
        if (assessment.getQuestions() == null || assessment.getQuestions().isEmpty()) {
            throw new ExchangeValidationException("At least one question is required");
        }

        Set<Integer> questionNumbers = new HashSet<>();
        for (AssessmentExportPackage.Question question : assessment.getQuestions()) {
            if (question == null || question.getQuestionNumber() < 1) {
                throw new ExchangeValidationException("Each question must have a positive questionNumber");
            }
            if (!questionNumbers.add(question.getQuestionNumber())) {
                throw new ExchangeValidationException("Duplicate questionNumber: " + question.getQuestionNumber());
            }
            requireNonBlank(question.getQuestionText(), "questionText");
        }
    }

    private static void validateResponse(ResponseExportPackage response) throws ExchangeValidationException {
        if (response == null) {
            throw new ExchangeValidationException("Response package is required");
        }
        requireNonBlank(response.getAssessmentId(), "assessmentId");
        if (response.getSubmittedAt() == null) {
            throw new ExchangeValidationException("submittedAt is required");
        }
        if (response.getAnswers() == null) {
            throw new ExchangeValidationException("answers is required");
        }

        Set<Integer> questionNumbers = new HashSet<>();
        for (ResponseExportPackage.Answer answer : response.getAnswers()) {
            if (answer == null || answer.getQuestionNumber() < 1) {
                throw new ExchangeValidationException("Each answer must have a positive questionNumber");
            }
            if (!questionNumbers.add(answer.getQuestionNumber())) {
                throw new ExchangeValidationException("Duplicate answer questionNumber: "
                        + answer.getQuestionNumber());
            }
        }
    }

    private static void requireObject(JsonNode root, String fieldName) throws ExchangeValidationException {
        if (root == null || !root.isObject()) {
            throw new ExchangeValidationException(fieldName + " must be a JSON object");
        }
    }

    private static void requireNonBlankText(JsonNode root, String fieldName) throws ExchangeValidationException {
        JsonNode value = root.get(fieldName);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new ExchangeValidationException(fieldName + " must be a non-blank string");
        }
    }

    private static JsonNode requireArray(JsonNode root, String fieldName) throws ExchangeValidationException {
        JsonNode value = root.get(fieldName);
        if (value == null || !value.isArray()) {
            throw new ExchangeValidationException(fieldName + " must be a JSON array");
        }
        for (JsonNode entry : value) {
            if (entry == null || !entry.isObject()) {
                throw new ExchangeValidationException("Each " + fieldName + " entry must be a JSON object");
            }
        }
        return value;
    }

    private static void validateQuestionEntries(JsonNode questions) throws ExchangeValidationException {
        for (JsonNode question : questions) {
            requirePositiveInteger(question, "questionNumber");
            requireNonBlankText(question, "questionText");
            JsonNode sectionName = question.get("sectionName");
            if (sectionName != null && !sectionName.isNull() && !sectionName.isTextual()) {
                throw new ExchangeValidationException("sectionName must be a string or null");
            }
        }
    }

    private static void validateAnswerEntries(JsonNode answers) throws ExchangeValidationException {
        for (JsonNode answer : answers) {
            requirePositiveInteger(answer, "questionNumber");
            JsonNode answerText = answer.get("answerText");
            if (answerText == null || (!answerText.isNull() && !answerText.isTextual())) {
                throw new ExchangeValidationException("answerText must be a string or null");
            }
        }
    }

    private static void requirePositiveInteger(JsonNode object, String fieldName)
            throws ExchangeValidationException {
        JsonNode value = object.get(fieldName);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < 1) {
            throw new ExchangeValidationException(fieldName + " must be a positive integer");
        }
    }

    private static void requireNonBlank(String value, String fieldName) throws ExchangeValidationException {
        if (value == null || value.isBlank()) {
            throw new ExchangeValidationException(fieldName + " is required");
        }
    }
}
