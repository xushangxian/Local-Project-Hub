package com.localprojecthub.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * 轻量 SQL 脚本执行器：读取 classpath 下的 .sql 资源，按语句逐条执行。
 *
 * <p>仅用于执行项目自带的建表脚本（无存储过程、无 BEGIN...END 块），
 * 因此用简单状态机处理单行注释（--）与字符串字面量中的分号即可。</p>
 */
public final class SqlScriptRunner {

    /** 读取 classpath 资源并按分号拆分为 SQL 语句（去掉注释与空语句）。 */
    public static List<String> readStatements(String resourcePath) throws IOException {
        String script;
        try (InputStream in = SqlScriptRunner.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("找不到 SQL 资源: " + resourcePath);
            }
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return splitStatements(script);
    }

    /** 执行脚本中的全部语句。 */
    public static void execute(Connection connection, String resourcePath) throws IOException, SQLException {
        List<String> statements = readStatements(resourcePath);
        try (Statement stmt = connection.createStatement()) {
            for (String sql : statements) {
                stmt.execute(sql);
            }
        }
    }

    static List<String> splitStatements(String script) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inLineComment = false;
        // 触发器体含多个分号（BEGIN...END 块），需要整块作为一条语句：
        // 检测到当前语句是 CREATE TRIGGER 后，进入块模式，仅当出现 END; 才切分。
        boolean inTriggerBlock = false;

        for (int i = 0; i < script.length(); i++) {
            char c = script.charAt(i);
            char next = (i + 1 < script.length()) ? script.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    current.append('\n');
                }
                continue;
            }
            if (!inSingleQuote && c == '-' && next == '-') {
                inLineComment = true;
                i++; // 跳过第二个 '-'
                continue;
            }
            if (c == '\'') {
                inSingleQuote = !inSingleQuote;
                current.append(c);
                continue;
            }
            if (c == ';' && !inSingleQuote) {
                if (inTriggerBlock) {
                    // 仅当分号紧跟在 END 之后（忽略空白/换行）才表示触发器结束
                    String trimmed = current.toString().stripTrailing();
                    if (endsWithWord(trimmed, "END")) {
                        addStatement(result, current);
                        inTriggerBlock = false;
                    } else {
                        current.append(c); // 块内分号，保留
                    }
                } else {
                    addStatement(result, current);
                }
                continue;
            }
            current.append(c);
            // 一旦识别出当前语句是 CREATE TRIGGER，立即进入块模式（块内含分号）
            if (!inTriggerBlock && startsWithTrigger(current.toString().stripLeading())) {
                inTriggerBlock = true;
            }
        }
        addStatement(result, current);
        return result;
    }

    /** 追加一条非空语句。 */
    private static void addStatement(List<String> result, StringBuilder sb) {
        String sql = sb.toString().trim();
        if (!sql.isEmpty()) {
            result.add(sql);
        }
        sb.setLength(0);
    }

    /** 判断字符串去掉尾部空白后是否以指定单词（大小写不敏感）结尾。 */
    private static boolean endsWithWord(String s, String word) {
        return s.length() >= word.length()
                && s.regionMatches(true, s.length() - word.length(), word, 0, word.length());
    }

    /** 判断语句是否以 CREATE TRIGGER 开始（支持 CREATE TEMP TRIGGER / IF NOT EXISTS）。 */
    private static boolean startsWithTrigger(String sql) {
        String upper = sql.toUpperCase();
        return upper.startsWith("CREATE TRIGGER")
                || upper.startsWith("CREATE TEMP TRIGGER")
                || upper.startsWith("CREATE TEMPORARY TRIGGER");
    }

    private SqlScriptRunner() {
    }
}
