package org.autojs.autojs.project;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Linear scanner used by the regex fallback parser of project.json ({@code ProjectConfig.tryReadCrucialData}),
 * which only runs when both Gson and {@code JsonUtils.repairJson} have failed (docs/issues/ROADMAP.md D10 / D11, T20 / T22).
 * <p>
 * The text is scanned once without regular expressions. Double-quoted strings (with backslash escapes) and comments
 * (line comments starting with a double slash or a hash, and block comments) are skipped, the opening brackets
 * of both kinds are counted alike, and a closing bracket without an opening one is ignored. A string followed by a colon is a key.
 * <ul>
 *     <li>{@link #strippedText()}: the text in which the value of each top-level key {@code node}, {@code bun} or {@code agent}
 *     (compared after the same sanitizing as Gson, so {@code NODE} counts as well) that starts with a bracket is replaced by spaces,
 *     from the opening bracket to the matching closing one, or to the end of the text if it is not closed.
 *     The length is kept, so the indices of the original text stay valid.</li>
 *     <li>{@link #labelAt(int)}: for the index of the opening quote of a key, whether the key is at the top level, directly in the
 *     {@code build} section (or its alias {@code buildInfo}) or elsewhere. Without a root object the outermost keys are the top-level keys.</li>
 *     <li>{@link #readStringList(String, int, List)}: reads the value of a list key (such as {@code assets}) in one pass.</li>
 * </ul>
 * zh-CN:
 * <p>
 * project.json 正则兜底解析 ({@code ProjectConfig.tryReadCrucialData}) 使用的线性扫描器, 兜底只在 Gson 与
 * {@code JsonUtils.repairJson} 都失败时运行 (docs/issues/ROADMAP.md D10 / D11, T20 / T22).
 * <p>
 * 文本只扫描一遍, 不用正则表达式. 跳过双引号字符串 (含反斜杠转义) 与注释 (双斜杠或井号开头的行注释, 以及块注释),
 * 两种开括号同等计数, 没有对应开括号的右括号忽略. 后跟冒号的字符串是键.
 * <ul>
 *     <li>{@link #strippedText()}: 把顶层键 {@code node}, {@code bun}, {@code agent} (按与 Gson 相同的方式清洗后比较,
 *     所以 {@code NODE} 也算) 以括号开头的值替换为空格, 从开括号到配对的右括号, 未闭合时到文本末尾. 长度不变,
 *     原文的下标仍然有效.</li>
 *     <li>{@link #labelAt(int)}: 以键的开引号下标查询该键位于顶层, 直接位于 {@code build} 段 (或其别名 {@code buildInfo}) 内,
 *     还是其他位置. 没有根对象时, 最外层的键即顶层键.</li>
 *     <li>{@link #readStringList(String, int, List)}: 一遍读出列表键 (例如 {@code assets}) 的值.</li>
 * </ul>
 */
final class ProjectConfigFallbackScanner {

    static final byte NOT_A_KEY = 0;
    static final byte TOP_LEVEL = 1;
    static final byte BUILD_SECTION = 2;
    static final byte OTHER_SECTION = 3;

    private final byte[] mKeyLabels;
    private final String mStrippedText;

    ProjectConfigFallbackScanner(@NonNull String text) {
        char[] chars = text.toCharArray();
        int length = chars.length;
        byte[] labels = new byte[length];
        ArrayList<Frame> frames = new ArrayList<>();

        // Start of the section being replaced by spaces and the number of frames below its frame; -1 when none.
        // zh-CN: 正在被替换为空格的段的起点, 以及其帧之下的帧数; 没有时为 -1.
        int stripStart = -1;
        int stripFrames = -1;

        // The last significant token was a string from lastStringStart (opening quote) to lastStringEnd (closing quote or end of text).
        // zh-CN: 上一个有效记号是字符串, 从 lastStringStart (开引号) 到 lastStringEnd (闭引号或文本末尾).
        int lastStringStart = -1;
        int lastStringEnd = -1;

        // The last significant token was the colon after a key, whose sanitized name and label are kept for the value.
        // zh-CN: 上一个有效记号是键后的冒号, 保留该键清洗后的名称与标签, 供其值使用.
        String pendingKey = null;
        byte pendingLabel = NOT_A_KEY;

        int i = 0;
        while (i < length) {
            char c = chars[i];
            if (c == '"') {
                int start = i++;
                while (i < length && chars[i] != '"') {
                    i += chars[i] == '\\' ? 2 : 1;
                }
                lastStringStart = start;
                lastStringEnd = Math.min(i, length);
                pendingKey = null;
                i++;
                continue;
            }
            if (c == '#' || c == '/' && i + 1 < length && chars[i + 1] == '/') {
                while (i < length && chars[i] != '\n' && chars[i] != '\r') i++;
                continue;
            }
            if (c == '/' && i + 1 < length && chars[i + 1] == '*') {
                i += 2;
                while (i < length && !(chars[i] == '*' && i + 1 < length && chars[i + 1] == '/')) i++;
                i += 2;
                continue;
            }
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == ':') {
                if (lastStringStart >= 0) {
                    byte label = labelOfKeyIn(frames);
                    labels[lastStringStart] = label;
                    pendingKey = sanitize(chars, lastStringStart + 1, lastStringEnd);
                    pendingLabel = label;
                } else {
                    pendingKey = null;
                }
            } else if (c == '{' || c == '[') {
                if (stripStart < 0 && pendingLabel == TOP_LEVEL && isSkippedSection(pendingKey)) {
                    stripStart = i;
                    stripFrames = frames.size();
                }
                frames.add(new Frame(c == '{', pendingKey, pendingKey == null ? NOT_A_KEY : pendingLabel));
                pendingKey = null;
            } else if (c == '}' || c == ']') {
                if (!frames.isEmpty()) {
                    frames.remove(frames.size() - 1);
                    if (stripStart >= 0 && frames.size() == stripFrames) {
                        Arrays.fill(chars, stripStart, i + 1, ' ');
                        stripStart = -1;
                    }
                }
                pendingKey = null;
            } else {
                pendingKey = null;
            }
            if (pendingKey == null) pendingLabel = NOT_A_KEY;
            lastStringStart = -1;
            i++;
        }
        if (stripStart >= 0) {
            Arrays.fill(chars, stripStart, length, ' ');
        }
        mKeyLabels = labels;
        mStrippedText = new String(chars);
    }

    /**
     * The text with the values of the top-level keys {@code node}, {@code bun} and {@code agent} replaced by spaces (same length).
     * zh-CN: 顶层键 {@code node}, {@code bun}, {@code agent} 的值被替换为空格后的文本 (长度不变).
     */
    @NonNull
    String strippedText() {
        return mStrippedText;
    }

    /**
     * The label of the key whose opening quote is at [index]: {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION},
     * or {@link #NOT_A_KEY} if no key starts there (for example text inside a string value or a comment).
     * zh-CN: 开引号位于 [index] 的键的标签: {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION};
     * 该处没有键时 (例如字符串值或注释里的文本) 为 {@link #NOT_A_KEY}.
     */
    byte labelAt(int index) {
        return index >= 0 && index < mKeyLabels.length ? mKeyLabels[index] : NOT_A_KEY;
    }

    /**
     * Reads the list of double-quoted strings whose opening bracket is at [from], in the form the fallback parser accepts:
     * an opening bracket, zero or more strings separated by commas (without a trailing comma) and a closing bracket,
     * with whitespace allowed between them. The strings are added to [items] without their quotes, with escapes kept as written.
     * The list is read in one pass, so a long list does not exhaust the backtracking stack of a regular expression.
     * zh-CN: 读取开括号位于 [from] 的双引号字符串列表, 形式与兜底解析接受的相同: 开括号, 零个或多个以逗号分隔的字符串
     * (末尾不带逗号), 右括号, 其间允许空白. 字符串去掉引号后加入 [items], 转义保持原样.
     * 列表只读一遍, 长列表不会耗尽正则表达式的回溯栈.
     *
     * @return the index after the closing bracket, or -1 if the text at [from] is not such a list (the content of [items] is then undefined).
     * zh-CN: 右括号之后的下标; [from] 处不是这样的列表时为 -1 (此时 [items] 的内容无意义).
     */
    static int readStringList(@NonNull String text, int from, @NonNull List<String> items) {
        int length = text.length();
        if (from < 0 || from >= length || text.charAt(from) != '[') return -1;
        int i = skipWhitespace(text, from + 1);
        if (i < length && text.charAt(i) == ']') return i + 1;
        while (true) {
            if (i >= length || text.charAt(i) != '"') return -1;
            int start = ++i;
            while (i < length && text.charAt(i) != '"') {
                i += text.charAt(i) == '\\' ? 2 : 1;
            }
            if (i >= length) return -1;
            items.add(text.substring(start, i));
            i = skipWhitespace(text, i + 1);
            if (i >= length) return -1;
            char c = text.charAt(i);
            if (c == ']') return i + 1;
            if (c != ',') return -1;
            i = skipWhitespace(text, i + 1);
        }
    }

    private static int skipWhitespace(@NonNull String text, int from) {
        int i = from;
        while (i < text.length() && (Character.isWhitespace(text.charAt(i)) || Character.isSpaceChar(text.charAt(i)))) i++;
        return i;
    }

    private static byte labelOfKeyIn(ArrayList<Frame> frames) {
        if (frames.isEmpty()) return TOP_LEVEL;
        Frame innermost = frames.get(frames.size() - 1);
        if (!innermost.isObject) return OTHER_SECTION;
        if (frames.size() == 1 && innermost.ownerKey == null) return TOP_LEVEL;
        if (innermost.ownerLabel == TOP_LEVEL && isBuildSection(innermost.ownerKey)) return BUILD_SECTION;
        return OTHER_SECTION;
    }

    private static boolean isSkippedSection(@Nullable String sanitizedKey) {
        return "node".equals(sanitizedKey) || "bun".equals(sanitizedKey) || "agent".equals(sanitizedKey);
    }

    private static boolean isBuildSection(@Nullable String sanitizedKey) {
        return "build".equals(sanitizedKey) || "buildinfo".equals(sanitizedKey);
    }

    /**
     * Same as the key sanitizing of {@code FuzzyDeserializer}: ASCII letters and digits only, in lower case.
     * zh-CN: 与 {@code FuzzyDeserializer} 的键清洗相同: 只保留 ASCII 字母与数字, 转为小写.
     */
    @NonNull
    private static String sanitize(char[] chars, int from, int to) {
        StringBuilder builder = new StringBuilder(Math.max(0, Math.min(to - from, 32)));
        for (int i = from; i < to; i++) {
            char c = chars[i];
            if (c >= 'A' && c <= 'Z') {
                builder.append((char) (c + ('a' - 'A')));
            } else if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    private static final class Frame {
        final boolean isObject;
        @Nullable
        final String ownerKey;
        final byte ownerLabel;

        Frame(boolean isObject, @Nullable String ownerKey, byte ownerLabel) {
            this.isObject = isObject;
            this.ownerKey = ownerKey;
            this.ownerLabel = ownerLabel;
        }
    }

}
