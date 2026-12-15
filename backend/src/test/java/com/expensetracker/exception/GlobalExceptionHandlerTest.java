package com.expensetracker.exception;

import com.expensetracker.model.Expense;
import com.expensetracker.service.ExpenseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExpenseService expenseService;

    @Test
    void invalidDescriptionReturnsFieldValidationError() throws Exception {
        postRequest(request(" ", "1.00", "Food", "2026-12-15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.description").exists())
                .andExpect(jsonPath("$.path").value("/api/expenses"));
    }

    @Test
    void zeroAmountReturnsFieldValidationError() throws Exception {
        postRequest(request("Lunch", "0", "Food", "2026-12-15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.amount").exists());
    }

    @Test
    void negativeAmountReturnsFieldValidationError() throws Exception {
        postRequest(request("Lunch", "-2", "Food", "2026-12-15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.amount").exists());
    }

    @Test
    void missingCategoryReturnsFieldValidationError() throws Exception {
        postRequest(request("Lunch", "2.00", null, "2026-12-15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.category").exists());
    }

    @Test
    void missingDateReturnsFieldValidationError() throws Exception {
        postRequest(request("Lunch", "2.00", "Food", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.date").exists());
    }

    @Test
    void malformedJsonReturnsSafeBadRequest() throws Exception {
        mockMvc.perform(post("/api/expenses").contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed or unreadable request body"))
                .andExpect(jsonPath("$.validationErrors").doesNotExist());
    }

    @Test
    void invalidDateFormatReturnsBadRequest() throws Exception {
        postRequest(request("Lunch", "2.00", "Food", "15-12-2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed or unreadable request body"));
    }

    @Test
    void missingExpenseReturnsNotFoundWithReason() throws Exception {
        when(expenseService.deleteExpense(100L)).thenReturn(false);

        mockMvc.perform(delete("/api/expenses/100"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Expense not found"))
                .andExpect(jsonPath("$.path").value("/api/expenses/100"));
    }

    @Test
    void successfulRequestsKeepTheirExistingResponseShape() throws Exception {
        Expense expense = new Expense(1L, "Lunch", new BigDecimal("2.00"), "Food",
                LocalDate.of(2026, 12, 15));
        when(expenseService.getAllExpenses()).thenReturn(List.of(expense));
        when(expenseService.getTotalExpenses()).thenReturn(new BigDecimal("2.00"));
        when(expenseService.getTransactionCount()).thenReturn(1);

        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenses[0].id").value(1))
                .andExpect(jsonPath("$.totalExpenses").value(2.00))
                .andExpect(jsonPath("$.transactionCount").value(1));
    }

    @Test
    void unexpectedExceptionReturnsSafeInternalServerError() throws Exception {
        when(expenseService.getAllExpenses()).thenThrow(new IllegalStateException("internal implementation detail"));

        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.path").value("/api/expenses"))
                .andExpect(jsonPath("$.validationErrors").doesNotExist())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("implementation detail"))));
    }

    private org.springframework.test.web.servlet.ResultActions postRequest(String body) throws Exception {
        return mockMvc.perform(post("/api/expenses")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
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
