package com.talan.finrag.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record FinancialTestSuite(
        @JsonProperty("test_suite") String testSuite,
        int total,
        List<FinancialTestCase> cases
) {}
