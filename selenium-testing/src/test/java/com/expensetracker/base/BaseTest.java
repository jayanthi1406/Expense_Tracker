package com.expensetracker.base;

import java.nio.file.Files;
import java.nio.file.Path;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;

public class BaseTest {

    protected WebDriver driver;

    protected String appBaseUrl() {
        String configured = System.getProperty("app.base.url");

        if (configured == null || configured.isBlank()) {
            configured = System.getenv("APP_BASE_URL");
        }

        if (configured == null || configured.isBlank()) {
            configured = "http://localhost:5500";
        }

        return configured.replaceAll("/+$", "");
    }

    @BeforeMethod
    public void setUp() {
        ChromeOptions options = new ChromeOptions();

        options.addArguments("--headless=new");
        options.addArguments("--window-size=1920,1080");
        options.addArguments("--disable-gpu");
        options.addArguments("--no-sandbox");

        // Jenkins on Windows supplies the installed ChromeDriver path.
        // Local environments without this variable continue using Selenium Manager.
        String chromeDriverPath = System.getenv("CHROMEDRIVER_PATH");

        if (chromeDriverPath != null && !chromeDriverPath.isBlank()) {
            Path driverPath = Path.of(chromeDriverPath).toAbsolutePath().normalize();

            if (!Files.isRegularFile(driverPath)) {
                throw new IllegalStateException(
                    "ChromeDriver was configured but was not found at: " + driverPath
                );
            }

            System.setProperty("webdriver.chrome.driver", driverPath.toString());
        }

        driver = new ChromeDriver(options);
    }

    @AfterMethod
    public void tearDown() {
        if (driver != null) {
            driver.quit();
        }
    }
}
