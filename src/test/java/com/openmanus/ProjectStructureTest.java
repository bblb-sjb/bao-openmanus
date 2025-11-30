package com.openmanus;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 项目基础测试
 *
 * 验证项目基础结构是否正确
 */
class ProjectStructureTest {

    @Test
    void testProjectStructure() {
        // 验证包结构存在
        assertNotNull(OpenManusApplication.class);
        assertNotNull(com.openmanus.infrastructure.config.OpenManusConfig.class);
    }

    @Test
    void testJavaVersion() {
        // 验证 Java 版本
        String javaVersion = System.getProperty("java.version");
        assertNotNull(javaVersion);
        assertTrue(javaVersion.startsWith("21") ||
                   javaVersion.startsWith("22") ||
                   javaVersion.startsWith("23"),
                   "Java version should be 21 or higher, but got: " + javaVersion);
    }
}