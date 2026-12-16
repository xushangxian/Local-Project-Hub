package com.localprojecthub;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 冒烟测试：验证 JUnit 5 测试框架与构建配置可用。
 */
class SmokeTest {

    @Test
    void projectBaselineIsJava21() {
        String version = System.getProperty("java.version");
        assertTrue(version.startsWith("21"), "预期运行在 Java 21，实际为 " + version);
    }

    @Test
    void appConstantsAreValid() {
        assertEquals("Local Project Hub", MainApp.APP_NAME);
        assertNotNull(MainApp.APP_VERSION);
    }
}
