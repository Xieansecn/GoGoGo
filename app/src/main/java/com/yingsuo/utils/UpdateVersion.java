package com.yingsuo.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 结构化版本比较：按数字段逐段比较，替代字符串 contains 判断，避免 1.1 误匹配 1.10 等问题。
 */
public final class UpdateVersion {
    private static final Pattern VERSION_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)*)");

    private UpdateVersion() {
    }

    /**
     * 仅当远端版本严格大于本地版本时返回 true；任一侧无法解析时返回 false（不误报更新）。
     */
    public static boolean isRemoteNewer(String currentVersion, String tagName, String releaseName) {
        int[] current = parse(currentVersion);
        int[] remote = parse(tagName);
        if (remote == null) {
            remote = parse(releaseName);
        }
        if (current == null || remote == null) {
            return false;
        }
        return compare(remote, current) > 0;
    }

    /**
     * 从标签或标题中提取规范化版本号文本（如 v1.14.0 -> 1.14.0），无法解析时返回 null。
     */
    public static String extractVersionString(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.startsWith("v") || text.startsWith("V")) {
            text = text.substring(1);
        }
        Matcher matcher = VERSION_PATTERN.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    static int[] parse(String raw) {
        String matched = extractVersionString(raw);
        if (matched == null) {
            return null;
        }
        String[] parts = matched.split("\\.");
        int[] result = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                result[i] = Integer.parseInt(parts[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return result;
    }

    static int compare(int[] left, int[] right) {
        int length = Math.max(left.length, right.length);
        for (int i = 0; i < length; i++) {
            int l = i < left.length ? left[i] : 0;
            int r = i < right.length ? right[i] : 0;
            if (l != r) {
                return Integer.compare(l, r);
            }
        }
        return 0;
    }
}
