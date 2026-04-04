package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels.SearchItem;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openqa.selenium.By;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.Duration;
import java.util.*;

@Component
public class ZhihuSearchTool extends BaseSeleniumTool {

    private static final Logger logger = LoggerFactory.getLogger(ZhihuSearchTool.class);
    private static final String COOKIE_FILE = "./zhihu_cookies.json";
    private static final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${crawler.zhihu.limit:15}") private int zhihuLimit;
    @Value("${search.url.zhihu}") private String zhihuSearchUrl;

    @Value("${crawler.zhihu.username}") private String zUsername;
    @Value("${crawler.zhihu.password}") private String zPassword;

    @Override
    public boolean supports(String type) {
        return "KNOWLEDGE".equalsIgnoreCase(type);
    }

    @Override
    public List<SearchItem> search(String query, boolean headless) {
        List<SearchItem> items = new ArrayList<>();
        WebDriver driver = null;
        try {
            driver = initBrowser(headless);

            // 1. 尝试用 Cookie 登录，失败则走账号密码登录
            boolean loggedIn = tryLoginWithCookies(driver);
            if (!loggedIn) {
                logger.info(">>> [知乎] Cookie 登录失败，尝试账号密码登录...");
                performLogin(driver);
                // 登录成功后保存 Cookie
                saveCookies(driver);
            }

            // 2. 搜索
            logger.info(">>> [知乎] 登录成功，开始搜索: " + query);

            // 此时已经是登录状态，直接跳转搜索页
            driver.get(zhihuSearchUrl + query);

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(timeoutSeconds));

            try {
                // 等待搜索结果卡片出现
                wait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector(".SearchResult-Card")));
            } catch (Exception e) {
                logger.warn(">>> [知乎] 列表等待超时");
            }

            // 滚动加载
            JavascriptExecutor js = (JavascriptExecutor) driver;
            for (int k = 0; k < 3; k++) {
                js.executeScript("window.scrollBy(0, 800)");
                randomSleep(1000, 2000);
            }

            // 3. 解析
            List<WebElement> cards = driver.findElements(By.cssSelector(".SearchResult-Card"));
            logger.info(">>> [知乎] 找到内容卡片: " + cards.size());

            for (int i = 0; i < Math.min(cards.size(), zhihuLimit); i++) {
                try {
                    WebElement card = cards.get(i);

                    // 标题
                    WebElement titleEl = card.findElement(By.cssSelector(".ContentItem-title a"));
                    String title = titleEl.getText();
                    if (title.isBlank()) {
                        title = titleEl.getAttribute("innerText");
                    }
                    String link = titleEl.getAttribute("href");
                    if (link != null && !link.startsWith("http")) link = "https:" + link;

                    // 摘要
                    String description = "";
                    try {
                        WebElement descEl = card.findElement(By.cssSelector(".RichText"));
                        description = descEl.getText();
                        if (description.length() > 100) description = description.substring(0, 100) + "...";
                    } catch (Exception ignored) {}

                    items.add(new SearchItem(title, description, link, 0.0, "Zhihu", 0.0));

                } catch (Exception e) {
                    // ignore error
                }
            }

            // 搜索成功后再次保存 Cookie（刷新有效期）
            saveCookies(driver);

        } catch (Exception e) {
            logger.error(">>> [知乎] 抓取异常: " + e.getMessage());
        } finally {
            if (driver != null) driver.quit();
        }
        return items;
    }

    /**
     * 尝试从文件加载 Cookie 并验证是否仍有效
     */
    private boolean tryLoginWithCookies(WebDriver driver) {
        File cookieFile = new File(COOKIE_FILE);
        if (!cookieFile.exists()) {
            logger.info(">>> [知乎] Cookie 文件不存在，需要登录");
            return false;
        }

        try {
            // 先访问知乎域名（Cookie 需要在对应域名下才能设置）
            driver.get("https://www.zhihu.com/");
            randomSleep(1000, 2000);

            // 从文件读取 Cookie
            List<Map<String, Object>> cookieList = objectMapper.readValue(cookieFile,
                    new TypeReference<List<Map<String, Object>>>() {});

            for (Map<String, Object> cookieMap : cookieList) {
                try {
                    Cookie.Builder builder = new Cookie.Builder(
                            (String) cookieMap.get("name"),
                            (String) cookieMap.get("value")
                    );
                    if (cookieMap.get("domain") != null) builder.domain((String) cookieMap.get("domain"));
                    if (cookieMap.get("path") != null) builder.path((String) cookieMap.get("path"));
                    if (cookieMap.containsKey("isSecure") && Boolean.TRUE.equals(cookieMap.get("isSecure"))) {
                        builder.isSecure(true);
                    }
                    if (cookieMap.containsKey("isHttpOnly") && Boolean.TRUE.equals(cookieMap.get("isHttpOnly"))) {
                        builder.isHttpOnly(true);
                    }
                    // 恢复过期时间
                    if (cookieMap.get("expiry") != null) {
                        long expiryMs = ((Number) cookieMap.get("expiry")).longValue();
                        builder.expiresOn(new Date(expiryMs));
                    }
                    driver.manage().addCookie(builder.build());
                } catch (Exception e) {
                    // 跳过无法添加的 Cookie
                }
            }

            logger.info(">>> [知乎] 已加载 {} 条 Cookie，正在验证...", cookieList.size());

            // 刷新页面，验证登录状态
            driver.get("https://www.zhihu.com/");
            randomSleep(2000, 3000);

            // 检测是否已登录：已登录页面不会有登录按钮
            String pageSource = driver.getPageSource();
            boolean isLoggedIn = !driver.getCurrentUrl().contains("signin")
                    && !pageSource.contains("立即登录")
                    && !pageSource.contains("登录知乎");

            if (isLoggedIn) {
                logger.info(">>> [知乎] Cookie 登录成功！");
            } else {
                logger.info(">>> [知乎] Cookie 已失效");
            }
            return isLoggedIn;

        } catch (Exception e) {
            logger.warn(">>> [知乎] 加载 Cookie 异常: " + e.getMessage());
            return false;
        }
    }

    /**
     * 将当前浏览器的 Cookie 保存到文件
     */
    private void saveCookies(WebDriver driver) {
        try {
            Set<Cookie> cookies = driver.manage().getCookies();
            List<Map<String, Object>> cookieList = new ArrayList<>();

            for (Cookie cookie : cookies) {
                Map<String, Object> map = new HashMap<>();
                map.put("name", cookie.getName());
                map.put("value", cookie.getValue());
                map.put("domain", cookie.getDomain());
                map.put("path", cookie.getPath());
                map.put("isSecure", cookie.isSecure());
                map.put("isHttpOnly", cookie.isHttpOnly());
                if (cookie.getExpiry() != null) {
                    map.put("expiry", cookie.getExpiry().getTime());
                }
                cookieList.add(map);
            }

            objectMapper.writerWithDefaultPrettyPrinter().writeValue(new File(COOKIE_FILE), cookieList);
            logger.info(">>> [知乎] 已保存 {} 条 Cookie 到文件", cookieList.size());
        } catch (Exception e) {
            logger.warn(">>> [知乎] 保存 Cookie 失败: " + e.getMessage());
        }
    }

    private void performLogin(WebDriver driver) {
        try {
            logger.info(">>> [知乎] 尝试登录...");
            driver.get("https://www.zhihu.com/signin");

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(10));

            // 寻找"密码登录"选项
            try {
                List<WebElement> tabs = driver.findElements(By.cssSelector(".SignFlow-tab"));
                for(WebElement tab : tabs) {
                    if(tab.getText().contains("密码")) {
                        humanClick(driver, tab);
                        break;
                    }
                }
            } catch (Exception ignored) {}

            randomSleep(1000, 2000);

            // 输入账号 (模拟打字)
            WebElement userField = driver.findElement(By.name("username"));
            userField.clear();
            typeSlowly(userField, zUsername); // 使用慢速打字
            randomSleep(500, 1000);

            // 输入密码 (模拟打字)
            WebElement pwdField = driver.findElement(By.name("password"));
            pwdField.clear();
            typeSlowly(pwdField, zPassword); // 使用慢速打字
            randomSleep(500, 1000);

            // 提交
            WebElement submitBtn = driver.findElement(By.cssSelector("button[type='submit']"));
            humanClick(driver, submitBtn);

            logger.info(">>> [知乎] 已提交登录信息");
            logger.info(">>> [重要] 如果出现滑块验证，请在浏览器中手动完成！系统将等待直到检测到登录成功...");

            // === 死循环等待，直到检测到 URL 变化（不再是登录页） ===
            // 设置最大等待时间：30秒
            int maxWaitSeconds = 30;
            while (maxWaitSeconds > 0) {
                String currentUrl = driver.getCurrentUrl();
                // 如果 URL 不包含 signin，说明跳转成功了
                if (!currentUrl.contains("signin") && !currentUrl.contains("passport")) {
                    logger.info(">>> [知乎] 检测到登录成功！");
                    break;
                }

                // 每秒检查一次
                Thread.sleep(1000);
                maxWaitSeconds--;

                if (maxWaitSeconds % 10 == 0) {
                    logger.info(">>> [知乎] 等待登录中... 剩余等待时间: {}秒", maxWaitSeconds);
                }
            }

            if (maxWaitSeconds <= 0) {
                logger.warn(">>> [知乎] 登录超时，可能需要手动介入或重试");
            }

        } catch (Exception e) {
            logger.warn(">>> [知乎] 登录流程异常: " + e.getMessage());
        }
    }

    /**
     * 模拟人类打字速度
     */
    private void typeSlowly(WebElement element, String text) {
        Random random = new Random();
        for (char c : text.toCharArray()) {
            element.sendKeys(String.valueOf(c));
            try {
                // 每个字符随机停顿 50ms - 200ms
                Thread.sleep(random.nextInt(150) + 50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
