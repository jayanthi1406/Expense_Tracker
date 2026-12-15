package com.expensetracker.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** An immutable expense entry. */
public record Expense(
        Long id,
        String description,
        BigDecimal amount,
        String category,
        LocalDate date) {
}
