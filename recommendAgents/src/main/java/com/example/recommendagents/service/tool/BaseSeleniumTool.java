package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels;
import com.example.recommendagents.service.AgentLogService;
import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.interactions.Actions; // 引入Actions用于模拟鼠标
import org.openqa.selenium.WebElement; // 引入WebElement
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

import java.util.Collections;
import java.util.List;
import java.util.Random;

public abstract class BaseSeleniumTool implements SearchTool {

    private static final Logger logger = LoggerFactory.getLogger(AgentLogService.class);

    @Value("${crawler.timeout.seconds:30}") protected int timeoutSeconds;
    @Value("${crawler.headless:true}") protected boolean defaultHeadless;
    @Value("${search.browser.user-agent}") protected String userAgent;
    @Value("${search.browser.wait-load:2000}") protected long waitLoadMs;

    /**
     * 初始化浏览器
     * @param useHeadless 是否强制使用无头模式
     */
    protected WebDriver initBrowser(boolean useHeadless) {
//        WebDriverManager.chromedriver().setup();
        WebDriverManager.chromedriver().clearDriverCache();
        ChromeOptions options = new ChromeOptions();

        if (useHeadless) {
            options.addArguments("--headless=new");
        }

        // ============ 增强的反爬虫配置 ============
        // 1. 禁用自动化控制特征
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.setExperimentalOption("excludeSwitches", new String[]{"enable-automation"});
        options.setExperimentalOption("useAutomationExtension", false);

        // 2. 伪装插件列表和语言
        options.addArguments("--lang=zh-CN");

        // 3. 基础设置
        options.addArguments("--disable-gpu", "--no-sandbox", "--disable-dev-shm-usage");
        options.addArguments("user-agent=" + userAgent);
        options.addArguments("--ignore-certificate-errors");
        options.addArguments("--window-size=1920,1080");

        WebDriver driver = new ChromeDriver(options);

        // 4. 通过 CDP 命令移除 navigator.webdriver 标记
        // 有效防止网站通过 JS 检测 Selenium
        try {
            ((ChromeDriver) driver).executeCdpCommand("Page.addScriptToEvaluateOnNewDocument",
                    java.util.Map.of("source", """
                    Object.defineProperty(navigator, 'webdriver', {
                      get: () => undefined
                    })
                """)
            );
        } catch (Exception e) {
            logger.warn("CDP命令执行失败，反爬效果可能减弱: " + e.getMessage());
        }

        return driver;
    }

    // 默认实现
    @Override
    public List<DomainModels.SearchItem> search(String query) {
        return search(query, this.defaultHeadless);
    }

    // 子类必须实现
    @Override
    public abstract List<com.example.recommendagents.model.DomainModels.SearchItem> search(String query, boolean headless);


    // ============ 拟人类操作的辅助方法 ============
    /**
     * 模拟人类随机延时
     */
    protected void randomSleep(int minMs, int maxMs) {
        try {
            Thread.sleep(new Random().nextInt(maxMs - minMs) + minMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 模拟人类鼠标移动并点击
     */
    protected void humanClick(WebDriver driver, WebElement element) {
        try {
            Actions actions = new Actions(driver);
            actions.moveToElement(element)
                    .pause(java.time.Duration.ofMillis(new Random().nextInt(300) + 100)) // 随机悬停
                    .click()
                    .perform();
        } catch (Exception e) {
            // 降级为普通点击
            element.click();
        }
    }


    protected double parsePrice(String s) {
        if (s == null) return 0.0;
        try {
            String clean = s.replaceAll("[^0-9.]", "");
            if (clean.isEmpty()) return 0.0;
            return Double.parseDouble(clean);
        } catch(Exception e){
            return 0.0;
        }
    }

    protected double parseDuration(String s) {
        try {
            if (s == null || s.isEmpty()) return 0.0;
            String[] parts = s.trim().split(":");
            if (parts.length == 2) {
                double min = Double.parseDouble(parts[0]);
                double sec = Double.parseDouble(parts[1]);
                return min + (sec / 60.0);
            }
            if (parts.length == 3) {
                double h = Double.parseDouble(parts[0]);
                double m = Double.parseDouble(parts[1]);
                return h * 60 + m;
            }
            return 0.0;
        } catch (Exception e) {
            return 0.0;
        }
    }
}