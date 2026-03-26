package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels.SearchItem;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Component
public class DangdangCommodityTool extends BaseSeleniumTool {

    private static final Logger logger = LoggerFactory.getLogger(DangdangCommodityTool.class);

    @Value("${crawler.dangdang.limit:30}") private int dangdangLimit;
    @Value("${search.url.dangdang}") private String dangdangUrl;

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

            // 当当网搜索接口历史悠久，通常使用 GB2312 编码
            // 如果发送 UTF-8 原文，会被服务器误读，导致这种乱码
            String encodedQuery;
            try {
                encodedQuery = URLEncoder.encode(query, "GB2312");
            } catch (Exception e) {
                // 兜底：如果 GB2312 不支持，尝试 UTF-8
                encodedQuery = URLEncoder.encode(query, "UTF-8");
            }

            logger.info(">>> [当当] 开始搜索: {} (Encoded: {})", query, encodedQuery);
            driver.get(dangdangUrl + encodedQuery);

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(timeoutSeconds));

            // 等待商品列表容器 (id="search_nature_rg" 或 class="con shoplist")
            try {
                wait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("ul.bigimg")));
            } catch (Exception e) {
                logger.warn(">>> [当当] 列表等待超时，尝试直接解析");
            }

            // 简单滚动一下，确保图片加载（当当懒加载较少，但为了稳妥）
            JavascriptExecutor js = (JavascriptExecutor) driver;
            js.executeScript("window.scrollBy(0, 500)");
            Thread.sleep(1000);

            // 解析商品列表
            List<WebElement> productList = driver.findElements(By.cssSelector("ul.bigimg li"));
            if (productList.isEmpty()) {
                // 尝试另一种列表视图的选择器
                productList = driver.findElements(By.cssSelector("#search_nature_rg li"));
            }

            logger.info(">>> [当当] 找到商品元素数量: " + productList.size());

            for (int i = 0; i < Math.min(productList.size(), dangdangLimit); i++) {
                try {
                    WebElement el = productList.get(i);

                    // 1. 标题 (通常在 p.name a 或者 a.pic)
                    String title = "";
                    String link = "";
                    try {
                        WebElement nameEl = el.findElement(By.cssSelector("p.name a"));
                        title = nameEl.getAttribute("title");
                        // 如果 title 属性为空，取文本
                        if (title == null || title.isBlank()) {
                            title = nameEl.getText();
                        }
                        link = nameEl.getAttribute("href");
                    } catch (Exception e) {
                        // 备用选择器
                        WebElement picEl = el.findElement(By.cssSelector("a.pic"));
                        title = picEl.getAttribute("title");
                        link = picEl.getAttribute("href");
                    }

                    if (link != null && !link.startsWith("http")) link = "https:" + link;

                    // 2. 价格
                    double price = 0.0;
                    try {
                        WebElement priceEl = el.findElement(By.cssSelector("p.price .search_now_price"));
                        String priceText = priceEl.getText();
                        price = parsePrice(priceText);
                    } catch (Exception ignored) {}

                    // 3. 店铺/描述
                    String shopName = "当当自营";
                    try {
                        shopName = el.findElement(By.cssSelector("p.link a")).getText();
                    } catch (Exception ignored) {}

                    // 构造结果
                    if (!title.isBlank()) {
                        items.add(new SearchItem(title, shopName, link, price, "Dangdang", 0.0));
                    }

                } catch (Exception e) {
                    // ignore single item error
                }
            }
        } catch (Exception e) {
            logger.error(">>> [当当] 抓取异常: " + e.getMessage());
        } finally {
            if (driver != null) driver.quit();
        }
        return items;
    }
}