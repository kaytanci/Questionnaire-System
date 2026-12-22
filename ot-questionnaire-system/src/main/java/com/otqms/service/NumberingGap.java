package com.otqms.service;

/** A missing question number detected in an ordered questionnaire. */
public record NumberingGap(int expectedNumber, int actualNumber, Integer afterQuestionNumber, String sectionName) {
}
