package com.codingjudge.repository;

/** The text of one test case, read without creating a managed entity. */
public record TestCaseContent(String inputData, String expectedOutput) {
}
