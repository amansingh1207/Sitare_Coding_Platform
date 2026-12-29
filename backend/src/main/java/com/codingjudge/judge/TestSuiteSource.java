package com.codingjudge.judge;

import com.codingjudge.model.entity.Problem;
import com.codingjudge.repository.TestCaseContent;
import com.codingjudge.repository.TestCaseOutline;
import com.codingjudge.repository.TestCaseRepository;

import java.util.List;

/**
 * Reads a problem's test suite one case at a time, so a suite far larger than
 * the heap can still be hashed and packaged.
 */
interface TestSuiteSource {

    List<TestCaseOutline> outlines(Problem problem);

    TestCaseContent content(Problem problem, Long testCaseId);

    /**
     * Content comes back as a projection, not an entity: an open persistence
     * context (web requests) would otherwise keep every loaded case alive.
     */
    static TestSuiteSource from(TestCaseRepository repository) {
        return new TestSuiteSource() {
            @Override
            public List<TestCaseOutline> outlines(Problem problem) {
                return repository.findOutlinesByProblemId(problem.getId());
            }

            @Override
            public TestCaseContent content(Problem problem, Long testCaseId) {
                return repository.findContentById(testCaseId)
                        .orElseThrow(() -> new IllegalStateException(
                                "Test case vanished: " + testCaseId));
            }
        };
    }
}
