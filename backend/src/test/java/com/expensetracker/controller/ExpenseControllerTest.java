package com.expensetracker.controller;

import com.expensetracker.model.Expense;
import com.expensetracker.service.ExpenseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ExpenseController.class)
class ExpenseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExpenseService expenseService;

    @Test
    void getReturnsExpensesTotalAndTransactionCount() throws Exception {
        Expense expense = expense(1L, "Lunch", "12.50", "Food");
        when(expenseService.getAllExpenses()).thenReturn(List.of(expense));
        when(expenseService.getTotalExpenses()).thenReturn(new BigDecimal("12.50"));
        when(expenseService.getTransactionCount()).thenReturn(1);

        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenses[0].id").value(1))
                .andExpect(jsonPath("$.expenses[0].description").value("Lunch"))
                .andExpect(jsonPath("$.totalExpenses").value(12.50))
                .andExpect(jsonPath("$.transactionCount").value(1));
    }

    @Test
    void getHandlesEmptyCollection() throws Exception {
        when(expenseService.getAllExpenses()).thenReturn(List.of());
        when(expenseService.getTotalExpenses()).thenReturn(BigDecimal.ZERO);
        when(expenseService.getTransactionCount()).thenReturn(0);

        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenses").isEmpty())
                .andExpect(jsonPath("$.totalExpenses").value(0))
                .andExpect(jsonPath("$.transactionCount").value(0));
    }

    @Test
    void postCreatesValidExpenseAndReturnsCreatedStatus() throws Exception {
        Expense created = expense(42L, "Lunch", "12.50", "Food");
        when(expenseService.addExpense(
                "Lunch", new BigDecimal("12.50"), "Food", LocalDate.of(2026, 12, 15)))
                .thenReturn(created);

        mockMvc.perform(post("/api/expenses")
                        .contentType("application/json")
                        .content(validRequest()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.description").value("Lunch"))
                .andExpect(jsonPath("$.amount").value(12.50));
    }

    @Test
    void postRejectsBlankDescription() throws Exception {
        mockMvc.perform(post("/api/expenses").contentType("application/json")
                        .content(request(" ", "12.50", "Food", "2026-12-15")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void postRejectsZeroOrNegativeAmount() throws Exception {
        for (String amount : List.of("0", "-1")) {
            mockMvc.perform(post("/api/expenses").contentType("application/json")
                            .content(request("Lunch", amount, "Food", "2026-12-15")))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void postRejectsMissingCategory() throws Exception {
        mockMvc.perform(post("/api/expenses").contentType("application/json")
                        .content(request("Lunch", "12.50", null, "2026-12-15")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void postRejectsMissingDate() throws Exception {
        mockMvc.perform(post("/api/expenses").contentType("application/json")
                        .content(request("Lunch", "12.50", "Food", null)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteReturnsNoContentForExistingExpense() throws Exception {
        when(expenseService.deleteExpense(9L)).thenReturn(true);

        mockMvc.perform(delete("/api/expenses/9"))
                .andExpect(status().isNoContent());

        verify(expenseService).deleteExpense(9L);
    }

    @Test
    void deleteReturnsNotFoundForUnknownExpense() throws Exception {
        when(expenseService.deleteExpense(999L)).thenReturn(false);

        mockMvc.perform(delete("/api/expenses/999"))
                .andExpect(status().isNotFound());
    }

    private static Expense expense(Long id, String description, String amount, String category) {
        return new Expense(id, description, new BigDecimal(amount), category,
                LocalDate.of(2026, 12, 15));
    }

    private static String validRequest() {
        return request("Lunch", "12.50", "Food", "2026-12-15");
    }

    private static String request(String description, String amount, String category, String date) {
        return "{\"description\":" + jsonValue(description)
                + ",\"amount\":" + jsonValue(amount)
                + ",\"category\":" + jsonValue(category)
                + ",\"date\":" + jsonValue(date) + "}";
    }

    private static String jsonValue(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }
}
