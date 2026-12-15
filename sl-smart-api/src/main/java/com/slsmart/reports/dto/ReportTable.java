package com.slsmart.reports.dto;

import java.time.Instant;
import java.util.List;

public record ReportTable(ReportKind kind, Instant from, Instant to, List<String> headers, List<List<String>> rows) {
}
