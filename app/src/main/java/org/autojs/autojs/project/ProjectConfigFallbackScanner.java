package org.autojs.autojs.project;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Linear scanner used by the regex fallback parser of project.json ({@code ProjectConfig.tryReadCrucialData}),
 * which only runs when both Gson and {@code JsonUtils.repairJson} have failed (docs/issues/ROADMAP.md D10 / D11 / D13 - D15, T20 / T22 / T25 - T28).
 * <p>
 * The text is scanned once without regular expressions. Strings (with backslash escapes) and comments (line comments
 * starting with a double slash or a hash, and block comments) are skipped, the opening brackets of both kinds are counted alike,
 * and a closing bracket without an opening one is ignored. A string followed by a colon is a key.
 * A double quote always opens a string (which runs to the end of the text if it is not closed). A single quote opens a string
 * only at the start of a token (at the start of the text, after whitespace, a comment or one of the characters
 * {@code { } [ ] : , ; =}) and only if an unescaped closing single quote follows; otherwise it is an ordinary character,
 * so an apostrophe inside an unquoted literal (such as {@code Tom's}) does not swallow the text after it (T26).
 * <ul>
 *     <li>{@link #strippedText()}: the text in which the value of each top-level key {@code node}, {@code bun} or {@code agent}
 *     (compared after the same sanitizing as Gson, so {@code NODE} counts as well) that starts with a bracket is replaced by spaces,
 *     from the opening bracket to the matching closing one, or to the end of the text if it is not closed.
 *     The length is kept, so the indices of the original text stay valid.</li>
 *     <li>{@link #labelAt(int)}: for the index of the opening quote of a key, whether the key is at the top level, directly in the
 *     {@code build} section (or its alias {@code buildInfo}) or elsewhere. Without a root object the outermost keys are the top-level keys.
 *     Every character inside a single-quoted string is labelled {@link #IN_SINGLE_QUOTED}.</li>
 *     <li>{@link #isCandidateKey(int)}: whether a key found by a fallback pattern counts at all (T27).</li>
 *     <li>{@link #launchSectionKey()} / {@link #buildSectionKey()}: the top-level key as written (unescaped) that Gson takes for
 *     the {@code launchConfig} / {@code build} section, so that saving keeps it (D13, T28).</li>
 *     <li>{@link #readStringList(String, int, List)}: reads the value of a list key (such as {@code assets}) in one pass.</li>
 *     <li>{@link #closingQuoteOf(String, int)} / {@link #unescape(String, int, int)}: read a string value by its quotes
 *     and unescape it by the rules of the lenient mode of Gson (D14, T25).</li>
 * </ul>
 * zh-CN:
 * <p>
 * project.json 正则兜底解析 ({@code ProjectConfig.tryReadCrucialData}) 使用的线性扫描器, 兜底只在 Gson 与
 * {@code JsonUtils.repairJson} 都失败时运行 (docs/issues/ROADMAP.md D10 / D11 / D13 - D15, T20 / T22 / T25 - T28).
 * <p>
 * 文本只扫描一遍, 不用正则表达式. 跳过字符串 (含反斜杠转义) 与注释 (双斜杠或井号开头的行注释, 以及块注释),
 * 两种开括号同等计数, 没有对应开括号的右括号忽略. 后跟冒号的字符串是键.
 * 双引号总是开始一个字符串 (未闭合时到文本末尾). 单引号只在记号开头 (文本开头, 空白, 注释或 {@code { } [ ] : , ; =}
 * 之一之后) 且其后有未转义的闭单引号时才开始一个字符串, 否则是普通字符, 所以未加引号字面量里的撇号
 * (例如 {@code Tom's}) 不会吞掉其后的文本 (T26).
 * <ul>
 *     <li>{@link #strippedText()}: 把顶层键 {@code node}, {@code bun}, {@code agent} (按与 Gson 相同的方式清洗后比较,
 *     所以 {@code NODE} 也算) 以括号开头的值替换为空格, 从开括号到配对的右括号, 未闭合时到文本末尾. 长度不变,
 *     原文的下标仍然有效.</li>
 *     <li>{@link #labelAt(int)}: 以键的开引号下标查询该键位于顶层, 直接位于 {@code build} 段 (或其别名 {@code buildInfo}) 内,
 *     还是其他位置. 没有根对象时, 最外层的键即顶层键. 单引号字符串内部的每个字符标为 {@link #IN_SINGLE_QUOTED}.</li>
 *     <li>{@link #isCandidateKey(int)}: 兜底模式找到的键是否计入 (T27).</li>
 *     <li>{@link #launchSectionKey()} / {@link #buildSectionKey()}: Gson 取作 {@code launchConfig} / {@code build} 段的顶层键的原写法
 *     (已反转义), 供保存时保留 (D13, T28).</li>
 *     <li>{@link #readStringList(String, int, List)}: 一遍读出列表键 (例如 {@code assets}) 的值.</li>
 *     <li>{@link #closingQuoteOf(String, int)} / {@link #unescape(String, int, int)}: 按引号读出字符串值,
 *     并按 Gson 宽松模式的规则反转义 (D14, T25).</li>
 * </ul>
 */
final class ProjectConfigFallbackScanner {

    static final byte NOT_A_KEY = 0;
    static final byte TOP_LEVEL = 1;
    static final byte BUILD_SECTION = 2;
    static final byte OTHER_SECTION = 3;
    static final byte IN_SINGLE_QUOTED = 4;

    private final byte[] mKeyLabels;
    private final String mStrippedText;
    @Nullable
    private final String mLaunchSectionKey;
    @Nullable
    private final String mBuildSectionKey;

    ProjectConfigFallbackScanner(@NonNull String text) {
        char[] chars = text.toCharArray();
        int length = chars.length;
        byte[] labels = new byte[length];
        ArrayList<Frame> frames = new ArrayList<>();
        String launchSectionKey = null;
        String buildSectionKey = null;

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

        // Whether the current character is at the start of a token, where a single quote may open a string (T26).
        // zh-CN: 当前字符是否位于记号开头, 单引号只在此处可能开始一个字符串 (T26).
        boolean tokenStart = true;

        // Set once a single quote at the start of a token has no closing quote. No later single quote has one either,
        // so the search is not repeated and the scan stays linear (T26).
        // zh-CN: 某个位于记号开头的单引号没有闭引号时置位. 其后的单引号同样没有闭引号, 所以不再重复查找, 扫描保持线性 (T26).
        boolean singleQuotesUnclosed = false;

        int i = 0;
        while (i < length) {
            char c = chars[i];
            if (c == '\'' && tokenStart && !singleQuotesUnclosed) {
                int end = closingQuoteOf(text, i);
                if (end >= 0) {
                    Arrays.fill(labels, i + 1, end, IN_SINGLE_QUOTED);
                    lastStringStart = i;
                    lastStringEnd = end;
                    pendingKey = null;
                    tokenStart = false;
                    i = end + 1;
                    continue;
                }
                singleQuotesUnclosed = true;
            }
            if (c == '"') {
                int start = i++;
                while (i < length && chars[i] != '"') {
                    i += chars[i] == '\\' ? 2 : 1;
                }
                lastStringStart = start;
                lastStringEnd = Math.min(i, length);
                pendingKey = null;
                tokenStart = false;
                i++;
                continue;
            }
            if (c == '#' || c == '/' && i + 1 < length && chars[i + 1] == '/') {
                while (i < length && chars[i] != '\n' && chars[i] != '\r') i++;
                tokenStart = true;
                continue;
            }
            if (c == '/' && i + 1 < length && chars[i + 1] == '*') {
                i += 2;
                while (i < length && !(chars[i] == '*' && i + 1 < length && chars[i + 1] == '/')) i++;
                i += 2;
                tokenStart = true;
                continue;
            }
            if (Character.isWhitespace(c)) {
                i++;
                tokenStart = true;
                continue;
            }
            tokenStart = isTokenDelimiter(c);
            if (c == ':') {
                if (lastStringStart >= 0) {
                    byte label = labelOfKeyIn(frames);
                    labels[lastStringStart] = label;
                    pendingKey = sanitize(chars, lastStringStart + 1, lastStringEnd);
                    pendingLabel = label;
                    if (label == TOP_LEVEL) {
                        // Gson takes the last matching top-level key whatever its value is (T28).
                        // zh-CN: 无论值是什么, Gson 都取最后一个命中的顶层键 (T28).
                        if (isLaunchSection(pendingKey)) {
                            launchSectionKey = unescape(text, lastStringStart + 1, lastStringEnd);
                        } else if (isBuildSection(pendingKey)) {
                            buildSectionKey = unescape(text, lastStringStart + 1, lastStringEnd);
                        }
                    }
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
        mLaunchSectionKey = launchSectionKey;
        mBuildSectionKey = buildSectionKey;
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
     * {@link #IN_SINGLE_QUOTED} if [index] is inside a single-quoted string, or {@link #NOT_A_KEY} if no key starts there
     * (for example text inside a double-quoted string value or a comment).
     * zh-CN: 开引号位于 [index] 的键的标签: {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION};
     * [index] 位于单引号字符串内部时为 {@link #IN_SINGLE_QUOTED}; 该处没有键时 (例如双引号字符串值或注释里的文本) 为 {@link #NOT_A_KEY}.
     */
    byte labelAt(int index) {
        return index >= 0 && index < mKeyLabels.length ? mKeyLabels[index] : NOT_A_KEY;
    }

    /**
     * Whether a key that a fallback pattern found with its opening quote at [keyStart] counts (T27): a key inside a single-quoted string
     * (with either quote) does not count, and a single-quoted key counts only where the scan found a key (followed by a colon,
     * not inside a double-quoted string or a comment). A double-quoted key elsewhere still counts, as in P8 (Q14).
     * zh-CN: 兜底模式找到的开引号位于 [keyStart] 的键是否计入 (T27): 位于单引号字符串内部的键 (两种引号都算) 不计入,
     * 单引号写的键只在扫描认作键的位置 (后跟冒号, 不在双引号字符串或注释里) 计入. 其他位置的双引号键仍计入, 与 P8 相同 (Q14).
     */
    boolean isCandidateKey(int keyStart) {
        byte label = labelAt(keyStart);
        if (label == IN_SINGLE_QUOTED) return false;
        return label != NOT_A_KEY || mStrippedText.charAt(keyStart) != '\'';
    }

    /**
     * The last top-level key as written (unescaped) whose sanitized name is {@code launchconfig} or {@code launch}, or null if none.
     * zh-CN: 清洗后为 {@code launchconfig} 或 {@code launch} 的最后一个顶层键的原写法 (已反转义), 没有时为 null.
     */
    @Nullable
    String launchSectionKey() {
        return mLaunchSectionKey;
    }

    /**
     * The last top-level key as written (unescaped) whose sanitized name is {@code build} or {@code buildinfo}, or null if none.
     * zh-CN: 清洗后为 {@code build} 或 {@code buildinfo} 的最后一个顶层键的原写法 (已反转义), 没有时为 null.
     */
    @Nullable
    String buildSectionKey() {
        return mBuildSectionKey;
    }

    /**
     * Reads the list of quoted strings (with double or single quotes) whose opening bracket is at [from], in the form the fallback
     * parser accepts: an opening bracket, zero or more strings separated by commas (without a trailing comma) and a closing bracket,
     * with whitespace allowed between them. The strings are added to [items] without their quotes and unescaped (see {@link #unescape}).
     * The list is read in one pass, so a long list does not exhaust the backtracking stack of a regular expression.
     * zh-CN: 读取开括号位于 [from] 的字符串列表 (双引号或单引号), 形式与兜底解析接受的相同: 开括号, 零个或多个以逗号分隔的字符串
     * (末尾不带逗号), 右括号, 其间允许空白. 字符串去掉引号并反转义 (见 {@link #unescape}) 后加入 [items].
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
            if (i >= length) return -1;
            int end = closingQuoteOf(text, i);
            if (end < 0) return -1;
            items.add(unescape(text, i + 1, end));
            i = skipWhitespace(text, end + 1);
            if (i >= length) return -1;
            char c = text.charAt(i);
            if (c == ']') return i + 1;
            if (c != ',') return -1;
            i = skipWhitespace(text, i + 1);
        }
    }

    /**
     * The index of the unescaped quote that closes the string whose opening quote (double or single) is at [from],
     * or -1 if [from] is not a quote or the string is not closed. A backslash escapes the character after it.
     * zh-CN: 闭合开引号 (双引号或单引号) 位于 [from] 的字符串的未转义引号的下标; [from] 处不是引号或字符串未闭合时为 -1.
     * 反斜杠转义其后的一个字符.
     */
    static int closingQuoteOf(@NonNull String text, int from) {
        int length = text.length();
        if (from < 0 || from >= length) return -1;
        char quote = text.charAt(from);
        if (quote != '"' && quote != '\'') return -1;
        int i = from + 1;
        while (i < length) {
            char c = text.charAt(i);
            if (c == quote) return i;
            i += c == '\\' ? 2 : 1;
        }
        return -1;
    }

    /**
     * Unescapes the text from [from] to [to] (exclusive) by the rules of the lenient mode of Gson (T25): a backslash before a double quote,
     * a backslash, a slash or a single quote gives that character; before b, f, n, r or t the matching control character;
     * before a line feed a line feed; before u and four hexadecimal digits that UTF-16 code unit. Any other backslash
     * (before another character, before u without four hexadecimal digits, or at the end) is kept as written, where Gson throws.
     * zh-CN: 按 Gson 宽松模式的规则反转义从 [from] 到 [to] (不含) 的文本 (T25): 反斜杠加双引号, 反斜杠, 斜杠或单引号还原为该字符;
     * 加 b, f, n, r, t 还原为对应的控制字符; 加换行 (LF) 还原为换行; 加 u 与 4 位十六进制数还原为该 UTF-16 码元.
     * 其他反斜杠 (其他字符之前, u 后不足 4 位十六进制数, 或位于末尾) 原样保留, 这些写法 Gson 会抛错.
     */
    @NonNull
    static String unescape(@NonNull String text, int from, int to) {
        int first = from;
        while (first < to && text.charAt(first) != '\\') first++;
        if (first >= to) return text.substring(from, to);
        StringBuilder builder = new StringBuilder(to - from);
        builder.append(text, from, first);
        int i = first;
        while (i < to) {
            char c = text.charAt(i);
            if (c != '\\' || i + 1 >= to) {
                builder.append(c);
                i++;
                continue;
            }
            char next = text.charAt(i + 1);
            char unescaped;
            switch (next) {
                case '"':
                case '\\':
                case '/':
                case '\'':
                case '\n':
                    unescaped = next;
                    break;
                case 'b':
                    unescaped = '\b';
                    break;
                case 'f':
                    unescaped = '\f';
                    break;
                case 'n':
                    unescaped = '\n';
                    break;
                case 'r':
                    unescaped = '\r';
                    break;
                case 't':
                    unescaped = '\t';
                    break;
                case 'u': {
                    int code = i + 6 <= to ? hex4(text, i + 2) : -1;
                    if (code >= 0) {
                        builder.append((char) code);
                        i += 6;
                        continue;
                    }
                    builder.append(c);
                    i++;
                    continue;
                }
                default:
                    builder.append(c);
                    i++;
                    continue;
            }
            builder.append(unescaped);
            i += 2;
        }
        return builder.toString();
    }

    private static int hex4(@NonNull String text, int from) {
        int code = 0;
        for (int i = from; i < from + 4; i++) {
            char c = text.charAt(i);
            int digit;
            if (c >= '0' && c <= '9') {
                digit = c - '0';
            } else if (c >= 'a' && c <= 'f') {
                digit = c - 'a' + 10;
            } else if (c >= 'A' && c <= 'F') {
                digit = c - 'A' + 10;
            } else {
                return -1;
            }
            code = code << 4 | digit;
        }
        return code;
    }

    private static int skipWhitespace(@NonNull String text, int from) {
        int i = from;
        while (i < text.length() && (Character.isWhitespace(text.charAt(i)) || Character.isSpaceChar(text.charAt(i)))) i++;
        return i;
    }

    /**
     * Characters after which a token starts (T26), as those that end an unquoted literal in the lenient mode of Gson.
     * zh-CN: 其后开始新记号的字符 (T26), 仿照 Gson 宽松模式里结束未加引号字面量的字符.
     */
    private static boolean isTokenDelimiter(char c) {
        return c == '{' || c == '}' || c == '[' || c == ']' || c == ':' || c == ',' || c == ';' || c == '=';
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

    private static boolean isLaunchSection(@Nullable String sanitizedKey) {
        return "launchconfig".equals(sanitizedKey) || "launch".equals(sanitizedKey);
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
