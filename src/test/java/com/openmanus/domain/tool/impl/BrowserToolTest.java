package com.openmanus.domain.tool.impl;

import com.openmanus.domain.tool.ToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BrowserTool 测试类
 *
 */
class BrowserToolTest {

    private BrowserTool tool;

    @BeforeEach
    void setUp() {
        // 初始化工具
        tool = new BrowserTool();
    }

    @AfterEach
    void tearDown() {
        if (tool != null) {
            try {
                // 使用超时机制清理，防止浏览器关闭卡死
                tool.cleanup().get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                System.err.println("清理浏览器资源失败: " + e.getMessage());
            }
        }
    }

    /**
     * 辅助方法：执行命令并带超时控制 (30秒)
     */
    private ToolResult execute(Map<String, Object> params) throws Exception {
        CompletableFuture<ToolResult> future = tool.execute(params);
        return future.get(30, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("测试：访问百度首页")
    void testBrowserToolGoToUrl() throws Exception {
        Map<String, Object> params = Map.of(
                "action", "go_to_url",
                "url", "https://www.baidu.com" // 必须带协议头 https://
        );

        ToolResult result = execute(params);

        assertTrue(result.isValid(), "执行结果应为有效");
        assertNotNull(result.getOutput(), "输出不应为空");

        // 验证页面包含 "百度" 关键字
        String content = result.getOutput().toString();
        assertTrue(content.contains("百度"), "页面内容应包含'百度'，实际内容片段: " + content.substring(0, Math.min(content.length(), 100)));
    }

    @Test
    @DisplayName("测试：点击页面元素")
    void testBrowserToolClickElement() throws Exception {
        // 1. 先导航到百度
        execute(Map.of("action", "go_to_url", "url", "https://www.baidu.com"));

        // 2. 点击第0个可交互元素（通常是左上角的新闻或Logo）
        Map<String, Object> params = Map.of(
                "action", "click_element",
                "index", 0
        );

        ToolResult result = execute(params);

        assertTrue(result.isValid());
        // 点击后通常会有页面跳转或状态变化，Result isValid 即可证明操作未报错
    }

    @Test
    @DisplayName("测试：提取页面内容")
    void testBrowserToolExtractContent() throws Exception {
        execute(Map.of("action", "go_to_url", "url", "https://www.baidu.com"));

        Map<String, Object> params = Map.of(
                "action", "extract_content",
                "goal", "提取页面上的主要标题或按钮文字"
        );

        ToolResult result = execute(params);

        assertTrue(result.isValid());
        assertNotNull(result.getOutput());
        System.out.println("提取到的内容: " + result.getOutput());
    }

    @Test
    @DisplayName("测试：页面滚动")
    void testBrowserToolScroll() throws Exception {
        // 1. 技巧：访问搜索结果页，而不是首页。
        // 因为大屏幕上百度首页可能没有滚动条，导致 scroll_down 无效果。
        String searchUrl = "https://www.baidu.com/s?wd=OpenManus+AI";
        execute(Map.of("action", "go_to_url", "url", searchUrl));

        // 2. 向下滚动
        ToolResult downResult = execute(Map.of("action", "scroll_down"));
        assertTrue(downResult.isValid(), "向下滚动失败");

        // 3. 向上滚动
        ToolResult upResult = execute(Map.of("action", "scroll_up"));
        assertTrue(upResult.isValid(), "向上滚动失败");
    }

    @Test
    @DisplayName("测试：错误参数处理")
    void testBrowserToolErrorHandling() throws Exception {
        // 测试 1: 缺少 action 参数
        ToolResult result1 = execute(Map.of());
        assertFalse(result1.isValid(), "缺少参数应返回无效结果");
        assertNotNull(result1.getError());

        // 测试 2: 未知的 action
        ToolResult result2 = execute(Map.of("action", "fly_to_moon"));
        assertFalse(result2.isValid(), "未知动作应返回无效结果");
        assertNotNull(result2.getError());
    }
}