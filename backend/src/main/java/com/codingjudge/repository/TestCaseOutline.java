package com.codingjudge.repository;

/**
 * Everything about a test case except its text.
 *
 * <p>Suites run to tens of megabytes, so code that only needs identity and
 * order must not pull the TEXT columns. The lengths let callers notice a
 * changed suite without reading it.
 */
public record TestCaseOutline(Long id, Boolean sample, Integer sortOrder,
                              Integer inputLength, Integer outputLength) {
}
