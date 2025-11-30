package com.openmanus.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OpenManusConfig 测试类
 *
 * 验证配置类能够正确加载和绑定配置
 */
@SpringBootTest
@TestPropertySource(properties = {
    "openmanus.llm.provider=openai",
    "openmanus.llm.api-key=test-api-key-for-testing-only",
    "openmanus.llm.model=qwen-max",
    "openmanus.llm.base-url=https://dashscope.aliyuncs.com/compatible-mode/v1",
    "openmanus.llm.max-tokens=4096",
    "openmanus.llm.temperature=0.0",
    "openmanus.browser.headless=false",
    "openmanus.browser.disable-security=true",
    "openmanus.agent.max-steps=20"
})
class OpenManusConfigTest {

    @Autowired
    private OpenManusConfig config;

    @Test
    void testLLMConfigLoading() {
        assertNotNull(config);
        assertNotNull(config.getLlm());
        assertEquals("openai", config.getLlm().getProvider());
        assertEquals("test-api-key-for-testing-only", config.getLlm().getApiKey());
        assertEquals("qwen-max", config.getLlm().getModel());
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1", config.getLlm().getBaseUrl());
        assertEquals(4096, config.getLlm().getMaxTokens());
        assertEquals(0.0, config.getLlm().getTemperature());
    }

    @Test
    void testBrowserConfigLoading() {
        assertNotNull(config.getBrowser());
        assertFalse(config.getBrowser().getHeadless());
        assertTrue(config.getBrowser().getDisableSecurity());
    }

    @Test
    void testAgentConfigLoading() {
        assertNotNull(config.getAgent());
        assertEquals(20, config.getAgent().getMaxSteps());
    }

    @Test
    void testVisionConfigOptional() {
        // Vision 配置是可选的，未配置时应该为 null
        assertNull(config.getLlm().getVision());
    }
}