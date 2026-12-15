package com.expensetracker.service;

import com.expensetracker.model.Expense;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class ExpenseService {

    private final List<Expense> expenses = new ArrayList<>();
    private long nextId = 1;

    public synchronized List<Expense> getAllExpenses() {
        return List.copyOf(expenses);
    }

    public synchronized Expense addExpense(
            String description,
            BigDecimal amount,
            String category,
            LocalDate date) {
        Expense expense = new Expense(nextId++, description, amount, category, date);
        expenses.add(expense);
        return expense;
    }

    public synchronized boolean deleteExpense(Long id) {
        return expenses.removeIf(expense -> Objects.equals(expense.id(), id));
    }

    public synchronized BigDecimal getTotalExpenses() {
        return expenses.stream()
                .map(Expense::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public synchronized int getTransactionCount() {
        return expenses.size();
    }
}
