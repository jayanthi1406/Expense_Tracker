package com.expensetracker.tests;

import org.testng.Assert;
import org.testng.annotations.Test;

import com.expensetracker.base.BaseTest;

public class BrowserTest extends BaseTest {

    @Test
    public void launchExpenseTracker() {
        driver.get(appBaseUrl());

        String title = driver.getTitle();

        Assert.assertEquals(title, "Expense Tracker");

        System.out.println("Expense Tracker launched successfully at " + appBaseUrl());
    }
}
