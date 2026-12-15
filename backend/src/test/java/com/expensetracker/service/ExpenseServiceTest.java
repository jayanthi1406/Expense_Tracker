package com.expensetracker.service;

import com.expensetracker.model.Expense;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpenseServiceTest {

    private final ExpenseService expenseService = new ExpenseService();

    @Test
    void addsExpenseAndReturnsCreatedEntry() {
        Expense expense = add("Lunch", "12.50", "Food");

        assertEquals(1L, expense.id());
        assertEquals("Lunch", expense.description());
        assertEquals(new BigDecimal("12.50"), expense.amount());
        assertEquals("Food", expense.category());
        assertEquals(LocalDate.of(2026, 12, 15), expense.date());
        assertEquals(List.of(expense), expenseService.getAllExpenses());
    }

    @Test
    void generatesUniqueIdsAndDoesNotReuseDeletedIds() {
        Expense first = add("First", "1.00", "Other");
        Expense second = add("Second", "2.00", "Other");
        expenseService.deleteExpense(first.id());
        Expense third = add("Third", "3.00", "Other");

        assertNotEquals(first.id(), second.id());
        assertNotEquals(second.id(), third.id());
        assertTrue(third.id() > second.id());
    }

    @Test
    void retrievesAllExpenses() {
        Expense first = add("Coffee", "3.25", "Food");
        Expense second = add("Bus", "2.75", "Travel");

        assertEquals(List.of(first, second), expenseService.getAllExpenses());
    }

    @Test
    void deletesExistingExpense() {
        Expense expense = add("Book", "8.00", "Education");

        assertTrue(expenseService.deleteExpense(expense.id()));
        assertTrue(expenseService.getAllExpenses().isEmpty());
    }

    @Test
    void returnsFalseWhenDeletingNonexistentExpense() {
        assertFalse(expenseService.deleteExpense(999L));
    }

    @Test
    void calculatesTotalUsingBigDecimal() {
        add("First", "10.10", "Other");
        add("Second", "0.20", "Other");

        assertEquals(new BigDecimal("10.30"), expenseService.getTotalExpenses());
    }

    @Test
    void returnsZeroTotalWhenThereAreNoExpenses() {
        assertEquals(BigDecimal.ZERO, expenseService.getTotalExpenses());
    }

    @Test
    void returnsCurrentTransactionCount() {
        Expense expense = add("First", "1.00", "Other");
        add("Second", "2.00", "Other");

        assertEquals(2, expenseService.getTransactionCount());
        expenseService.deleteExpense(expense.id());
        assertEquals(1, expenseService.getTransactionCount());
    }

    @Test
    void retrievedExpenseSnapshotCannotModifyInternalStorage() {
        add("Stored", "4.00", "Other");
        List<Expense> snapshot = expenseService.getAllExpenses();

        assertThrows(UnsupportedOperationException.class, () -> snapshot.clear());
        assertEquals(1, expenseService.getTransactionCount());
    }

    private Expense add(String description, String amount, String category) {
        return expenseService.addExpense(
                description,
                new BigDecimal(amount),
                category,
                LocalDate.of(2026, 12, 15));
    }
}
