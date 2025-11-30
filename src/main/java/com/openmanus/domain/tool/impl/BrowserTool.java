package com.openmanus.domain.tool.impl;

import com.openmanus.domain.tool.BaseTool;
import com.openmanus.domain.tool.ToolResult;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 浏览器工具 - 对应 Python 版本的 app/tool/browser_use_tool.py BrowserUseTool
 *
 * 使用 Playwright 实现浏览器自动化功能
 */
@Slf4j
public class BrowserTool extends BaseTool {

    private static final String BROWSER_DESCRIPTION = """
            A powerful browser automation tool that allows interaction with web pages through various actions.
            * This tool provides commands for controlling a browser session, navigating web pages, and extracting information
            * It maintains state across calls, keeping the browser session alive until explicitly closed
            * Use this when you need to browse websites, fill forms, click buttons, extract content, or perform web searches

            Key capabilities include:
            * Navigation: Go to specific URLs, go back, search the web, or refresh pages
            * Interaction: Click elements, input text, select from dropdowns, send keyboard commands
            * Scrolling: Scroll up/down by pixel amount or scroll to specific text
            * Content extraction: Extract and analyze content from web pages based on specific goals

            IMPORTANT: For search operations (e.g., searching on Baidu, Google):
            **RECOMMENDED METHOD (Simpler and Faster):**
            Directly construct the search URL and navigate to it:
            1. For Baidu: Use 'go_to_url' with url='https://www.baidu.com/s?wd=YOUR_SEARCH_KEYWORDS' (URL encode the keywords, e.g., 'Java%20虚拟线程' for 'Java 虚拟线程')
            2. Wait for results to load using 'wait' action (2-3 seconds)
            3. Use 'extract_content' to extract the search results
            4. Parse the extracted content to find the requested information (e.g., first 3 titles)
            
            **ALTERNATIVE METHOD (If direct URL doesn't work):**
            1. First use 'go_to_url' to navigate to the search page
            2. Then use 'input_text' with action='input_text', text='your search keywords', index=0 (usually the first input field is the search box)
            3. Then use 'click_element' with index=1 or find the search button to submit the search
            4. Wait for results to load using 'wait' action
            5. Finally use 'extract_content' to extract the search results
            """;

    private volatile Playwright playwright;
    private volatile Browser browser;
    private volatile BrowserContext context;
    private volatile Page page;
    private final Object browserLock = new Object(); // 用于同步浏览器初始化

    public BrowserTool() {
        super(
                "browser_use",
                BROWSER_DESCRIPTION,
                createParametersSchema()
        );
    }

    /**
     * 创建参数 Schema - 对应 Python: BrowserUseTool.parameters
     */
    private static Map<String, Object> createParametersSchema() {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");

        Map<String, Object> properties = new HashMap<>();

        // action 参数
        Map<String, Object> action = new HashMap<>();
        action.put("type", "string");
        action.put("enum", List.of(
                "go_to_url", "click_element", "input_text", "scroll_down",
                "scroll_up", "scroll_to_text", "send_keys", "go_back",
                "extract_content", "wait"
        ));
        action.put("description", "The browser action to perform. " +
                "For search operations: use 'go_to_url' to navigate, then 'input_text' to enter search keywords, " +
                "then 'click_element' to click the search button, then 'wait' for results, then 'extract_content' to get results.");
        properties.put("action", action);

        // url 参数
        Map<String, Object> url = new HashMap<>();
        url.put("type", "string");
        url.put("description", "URL for 'go_to_url' action");
        properties.put("url", url);

        // text 参数
        Map<String, Object> text = new HashMap<>();
        text.put("type", "string");
        text.put("description", "Text to input into an input field (for 'input_text' action) or text to scroll to (for 'scroll_to_text' action). " +
                "For search operations, this should be the search keywords (e.g., 'Java 虚拟线程'). " +
                "The text will be entered into the input field specified by the 'index' parameter.");
        properties.put("text", text);

        // index 参数
        Map<String, Object> index = new HashMap<>();
        index.put("type", "integer");
        index.put("description", "Element index for 'click_element' or 'input_text' actions. " +
                "For 'input_text': index of the input field (0 = first input field, usually the search box on search pages). " +
                "For 'click_element': index of the clickable element (0 = first clickable element, usually the search button after index 0). " +
                "If not specified, the first element will be used.");
        properties.put("index", index);

        // goal 参数
        Map<String, Object> goal = new HashMap<>();
        goal.put("type", "string");
        goal.put("description", "Extraction goal for 'extract_content' action");
        properties.put("goal", goal);

        schema.put("properties", properties);
        schema.put("required", List.of("action"));

        return schema;
    }

    /**
     * 初始化浏览器 - 对应 Python: BrowserUseTool 的浏览器初始化
     * 使用双重检查锁定模式确保线程安全
     */
    private void initializeBrowser() {
        if (playwright == null) {
            synchronized (browserLock) {
                // 双重检查，避免多个线程同时初始化
                if (playwright == null) {
                    playwright = Playwright.create();
                    browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                            .setHeadless(false));  // 可以配置为 headless
                    context = browser.newContext();
                    page = context.newPage();
                    // 设置默认超时为 10 秒，避免操作超时
                    page.setDefaultTimeout(10000);
                    log.info("Browser initialized with 10s default timeout (single instance)");
                }
            }
        }
    }

    /**
     * 执行浏览器操作 - 对应 Python: BrowserUseTool.execute()
     * 使用同步机制确保同一时间只有一个浏览器操作在执行
     */
    @Override
    public CompletableFuture<ToolResult> execute(Map<String, Object> params) {
        return CompletableFuture.supplyAsync(() -> {
            // 使用浏览器锁确保同一时间只有一个操作在执行
            // 这样可以避免多个工具调用并发操作同一个页面导致冲突
            synchronized (browserLock) {
                try {
                    initializeBrowser();

                    String action = (String) params.get("action");
                    if (action == null) {
                        return failResponse("Action parameter is required");
                    }

                    log.debug("Executing browser action: {} (synchronized)", action);

                    // 使用 switch 表达式处理不同操作
                    // 对应 Python: if action == "go_to_url": ...
                    return switch (action) {
                        case "go_to_url" -> handleGoToUrl(params);
                        case "click_element" -> handleClickElement(params);
                        case "input_text" -> handleInputText(params);
                        case "scroll_down" -> handleScrollDown(params);
                        case "scroll_up" -> handleScrollUp(params);
                        case "extract_content" -> handleExtractContent(params);
                        case "go_back" -> handleGoBack();
                        case "wait" -> handleWait(params);
                        default -> failResponse("Unknown action: " + action);
                    };
                } catch (Exception e) {
                    log.error("Error executing browser action", e);
                    return failResponse("Error: " + e.getMessage());
                }
            }
        });
    }

    /**
     * 导航到 URL - 对应 Python: BrowserUseTool 的 go_to_url
     */
    private ToolResult handleGoToUrl(Map<String, Object> params) {
        String url = (String) params.get("url");
        if (url == null || url.isEmpty()) {
            return failResponse("URL parameter is required for go_to_url action");
        }

        try {
            page.navigate(url);
            page.waitForLoadState();
            String title = page.title();
            return successResponse("Navigated to " + url + ". Page title: " + title);
        } catch (Exception e) {
            return failResponse("Failed to navigate to " + url + ": " + e.getMessage());
        }
    }

    /**
     * 点击元素 - 对应 Python: BrowserUseTool 的 click_element
     */
    private ToolResult handleClickElement(Map<String, Object> params) {
        // 简化实现：根据索引点击元素
        // 实际应该根据页面结构定位元素
        Integer index = (Integer) params.get("index");
        if (index == null) {
            return failResponse("Index parameter is required for click_element action");
        }

        if (index < 0) {
            return failResponse("Element index must be non-negative, got: " + index);
        }

        try {
            // 先检查有多少个可点击元素（使用 count() 快速检查，不等待所有元素）
            int totalCount = page.locator("button, a, [onclick]").count();
            log.debug("Found {} clickable elements on the page", totalCount);
            
            if (totalCount == 0) {
                return failResponse("No clickable elements found on the page");
            }
            
            if (index >= totalCount) {
                return failResponse("Element index out of range: " + index + " (found " + totalCount + " elements)");
            }

            // 使用 nth() 直接定位第 index 个元素，避免等待所有元素
            var locator = page.locator("button, a, [onclick]").nth(index);
            
            // 策略1：先尝试等待元素可见（短超时 2 秒）
            try {
                // 临时设置短超时
                page.setDefaultTimeout(2000);
                locator.waitFor();
                // 恢复默认超时
                page.setDefaultTimeout(10000);
                
                // 元素可见，正常点击
                locator.click();
                log.info("Successfully clicked visible element at index {}", index);
                return successResponse("Clicked element at index " + index);
            } catch (Exception visibilityException) {
                // 元素不可见，尝试强制点击
                log.debug("Element at index {} is not visible, attempting force click", index);
                page.setDefaultTimeout(10000);  // 恢复默认超时
                
                // 策略2：强制点击隐藏的元素
                try {
                    locator.click(new com.microsoft.playwright.Locator.ClickOptions().setForce(true));
                    log.info("Successfully force-clicked hidden element at index {}", index);
                    return successResponse("Force-clicked element at index " + index + " (element was hidden)");
                } catch (Exception forceClickException) {
                    // 策略3：使用 JavaScript 直接触发点击事件（绕过可见性检查）
                    log.debug("Force click failed, attempting JavaScript click for element at index {}", index);
                    try {
                        // 使用 evaluate 直接触发元素的 click 事件
                        locator.evaluate("element => element.click()");
                        log.info("Successfully clicked element at index {} using JavaScript", index);
                        return successResponse("Clicked element at index " + index + " using JavaScript (element was hidden)");
                    } catch (Exception jsClickException) {
                        // 所有策略都失败
                        log.error("All click strategies failed for element at index {}", index, jsClickException);
                        return failResponse("Failed to click element at index " + index + 
                                ": element is not visible and JavaScript click also failed - " + jsClickException.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            // 检查是否是超时异常
            String errorMsg = e.getMessage();
            if (errorMsg != null && (errorMsg.contains("Timeout") || errorMsg.contains("timeout"))) {
                log.warn("Timeout while clicking element at index {}: {}", index, errorMsg);
                return failResponse("Element at index " + index + " is not clickable within timeout");
            }
            
            log.error("Error clicking element at index {}", index, e);
            return failResponse("Failed to click element: " + e.getMessage());
        }
    }

    /**
     * 输入文本 - 对应 Python: BrowserUseTool 的 input_text
     */
    private ToolResult handleInputText(Map<String, Object> params) {
        String text = (String) params.get("text");
        Integer index = (Integer) params.get("index");

        if (text == null || text.isEmpty()) {
            return failResponse("Text parameter is required for input_text action");
        }

        try {
            // 找到所有输入框
            var inputs = page.locator("input[type='text'], textarea").all();
            if (index != null && index >= 0 && index < inputs.size()) {
                inputs.get(index).fill(text);
                return successResponse("Input text: " + text + " at index " + index);
            } else if (inputs.size() > 0) {
                // 如果没有指定索引，使用第一个输入框
                inputs.get(0).fill(text);
                return successResponse("Input text: " + text);
            } else {
                return failResponse("No input field found");
            }
        } catch (Exception e) {
            return failResponse("Failed to input text: " + e.getMessage());
        }
    }

    /**
     * 向下滚动 - 对应 Python: BrowserUseTool 的 scroll_down
     */
    private ToolResult handleScrollDown(Map<String, Object> params) {
        try {
            page.evaluate("window.scrollBy(0, 500)");
            return successResponse("Scrolled down");
        } catch (Exception e) {
            return failResponse("Failed to scroll: " + e.getMessage());
        }
    }

    /**
     * 向上滚动 - 对应 Python: BrowserUseTool 的 scroll_up
     */
    private ToolResult handleScrollUp(Map<String, Object> params) {
        try {
            page.evaluate("window.scrollBy(0, -500)");
            return successResponse("Scrolled up");
        } catch (Exception e) {
            return failResponse("Failed to scroll: " + e.getMessage());
        }
    }

    /**
     * 提取内容 - 对应 Python: BrowserUseTool 的 extract_content
     */
    private ToolResult handleExtractContent(Map<String, Object> params) {
        @SuppressWarnings("unused")
        String goal = (String) params.get("goal");  // 保留参数，未来可用于更精确的内容提取

        try {
            String currentUrl = page.url();
            String pageTitle = page.title();
            
            // 检查是否是搜索结果页面
            boolean isSearchResultPage = currentUrl.contains("/s?") || 
                                        currentUrl.contains("/search?") ||
                                        pageTitle.contains("搜索") ||
                                        pageTitle.contains("Search");
            
            if (isSearchResultPage) {
                // 针对搜索结果页面，使用更精确的提取方法
                return extractSearchResults();
            } else {
                // 普通页面，提取文本内容
                String content = page.textContent("body");
                if (content == null) {
                    content = page.innerText("body");
                }

                // 限制内容长度
                if (content != null && content.length() > 2000) {
                    content = content.substring(0, 2000) + "...";
                }

                return successResponse("Extracted content: " + (content != null ? content : "No content found"));
            }
        } catch (Exception e) {
            return failResponse("Failed to extract content: " + e.getMessage());
        }
    }
    
    /**
     * 提取搜索结果页面的标题
     * 针对百度搜索结果页面优化
     */
    private ToolResult extractSearchResults() {
        try {
            StringBuilder result = new StringBuilder();
            result.append("Search Results:\n");
            
            // 百度搜索结果标题通常在这些选择器中：
            // 1. .t a (标题链接)
            // 2. h3 a (h3 标签内的链接)
            // 3. .c-title-text a (标题文本链接)
            // 4. .result-title a (结果标题链接)
            
            List<String> titles = new java.util.ArrayList<>();
            
            // 尝试多种选择器来提取搜索结果标题
            String[] selectors = {
                ".t a",                    // 百度经典搜索结果标题
                "h3 a",                    // 通用 h3 标题
                ".c-title-text a",         // 百度新样式标题
                ".result-title a",         // 结果标题
                ".c-container h3 a",       // 容器内的 h3 标题
                ".result h3 a"               // 结果区域内的 h3 标题
            };
            
            for (String selector : selectors) {
                try {
                    var elements = page.locator(selector).all();
                    for (var element : elements) {
                        String text = element.innerText();
                        if (text != null && !text.trim().isEmpty() && text.length() > 3) {
                            // 过滤掉导航链接和太短的文本
                            if (!text.contains("百度") && 
                                !text.contains("首页") && 
                                !text.contains("登录") &&
                                !text.contains("注册") &&
                                text.length() > 5) {
                                if (!titles.contains(text.trim())) {
                                    titles.add(text.trim());
                                }
                            }
                        }
                    }
                    // 如果找到足够的标题，停止尝试其他选择器
                    if (titles.size() >= 10) {
                        break;
                    }
                } catch (Exception e) {
                    log.debug("Failed to extract with selector {}: {}", selector, e.getMessage());
                }
            }
            
            // 如果上面的选择器都没找到，尝试提取所有可见的链接文本
            if (titles.isEmpty()) {
                try {
                    var links = page.locator("a[href^='http']").all();
                    for (var link : links) {
                        String text = link.innerText();
                        if (text != null && !text.trim().isEmpty() && 
                            text.length() > 5 && text.length() < 100) {
                            // 过滤掉明显的导航链接
                            if (!text.matches(".*(百度|首页|登录|注册|更多|下一页).*")) {
                                if (!titles.contains(text.trim())) {
                                    titles.add(text.trim());
                                }
                            }
                        }
                        if (titles.size() >= 10) {
                            break;
                        }
                    }
                } catch (Exception e) {
                    log.debug("Failed to extract links: {}", e.getMessage());
                }
            }
            
            // 格式化输出
            if (!titles.isEmpty()) {
                for (int i = 0; i < Math.min(titles.size(), 10); i++) {
                    result.append(String.format("%d. %s\n", i + 1, titles.get(i)));
                }
                if (titles.size() > 10) {
                    result.append(String.format("... (total %d results)\n", titles.size()));
                }
                log.info("Extracted {} search result titles", titles.size());
            } else {
                // 如果没找到标题，回退到提取页面文本
                String content = page.textContent("body");
                if (content != null && content.length() > 2000) {
                    content = content.substring(0, 2000) + "...";
                }
                result.append("Could not extract structured titles. Raw content:\n");
                result.append(content != null ? content : "No content found");
            }
            
            return successResponse("Extracted content:\n" + result.toString());
        } catch (Exception e) {
            log.error("Failed to extract search results", e);
            // 回退到普通内容提取
            try {
                String content = page.textContent("body");
                if (content != null && content.length() > 2000) {
                    content = content.substring(0, 2000) + "...";
                }
                return successResponse("Extracted content: " + (content != null ? content : "No content found"));
            } catch (Exception e2) {
                return failResponse("Failed to extract content: " + e.getMessage());
            }
        }
    }

    /**
     * 返回上一页 - 对应 Python: BrowserUseTool 的 go_back
     */
    private ToolResult handleGoBack() {
        try {
            page.goBack();
            page.waitForLoadState();
            return successResponse("Navigated back");
        } catch (Exception e) {
            return failResponse("Failed to go back: " + e.getMessage());
        }
    }

    /**
     * 等待 - 对应 Python: BrowserUseTool 的 wait
     */
    private ToolResult handleWait(Map<String, Object> params) {
        try {
            Integer seconds = (Integer) params.getOrDefault("seconds", 1);
            Thread.sleep(seconds * 1000L);
            return successResponse("Waited for " + seconds + " seconds");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failResponse("Wait interrupted: " + e.getMessage());
        }
    }

    /**
     * 清理资源 - 对应 Python: BrowserUseTool 的 cleanup
     * 
     * 注意：每个资源单独清理，避免一个资源清理失败影响其他资源
     */
    @Override
    public CompletableFuture<Void> cleanup() {
        return CompletableFuture.runAsync(() -> {
            // 单独清理每个资源，避免一个失败影响其他
            if (page != null) {
                try {
                    page.close();
                    log.debug("Page closed");
                } catch (Exception e) {
                    log.warn("Error closing page: {}", e.getMessage());
                }
            }
            
            if (context != null) {
                try {
                    context.close();
                    log.debug("Browser context closed");
                } catch (Exception e) {
                    log.warn("Error closing browser context: {}", e.getMessage());
                }
            }
            
            if (browser != null) {
                try {
                    browser.close();
                    log.debug("Browser closed");
                } catch (Exception e) {
                    log.warn("Error closing browser: {}", e.getMessage());
                }
            }
            
            if (playwright != null) {
                try {
                    playwright.close();
                    log.debug("Playwright closed");
                } catch (Exception e) {
                    // Playwright 关闭时可能出现一些内部错误（如找不到 package.json），
                    // 这些错误不影响实际资源清理，可以忽略
                    log.debug("Error closing Playwright (may be ignored): {}", e.getMessage());
                }
            }
            
            // 重置引用，避免重复清理
            page = null;
            context = null;
            browser = null;
            playwright = null;
            
            log.info("Browser resources cleaned up");
        });
    }
}