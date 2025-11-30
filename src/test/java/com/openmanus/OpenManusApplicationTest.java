package com.openmanus;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
        "openmanus.llm.api-key=test-key",
        "openmanus.llm.model=gpt-4o-mini",
        "openmanus.llm.base-url=https://api.openai.com/v1",
        "openmanus.workspace.root=./test-workspace"
})
class OpenManusApplicationTest {

    @Test
    void contextLoads() {
        // 验证 Spring Boot 应用可以正常启动
    }
}