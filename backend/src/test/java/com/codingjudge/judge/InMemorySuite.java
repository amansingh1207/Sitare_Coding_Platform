package com.codingjudge.judge;

import com.codingjudge.model.entity.Problem;
import com.codingjudge.model.entity.TestCase;
import com.codingjudge.repository.TestCaseContent;
import com.codingjudge.repository.TestCaseOutline;

import java.util.List;

/** Serves a problem's own test case list, and counts how often text is read. */
class InMemorySuite implements TestSuiteSource {

    int contentReads;

    @Override
    public List<TestCaseOutline> outlines(Problem problem) {
        return problem.getTestCases().stream()
                .map(t -> new TestCaseOutline(t.getId(), t.getSample(), t.getSortOrder(),
                        t.getInputData().length(), t.getExpectedOutput().length()))
                .toList();
    }

    @Override
    public TestCaseContent content(Problem problem, Long testCaseId) {
        contentReads++;
        TestCase found = problem.getTestCases().stream()
                .filter(t -> t.getId().equals(testCaseId)).findFirst().orElseThrow();
        return new TestCaseContent(found.getInputData(), found.getExpectedOutput());
    }
}
