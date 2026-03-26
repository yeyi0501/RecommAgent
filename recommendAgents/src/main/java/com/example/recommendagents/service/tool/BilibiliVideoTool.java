package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels.SearchItem;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

// B 站工具类：专门处理视频搜索
@Component
public class BilibiliVideoTool extends BaseSeleniumTool {

    @Value("${crawler.bilibili.limit}") private int bilibiliLimit;
    @Value("${search.url.bilibili}") private String bilibiliBaseUrl;

    @Override
    public boolean supports(String type) {
        return "VIDEO".equalsIgnoreCase(type);
    }

    @Override
    public List<SearchItem> search(String query, boolean headless) {
        List<SearchItem> items = new ArrayList<>();
        WebDriver driver = null;
        try {
            driver = initBrowser(headless);
            driver.get(bilibiliBaseUrl + query);
            Thread.sleep(waitLoadMs);

            List<WebElement> cards = driver.findElements(By.className("bili-video-card"));
            if (cards.isEmpty()) cards = driver.findElements(By.className("video-item"));

            for (int i = 0; i < Math.min(cards.size(), bilibiliLimit); i++) {
                try {
                    WebElement card = cards.get(i);
                    String title = card.findElement(By.tagName("h3")).getText();
                    String link = card.findElement(By.tagName("a")).getAttribute("href");
                    if (link != null && !link.startsWith("http")) link = "https:" + link;

                    double duration = 0.0;
                    try {
                        WebElement timeEl = card.findElement(By.cssSelector(".bili-video-card__stats__duration"));
                        duration = parseDuration(timeEl.getText());
                    } catch (Exception e) {
                        try {
                            WebElement timeEl = card.findElement(By.className("time"));
                            duration = parseDuration(timeEl.getText());
                        } catch (Exception ex) {}
                    }

                    items.add(new SearchItem(title, "B站视频", link, duration, "Bilibili", 0.0));
                } catch (Exception e) {}
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (driver != null) driver.quit();
        }
        return items;
    }
}