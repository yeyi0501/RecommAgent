package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels.SearchItem;
import com.example.recommendagents.service.AgentOrchestratorService;
import org.openqa.selenium.*;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// 苏宁工具类：专门处理电商搜索
//@Component
public class SuningCommodityTool extends BaseSeleniumTool {

    private static final Logger logger = LoggerFactory.getLogger(AgentOrchestratorService.class);

    @Value("${crawler.suning.limit}") private int suningLimit;
    @Value("${search.url.suning}") private String suningUrl;

    private static final String[] PRICE_SELECTORS = {
            ".def-price", ".main-price", ".price-box", ".price", "em", ".product-price"
    };

    @Override
    public boolean supports(String type) {
        return "COMMODITY".equalsIgnoreCase(type);
    }

    @Override
    public List<SearchItem> search(String query, boolean headless) {
        List<SearchItem> items = new ArrayList<>();
        WebDriver driver = null;
        try {
            driver = initBrowser(headless);
            driver.get(suningUrl);

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(timeoutSeconds));
            WebElement searchInput = wait.until(ExpectedConditions.presenceOfElementLocated(By.id("searchKeywords")));
            searchInput.clear();
            searchInput.sendKeys(query);

            try {
                Thread.sleep(300);
                driver.findElement(By.id("searchSubmit")).click();
            } catch (Exception e) {
                searchInput.sendKeys(Keys.ENTER);
            }

            try {
                wait.until(ExpectedConditions.or(
                        ExpectedConditions.presenceOfElementLocated(By.cssSelector(".general-item")),
                        ExpectedConditions.presenceOfElementLocated(By.id("product-list")),
                        ExpectedConditions.presenceOfElementLocated(By.cssSelector(".product-box"))
                ));
            } catch (Exception e) {
                logger.warn(">>> [苏宁] 等待列表容器超时，尝试直接解析");
            }

            // 渐进式滚动触发懒加载
            JavascriptExecutor js = (JavascriptExecutor) driver;
            for (int k = 0; k < 4; k++) {
                js.executeScript("window.scrollBy(0, 800)");
                Thread.sleep(800);
            }

            List<WebElement> productList = driver.findElements(By.cssSelector(".general-item .item-wrap"));
            if (productList.isEmpty()) productList = driver.findElements(By.cssSelector("#product-list li"));
            if (productList.isEmpty()) productList = driver.findElements(By.cssSelector(".product-box"));

            logger.info(">>> [苏宁] 找到商品元素数量: " + productList.size());

            for (int i = 0; i < Math.min(productList.size(), suningLimit); i++) {
                try {
                    WebElement el = productList.get(i);

                    // 1. 抓取标题和链接
                    WebElement titleEl = null;
                    try { titleEl = el.findElement(By.cssSelector(".title-selling-point a")); } catch (Exception e) {}
                    if (titleEl == null) {
                        try { titleEl = el.findElement(By.cssSelector(".title a")); } catch (Exception e) {}
                    }
                    if (titleEl == null) {
                        try { titleEl = el.findElement(By.tagName("a")); } catch (Exception e) {}
                    }
                    if (titleEl == null) continue;

                    String title = titleEl.getText().trim();
                    if (title.isEmpty()) title = titleEl.getAttribute("title");

                    String link = titleEl.getAttribute("href");
                    if (link != null && !link.startsWith("http")) link = "https:" + link;


                    // 2. 抓取价格 (使用多重兜底策略)
                    double price = 0.0;
                    // 策略A: CSS选择器
                    for (String selector : PRICE_SELECTORS) {
                        try {
                            List<WebElement> pEls = el.findElements(By.cssSelector(selector));
                            for(WebElement pEl : pEls) {
                                String pText = pEl.getText();
                                if (pText != null && !pText.trim().isEmpty()) {
                                    price = parsePrice(pText);
                                    if (price > 0) break;
                                }
                            }
                        } catch (Exception ignored) {}
                        if (price > 0) break;
                    }

                    // 策略B: 属性读取
                    if (price <= 0) {
                        try {
                            String fullText = el.getText();
                            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:¥|￥|\\$)\\s*([0-9]+(?:\\.[0-9]{1,2})?)").matcher(fullText);
                            if (m.find()) price = Double.parseDouble(m.group(1));
                        } catch (Exception ignored) {}
                    }

                    items.add(new SearchItem(title, "苏宁商品", link, price, "Suning", 0.0));
                } catch (Exception e) {}
            }
        } catch (Exception e) {
            logger.error(">>> [苏宁] 抓取异常: " + e.getMessage());
        } finally {
            if (driver != null) driver.quit();
        }
        return items;
    }
}