
package com.expensetracker.tests;

import java.time.LocalDate;
import java.time.Duration;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;

import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.expensetracker.base.BaseTest;

public class ExpenseTest extends BaseTest {

    WebDriverWait wait;
    String testEmail;

    // Open application
    private void openApp() {
        driver.get("http://localhost:5500");
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    // Register a new test user
    private void signup() {
        openApp();

        testEmail = "test" + System.currentTimeMillis() + "@gmail.com";

        driver.findElement(By.id("tab-signup")).click();
        driver.findElement(By.id("signup-name")).sendKeys("Test User");
        driver.findElement(By.id("signup-email")).sendKeys(testEmail);
        driver.findElement(By.id("signup-password")).sendKeys("test123");
        driver.findElement(By.id("signup-confirm")).sendKeys("test123");

        driver.findElement(
                By.xpath("//button[text()='Create Account']")
        ).click();

        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.id("app-shell")
        ));
    }

    // Set date reliably and add an expense
    private void addExpense() {
        signup();

        driver.findElement(By.id("description"))
                .sendKeys("Selenium Test Expense");

        driver.findElement(By.id("amount"))
                .sendKeys("500");

        // Set date using JavaScript to avoid date-format issues
        WebElement dateField = driver.findElement(By.id("date"));
        String today = LocalDate.now().toString();

        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].value = arguments[1];" +
                "arguments[0].dispatchEvent(new Event('input', {bubbles:true}));" +
                "arguments[0].dispatchEvent(new Event('change', {bubbles:true}));",
                dateField, today
        );

        driver.findElement(By.id("category"))
                .sendKeys("Food");

        // Print form values before submission
        System.out.println("\n========== SELENIUM FORM VALUES ==========");

        System.out.println("DESCRIPTION: " +
                driver.findElement(By.id("description"))
                        .getDomProperty("value"));

        System.out.println("AMOUNT: " +
                driver.findElement(By.id("amount"))
                        .getDomProperty("value"));

        System.out.println("CATEGORY: " +
                driver.findElement(By.id("category"))
                        .getDomProperty("value"));

        System.out.println("DATE: " +
                dateField.getDomProperty("value"));

        System.out.println("==========================================");

        // Submit expense
        driver.findElement(By.id("submit-btn")).click();

        // Wait for either success or error
        try {
            wait.until(ExpectedConditions.or(
                    ExpectedConditions.textToBePresentInElementLocated(
                            By.id("expense-tbody"),
                            "Selenium Test Expense"
                    ),
                    ExpectedConditions.visibilityOfElementLocated(
                            By.id("global-error")
                    )
            ));
        } catch (Exception e) {
            System.out.println("Timed out waiting for expense response.");
        }

        // Print diagnostics
        System.out.println("\n========== EXPENSE TEST DIAGNOSTICS ==========");
        System.out.println("CURRENT URL: " + driver.getCurrentUrl());

        System.out.println("EXPENSE TABLE: " +
                driver.findElement(By.id("expense-tbody")).getText());

        System.out.println("GLOBAL ERROR: " +
                driver.findElement(By.id("global-error")).getText());

        System.out.println("AUTH ERROR: " +
                driver.findElement(By.id("auth-error")).getText());

        System.out.println("==============================================");
    }

    // Test 1: Application launch
    @Test
    public void testApplicationLaunch() {
        openApp();

        Assert.assertEquals(
                driver.getTitle(),
                "Expense Tracker"
        );

        Assert.assertTrue(
                driver.findElement(By.id("auth-view")).isDisplayed()
        );
    }

    // Test 2: User signup
    @Test
    public void testUserSignup() {
        signup();

        Assert.assertTrue(
                driver.findElement(By.id("app-shell")).isDisplayed()
        );
    }

    // Test 3: User login
    @Test
    public void testUserLogin() {
        signup();

        driver.findElement(By.id("logout-btn")).click();

        driver.findElement(By.id("login-email"))
                .sendKeys(testEmail);

        driver.findElement(By.id("login-password"))
                .sendKeys("test123");

        driver.findElement(
                By.xpath("//button[text()='Sign In']")
        ).click();

        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.id("app-shell")
        ));

        Assert.assertTrue(
                driver.findElement(By.id("app-shell")).isDisplayed()
        );
    }

    // Test 4: Add expense
    @Test
    public void testAddExpense() {
        addExpense();

        Assert.assertTrue(
                driver.findElement(By.id("expense-tbody"))
                        .getText()
                        .contains("Selenium Test Expense"),
                "Expense was not displayed in the table."
        );
    }

    // Test 5: Delete expense
    @Test
    public void testDeleteExpense() {
        addExpense();

        int before = driver.findElements(
                By.cssSelector("#expense-tbody .btn-delete")
        ).size();

        Assert.assertTrue(
                before > 0,
                "No expense available to delete."
        );

        driver.findElements(
                By.cssSelector("#expense-tbody .btn-delete")
        ).get(0).click();

        wait.until(ExpectedConditions.numberOfElementsToBe(
                By.cssSelector("#expense-tbody .btn-delete"),
                before - 1
        ));

        Assert.assertEquals(
                driver.findElements(
                        By.cssSelector("#expense-tbody .btn-delete")
                ).size(),
                before - 1
        );
    }

    // Test 6: Search expense
    @Test
    public void testSearchExpense() {
        addExpense();

        driver.findElement(By.id("search-input"))
                .sendKeys("Selenium Test Expense");

        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.id("expense-tbody"),
                "Selenium Test Expense"
        ));

        Assert.assertTrue(
                driver.findElement(By.id("expense-tbody"))
                        .getText()
                        .contains("Selenium Test Expense")
        );
    }

    // Test 7: Dashboard display
    @Test
    public void testDashboardTotal() {
        signup();

        Assert.assertTrue(
                driver.findElement(By.id("total-expenses")).isDisplayed()
        );

        Assert.assertTrue(
                driver.findElement(By.id("transaction-count")).isDisplayed()
        );
    }
}
