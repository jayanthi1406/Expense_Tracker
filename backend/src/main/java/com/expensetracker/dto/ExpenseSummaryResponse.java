package com.expensetracker.dto;

import com.expensetracker.model.Expense;

import java.math.BigDecimal;
import java.util.List;

public record ExpenseSummaryResponse(
        List<Expense> expenses,
        BigDecimal totalExpenses,
        Integer transactionCount) {
}
