package org.autojs.autojs.project;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Linear scanner used by the fallback parser of project.json ({@code ProjectConfig.tryReadCrucialData}),
 * which only runs when both Gson and {@code JsonUtils.repairJson} have failed
 * (docs/issues/ROADMAP.md D10 / D11 / D13 - D15 / D18 / D19 / D27, T20 / T22 / T25 - T28 / T75 - T78 / T120 - T122).
 * <p>
 * The text is scanned once without regular expressions. Strings (with backslash escapes) and comments (line comments
 * starting with a double slash or a hash, and block comments) are skipped, the opening brackets of both kinds are counted alike,
 * and a closing bracket without an opening one is ignored. A string or an unquoted literal followed by a colon is a key.
 * A double quote always opens a string (which runs to the end of the text if it is not closed). A single quote opens a string
 * only at the start of a token (at the start of the text, after whitespace, a comment or one of the characters
 * {@code { } [ ] : , ; =}) and only if an unescaped closing single quote follows; otherwise it is an ordinary character (T26).
 * An unquoted literal is a run of characters other than the 16 that end one in the lenient mode of Gson
 * ({@code / \ ; # = { } [ ] : ,}, space, tab, form feed, carriage return and line feed), so quotes inside it are ordinary
 * characters, and an apostrophe inside it (such as {@code Tom's}) does not swallow the text after it (D19, T77).
 * <ul>
 *     <li>{@link #keys()}: the keys found, each with its name unescaped as Gson reads it (an unquoted key as written)
 *     and sanitized as Gson compares it (D18, T75), and with its position (T76).</li>
 *     <li>{@link #strippedText()}: the text in which the value of each top-level key {@code node}, {@code bun} or {@code agent}
 *     (quoted or not, compared after unescaping and sanitizing, so {@code NODE} counts as well) that starts with a bracket
 *     is replaced by spaces, from the opening bracket to the matching closing one, or to the end of the text if it is not closed.
 *     The length is kept, so the indices of the original text stay valid.</li>
 *     <li>{@link #labelAt(int)}: for the index at which a key starts, whether the key is at the top level, directly in the
 *     {@code build} section (or its alias {@code buildInfo}) or elsewhere. Without a root object the outermost keys are the top-level keys.
 *     Every character inside a single-quoted string is labelled {@link #IN_SINGLE_QUOTED}.</li>
 *     <li>{@link #launchSectionKey()} / {@link #buildSectionKey()}: the top-level key as written (unescaped) that Gson takes for
 *     the {@code launchConfig} / {@code build} section, so that saving keeps it (D13, T28).</li>
 *     <li>{@link #readStringValue}, {@link #readNumberValue}, {@link #readBooleanValue} and {@link #readStringList}:
 *     read the value of a key in one pass. List items are read by the same literal rules as string values (D27, T120).</li>
 *     <li>{@link #closingQuoteOf(String, int)} / {@link #unescape(String, int, int)}: read a string value by its quotes
 *     and unescape it by the rules of the lenient mode of Gson (D14, T25).</li>
 * </ul>
 * zh-CN:
 * <p>
 * project.json 兜底解析 ({@code ProjectConfig.tryReadCrucialData}) 使用的线性扫描器, 兜底只在 Gson 与
 * {@code JsonUtils.repairJson} 都失败时运行 (docs/issues/ROADMAP.md D10 / D11 / D13 - D15 / D18 / D19 / D27, T20 / T22 / T25 - T28 / T75 - T78 / T120 - T122).
 * <p>
 * 文本只扫描一遍, 不用正则表达式. 跳过字符串 (含反斜杠转义) 与注释 (双斜杠或井号开头的行注释, 以及块注释),
 * 两种开括号同等计数, 没有对应开括号的右括号忽略. 后跟冒号的字符串或未加引号的字面量是键.
 * 双引号总是开始一个字符串 (未闭合时到文本末尾). 单引号只在记号开头 (文本开头, 空白, 注释或 {@code { } [ ] : , ; =}
 * 之一之后) 且其后有未转义的闭单引号时才开始一个字符串, 否则是普通字符 (T26).
 * 未加引号的字面量是一串连续的字符, 不含 Gson 宽松模式里结束字面量的 16 个字符 ({@code / \ ; # = { } [ ] : ,},
 * 空格, 制表符, 换页符, 回车与换行), 所以其中的引号是普通字符, 其中的撇号 (例如 {@code Tom's}) 不会吞掉其后的文本 (D19, T77).
 * <ul>
 *     <li>{@link #keys()}: 找到的键, 每个键带有按 Gson 的读法反转义后的名称 (未加引号的键为原文),
 *     按 Gson 的比较方式清洗后的名称 (D18, T75), 以及位置 (T76).</li>
 *     <li>{@link #strippedText()}: 把顶层键 {@code node}, {@code bun}, {@code agent} (加不加引号都算, 反转义并清洗后比较,
 *     所以 {@code NODE} 也算) 以括号开头的值替换为空格, 从开括号到配对的右括号, 未闭合时到文本末尾. 长度不变,
 *     原文的下标仍然有效.</li>
 *     <li>{@link #labelAt(int)}: 以键的起点下标查询该键位于顶层, 直接位于 {@code build} 段 (或其别名 {@code buildInfo}) 内,
 *     还是其他位置. 没有根对象时, 最外层的键即顶层键. 单引号字符串内部的每个字符标为 {@link #IN_SINGLE_QUOTED}.</li>
 *     <li>{@link #launchSectionKey()} / {@link #buildSectionKey()}: Gson 取作 {@code launchConfig} / {@code build} 段的顶层键的原写法
 *     (已反转义), 供保存时保留 (D13, T28).</li>
 *     <li>{@link #readStringValue}, {@link #readNumberValue}, {@link #readBooleanValue} 与 {@link #readStringList}:
 *     一遍读出键的值. 列表项与字符串值按相同的字面量规则读取 (D27, T120).</li>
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
    private final List<Key> mKeys;
    @Nullable
    private final String mLaunchSectionKey;
    @Nullable
    private final String mBuildSectionKey;

    ProjectConfigFallbackScanner(@NonNull String text) {
        char[] chars = text.toCharArray();
        int length = chars.length;
        byte[] labels = new byte[length];
        ArrayList<Frame> frames = new ArrayList<>();
        ArrayList<Key> structuralKeys = new ArrayList<>();
        BitSet keyColons = new BitSet(length);
        String launchSectionKey = null;
        String buildSectionKey = null;

        // Start of the section being replaced by spaces and the number of frames below its frame; -1 when none.
        // zh-CN: 正在被替换为空格的段的起点, 以及其帧之下的帧数; 没有时为 -1.
        int stripStart = -1;
        int stripFrames = -1;

        // The last significant token was a string or an unquoted literal, from lastTokenStart (the opening quote or the first character)
        // to lastTokenEnd (the closing quote, the end of the literal or the end of the text, exclusive).
        // zh-CN: 上一个有效记号是字符串或未加引号的字面量, 从 lastTokenStart (开引号或首字符) 到 lastTokenEnd
        // zh-CN: (闭引号, 字面量的末尾或文本末尾, 不含).
        int lastTokenStart = -1;
        int lastTokenEnd = -1;
        boolean lastTokenQuoted = false;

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
                    lastTokenStart = i;
                    lastTokenEnd = end;
                    lastTokenQuoted = true;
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
                lastTokenStart = start;
                lastTokenEnd = Math.min(i, length);
                lastTokenQuoted = true;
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
            if (isLiteral(c)) {
                // An unquoted literal, such as a key, a number, a keyword or an unquoted string (D19, T77).
                // zh-CN: 未加引号的字面量, 例如键, 数值, 关键字或未加引号的字符串 (D19, T77).
                int start = i++;
                while (i < length && isLiteral(chars[i])) i++;
                lastTokenStart = start;
                lastTokenEnd = i;
                lastTokenQuoted = false;
                pendingKey = null;
                tokenStart = false;
                continue;
            }
            tokenStart = isTokenDelimiter(c);
            if (c == ':') {
                if (lastTokenStart >= 0) {
                    byte label = labelOfKeyIn(frames);
                    // The name as Gson reads it, then sanitized as Gson compares it (D18, T75).
                    // zh-CN: Gson 读出的名称, 再按 Gson 的比较方式清洗 (D18, T75).
                    String name = lastTokenQuoted
                            ? unescape(text, lastTokenStart + 1, lastTokenEnd)
                            : text.substring(lastTokenStart, lastTokenEnd);
                    String sanitizedName = sanitize(name);
                    labels[lastTokenStart] = label;
                    keyColons.set(i);
                    if (stripStart < 0) {
                        structuralKeys.add(new Key(lastTokenStart, i, name, sanitizedName, label));
                    }
                    pendingKey = sanitizedName;
                    pendingLabel = label;
                    if (label == TOP_LEVEL) {
                        // Gson takes the last matching top-level key whatever its value is (T28).
                        // zh-CN: 无论值是什么, Gson 都取最后一个命中的顶层键 (T28).
                        if (isLaunchSection(sanitizedName)) {
                            launchSectionKey = name;
                        } else if (isBuildSection(sanitizedName)) {
                            buildSectionKey = name;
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
            lastTokenStart = -1;
            i++;
        }
        if (stripStart >= 0) {
            Arrays.fill(chars, stripStart, length, ' ');
        }
        mKeyLabels = labels;
        mStrippedText = new String(chars);
        mKeys = Collections.unmodifiableList(withDoubleQuotedKeysIn(mStrippedText, labels, keyColons, structuralKeys));
        mLaunchSectionKey = launchSectionKey;
        mBuildSectionKey = buildSectionKey;
    }

    /**
     * The keys in the order of their start indices: the keys found by the scan outside the stripped sections, and the double-quoted
     * keys found anywhere else in the stripped text (for example in a comment or after an unbalanced quote), as in P8 (Q14, T76).
     * Such a double-quoted key is a pair of consecutive double quotes, the opening one not inside a single-quoted string and the closing
     * one not escaped, whose content has no whitespace and none of the characters {@code { } [ ] : , ; '}, followed by optional
     * whitespace and a colon that does not already follow a key found by the scan. Its label is {@link #NOT_A_KEY}.
     * zh-CN: 按起点下标排列的键: 扫描在剔除段之外找到的键, 以及剔除后的文本中其他位置 (例如注释里或引号不配对之后)
     * 的双引号键, 与 P8 相同 (Q14, T76). 这样的双引号键是一对相邻的双引号, 开引号不在单引号字符串内, 闭引号未被转义,
     * 其内容不含空白, 也不含 {@code { } [ ] : , ; '} 中的字符, 其后是可选的空白与一个冒号, 且该冒号不是扫描找到的键之后的冒号.
     * 其标签为 {@link #NOT_A_KEY}.
     */
    @NonNull
    List<Key> keys() {
        return mKeys;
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
     * The label of the key that starts at [index] (its opening quote, or the first character of an unquoted key):
     * {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION}, {@link #IN_SINGLE_QUOTED} if [index] is inside a single-quoted
     * string, or {@link #NOT_A_KEY} if the scan found no key there (for example text inside a double-quoted string value or a comment).
     * zh-CN: 起点 (开引号, 或未加引号的键的首字符) 位于 [index] 的键的标签: {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION};
     * [index] 位于单引号字符串内部时为 {@link #IN_SINGLE_QUOTED}; 扫描在该处没有找到键时 (例如双引号字符串值或注释里的文本) 为 {@link #NOT_A_KEY}.
     */
    byte labelAt(int index) {
        return index >= 0 && index < mKeyLabels.length ? mKeyLabels[index] : NOT_A_KEY;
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
     * Reads the string value at [from] and passes it to [sink] (D14 / D19, T25 / T77): a string in double or single quotes, unescaped
     * (see {@link #unescape}), or an unquoted literal. As the lenient mode of Gson reads it, the keywords {@code true} and {@code false}
     * (in any letter case) give {@code "true"} and {@code "false"}, and any other literal, a number included, gives the text as written.
     * The keyword {@code null} (in any letter case) is not a value (Q79), nor is a literal followed by a colon, which is the next key.
     * zh-CN: 读取位于 [from] 的字符串值并交给 [sink] (D14 / D19, T25 / T77): 双引号或单引号字符串 (反转义, 见 {@link #unescape}),
     * 或未加引号的字面量. 与 Gson 宽松模式的读法相同, 关键字 {@code true}, {@code false} (大小写不限) 得到 {@code "true"}, {@code "false"},
     * 其他字面量 (包括数值) 得到原文. 关键字 {@code null} (大小写不限) 不算值 (Q79), 后跟冒号的字面量也不算, 它是下一个键.
     *
     * @return the index after the value, or -1 if there is no such value at [from] (a quoted string that is not closed included).
     * zh-CN: 值之后的下标; [from] 处没有这样的值 (包括未闭合的引号字符串) 时为 -1.
     */
    static int readStringValue(@NonNull String text, int from, @NonNull Consumer<String> sink) {
        int length = text.length();
        if (from < 0 || from >= length) return -1;
        char c = text.charAt(from);
        if (c == '"' || c == '\'') {
            int end = closingQuoteOf(text, from);
            if (end < 0) return -1;
            sink.accept(unescape(text, from + 1, end));
            return end + 1;
        }
        if (!isLiteral(c)) return -1;
        int end = from + 1;
        while (end < length && isLiteral(text.charAt(end))) end++;
        if (isKeyword(text, from, end, "null")) return -1;
        int next = skipWhitespace(text, end);
        if (next < length && text.charAt(next) == ':') return -1;
        if (isKeyword(text, from, end, "true")) {
            sink.accept("true");
        } else if (isKeyword(text, from, end, "false")) {
            sink.accept("false");
        } else {
            sink.accept(text.substring(from, end));
        }
        return end;
    }

    /**
     * Reads the number at [from] and passes its digits to [sink]: an optional quote (either kind), one or more ASCII digits and
     * an optional quote, without a check of what follows, as with the former pattern (T78).
     * zh-CN: 读取位于 [from] 的数值并把其数字交给 [sink]: 可选的引号 (任一种), 一个或多个 ASCII 数字, 可选的引号,
     * 不检查其后的内容, 与此前的模式相同 (T78).
     *
     * @return the index after the number (and its closing quote if any), or -1 if there is no number at [from].
     * zh-CN: 数值 (及其闭引号, 如有) 之后的下标; [from] 处没有数值时为 -1.
     */
    static int readNumberValue(@NonNull String text, int from, @NonNull Consumer<String> sink) {
        int length = text.length();
        if (from < 0) return -1;
        int i = from;
        if (i < length && isQuote(text.charAt(i))) i++;
        int digits = i;
        while (i < length && text.charAt(i) >= '0' && text.charAt(i) <= '9') i++;
        if (i == digits) return -1;
        sink.accept(text.substring(digits, i));
        if (i < length && isQuote(text.charAt(i))) i++;
        return i;
    }

    /**
     * Reads the boolean at [from] and passes it to [sink]: an optional quote (either kind), {@code true} or {@code false} in any
     * letter case and an optional quote, without a check of what follows, as with the former pattern.
     * zh-CN: 读取位于 [from] 的布尔值并交给 [sink]: 可选的引号 (任一种), 大小写不限的 {@code true} 或 {@code false}, 可选的引号,
     * 不检查其后的内容, 与此前的模式相同.
     *
     * @return the index after the boolean (and its closing quote if any), or -1 if there is no boolean at [from].
     * zh-CN: 布尔值 (及其闭引号, 如有) 之后的下标; [from] 处没有布尔值时为 -1.
     */
    static int readBooleanValue(@NonNull String text, int from, @NonNull Consumer<Boolean> sink) {
        int length = text.length();
        if (from < 0) return -1;
        int i = from;
        if (i < length && isQuote(text.charAt(i))) i++;
        boolean value;
        if (startsWithKeyword(text, i, "true")) {
            value = true;
            i += 4;
        } else if (startsWithKeyword(text, i, "false")) {
            value = false;
            i += 5;
        } else {
            return -1;
        }
        sink.accept(value);
        if (i < length && isQuote(text.charAt(i))) i++;
        return i;
    }

    /**
     * Reads the list of strings whose opening bracket is at [from] as the lenient mode of Gson reads a list of strings (D27, T120 - T122).
     * Each item is a string in double or single quotes, unescaped (see {@link #unescape}), or an unquoted literal (see {@link #isLiteral}):
     * the keywords {@code true} and {@code false} (in any letter case) give {@code "true"} and {@code "false"}, and any other literal,
     * a number included, gives the text as written, as in {@link #readStringValue}. Items are separated by commas or semicolons, and
     * whitespace and comments (see {@link #skipSpaceAndComments}) may come between the tokens. An empty item (two separators in a row,
     * a separator after the opening bracket or before the closing one) and the keyword {@code null} are skipped, where Gson
     * keeps a null element (Q122); a list whose items are all skipped is read as an empty list (T122).
     * The list is not read, as Gson fails on it as well, if an item is a nested list or an object, if an item is followed by anything
     * other than a separator or the closing bracket (a colon, an equals sign, another item), if a quoted item or a block comment is
     * not closed, or if the text ends before the closing bracket (T121). The list is read in one pass, so a long list does not exhaust
     * a backtracking stack.
     * zh-CN: 按 Gson 宽松模式读取字符串列表的方式, 读取开括号位于 [from] 的字符串列表 (D27, T120 - T122).
     * 每一项是双引号或单引号字符串 (反转义, 见 {@link #unescape}), 或未加引号的字面量 (见 {@link #isLiteral}): 与 {@link #readStringValue}
     * 相同, 关键字 {@code true}, {@code false} (大小写不限) 得到 {@code "true"}, {@code "false"}, 其他字面量 (包括数值) 得到原文.
     * 项之间以逗号或分号分隔, 记号之间可以有空白与注释 (见 {@link #skipSpaceAndComments}). 空项 (两个分隔符相连, 开括号之后
     * 或右括号之前的分隔符) 与关键字 {@code null} 跳过, Gson 在这些位置保留 null 元素 (Q122); 各项都被跳过的列表读作空列表 (T122).
     * 以下情况不读取该列表, Gson 同样读取失败: 某项是嵌套的列表或对象, 某项之后不是分隔符或右括号 (冒号, 等号, 另一项),
     * 引号项或块注释未闭合, 文本在右括号之前结束 (T121). 列表只读一遍, 长列表不会耗尽回溯栈.
     *
     * @return the index after the closing bracket, or -1 if the text at [from] is not such a list (the content of [items] is then undefined).
     * zh-CN: 右括号之后的下标; [from] 处不是这样的列表时为 -1 (此时 [items] 的内容无意义).
     */
    static int readStringList(@NonNull String text, int from, @NonNull List<String> items) {
        int length = text.length();
        if (from < 0 || from >= length || text.charAt(from) != '[') return -1;
        int i = skipSpaceAndComments(text, from + 1);
        if (i < 0 || i >= length) return -1;
        if (text.charAt(i) == ']') return i + 1;
        while (true) {
            // At the position of an item.
            // zh-CN: 位于一项的位置.
            char c = text.charAt(i);
            if (c == ']') {
                // An empty item after a separator, skipped (Q122).
                // zh-CN: 分隔符之后的空项, 跳过 (Q122).
                return i + 1;
            }
            if (c == '"' || c == '\'') {
                int end = closingQuoteOf(text, i);
                if (end < 0) return -1;
                items.add(unescape(text, i + 1, end));
                i = end + 1;
            } else if (isLiteral(c)) {
                int end = i + 1;
                while (end < length && isLiteral(text.charAt(end))) end++;
                if (isKeyword(text, i, end, "true")) {
                    items.add("true");
                } else if (isKeyword(text, i, end, "false")) {
                    items.add("false");
                } else if (!isKeyword(text, i, end, "null")) {
                    items.add(text.substring(i, end));
                }
                i = end;
            } else if (c != ',' && c != ';') {
                // A nested list or object, a colon, an equals sign, a slash or a backslash: Gson fails as well (T121).
                // zh-CN: 嵌套的列表或对象, 冒号, 等号, 斜杠或反斜杠: Gson 同样读取失败 (T121).
                return -1;
            }
            // A separator here is an empty item, which is skipped (Q122); it is read as the separator below.
            // zh-CN: 此处的分隔符是空项, 跳过 (Q122), 由下面作为分隔符读取.
            i = skipSpaceAndComments(text, i);
            if (i < 0 || i >= length) return -1;
            c = text.charAt(i);
            if (c == ']') return i + 1;
            if (c != ',' && c != ';') return -1;
            i = skipSpaceAndComments(text, i + 1);
            if (i < 0 || i >= length) return -1;
        }
    }

    /**
     * The index of the first character at or after [from] that is neither whitespace nor part of a comment, or the length of [text].
     * As in the lenient mode of Gson, whitespace is a space, a tab, a carriage return or a line feed only (unlike {@link #skipWhitespace},
     * so a form feed ends a list item and is not skipped, and a Unicode space character is part of an unquoted literal), and a comment
     * is a line comment starting with a double slash or a hash and running to the next carriage return or line feed (or to the end
     * of the text), or a block comment from a slash and an asterisk to the next asterisk and slash (T120). A slash not followed by
     * a slash or an asterisk is not skipped.
     * zh-CN: [from] 处或其后第一个既不是空白也不属于注释的字符的下标, 没有时为 [text] 的长度. 与 Gson 宽松模式相同,
     * 空白只有空格, 制表符, 回车与换行 (与 {@link #skipWhitespace} 不同, 所以换页符结束一个列表项且不被跳过, Unicode 空格类字符
     * 属于未加引号的字面量), 注释是双斜杠或井号开头, 到下一个回车或换行 (或文本末尾) 为止的行注释, 以及从斜杠加星号到下一个
     * 星号加斜杠的块注释 (T120). 后面不是斜杠或星号的斜杠不跳过.
     *
     * @return the index, or -1 if a block comment is not closed.
     * zh-CN: 该下标; 块注释未闭合时为 -1.
     */
    static int skipSpaceAndComments(@NonNull String text, int from) {
        int length = text.length();
        int i = from;
        while (true) {
            while (i < length && isGsonWhitespace(text.charAt(i))) i++;
            if (i >= length) return i;
            char c = text.charAt(i);
            boolean lineComment = c == '#' || c == '/' && i + 1 < length && text.charAt(i + 1) == '/';
            if (lineComment) {
                while (i < length && text.charAt(i) != '\n' && text.charAt(i) != '\r') i++;
                continue;
            }
            if (c == '/' && i + 1 < length && text.charAt(i + 1) == '*') {
                int close = text.indexOf("*/", i + 2);
                if (close < 0) return -1;
                i = close + 2;
                continue;
            }
            return i;
        }
    }

    private static boolean isGsonWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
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

    /**
     * Same as the key sanitizing of {@code FuzzyDeserializer}: ASCII letters and digits only, in lower case (D18, T75).
     * zh-CN: 与 {@code FuzzyDeserializer} 的键清洗相同: 只保留 ASCII 字母与数字, 转为小写 (D18, T75).
     */
    @NonNull
    static String sanitize(@NonNull String name) {
        int length = name.length();
        StringBuilder builder = new StringBuilder(Math.min(length, 32));
        for (int i = 0; i < length; i++) {
            char c = name.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                builder.append((char) (c + ('a' - 'A')));
            } else if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    /**
     * The index of the first character at or after [from] that is neither whitespace nor a space character, or the length of [text].
     * zh-CN: [from] 处或其后第一个既不是空白也不是空格类字符的字符的下标, 没有时为 [text] 的长度.
     */
    static int skipWhitespace(@NonNull String text, int from) {
        int i = from;
        while (i < text.length() && (Character.isWhitespace(text.charAt(i)) || Character.isSpaceChar(text.charAt(i)))) i++;
        return i;
    }

    /**
     * Whether [c] may be part of an unquoted literal in the lenient mode of Gson (D19, T77): any character except
     * {@code / \ ; # = { } [ ] : ,}, space, tab, form feed, carriage return and line feed. Quotes are literal characters
     * (a quote opens a string only at the start of a token).
     * zh-CN: [c] 是否可以出现在 Gson 宽松模式的未加引号字面量里 (D19, T77): 除 {@code / \ ; # = { } [ ] : ,}, 空格, 制表符,
     * 换页符, 回车与换行以外的任何字符. 引号是字面量字符 (引号只在记号开头才开始一个字符串).
     */
    static boolean isLiteral(char c) {
        switch (c) {
            case '/':
            case '\\':
            case ';':
            case '#':
            case '=':
            case '{':
            case '}':
            case '[':
            case ']':
            case ':':
            case ',':
            case ' ':
            case '\t':
            case '\f':
            case '\r':
            case '\n':
                return false;
            default:
                return true;
        }
    }

    /**
     * Adds to [structuralKeys] the double-quoted keys found anywhere else in [stripped] (see {@link #keys()}), in the order of start indices.
     * Each double quote is visited once and the ranges between consecutive quotes do not overlap, so the pass is linear.
     * zh-CN: 把 [stripped] 中其他位置的双引号键 (见 {@link #keys()}) 按起点下标并入 [structuralKeys].
     * 每个双引号只访问一次, 相邻双引号之间的范围互不重叠, 所以这一遍是线性的.
     */
    @NonNull
    private static List<Key> withDoubleQuotedKeysIn(@NonNull String stripped, byte[] labels, BitSet keyColons, List<Key> structuralKeys) {
        int length = stripped.length();
        ArrayList<Key> keys = new ArrayList<>(structuralKeys.size());
        int next = 0;
        int previousQuote = -1;
        for (int quote = stripped.indexOf('"'); quote >= 0; quote = stripped.indexOf('"', quote + 1)) {
            int open = previousQuote;
            previousQuote = quote;
            if (open < 0 || labels[open] == IN_SINGLE_QUOTED || isEscaped(stripped, open, quote)) continue;
            int colon = skipWhitespace(stripped, quote + 1);
            if (colon >= length || stripped.charAt(colon) != ':' || keyColons.get(colon)) continue;
            if (!isPlainKeyName(stripped, open + 1, quote)) continue;
            String name = unescape(stripped, open + 1, quote);
            while (next < structuralKeys.size() && structuralKeys.get(next).start < open) {
                keys.add(structuralKeys.get(next++));
            }
            keys.add(new Key(open, colon, name, sanitize(name), NOT_A_KEY));
        }
        while (next < structuralKeys.size()) {
            keys.add(structuralKeys.get(next++));
        }
        return keys;
    }

    private static boolean isEscaped(@NonNull String text, int open, int quote) {
        int backslashes = 0;
        for (int i = quote - 1; i > open && text.charAt(i) == '\\'; i--) backslashes++;
        return (backslashes & 1) == 1;
    }

    private static boolean isPlainKeyName(@NonNull String text, int from, int to) {
        if (from >= to) return false;
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) return false;
            switch (c) {
                case '{':
                case '}':
                case '[':
                case ']':
                case ':':
                case ',':
                case ';':
                case '\'':
                    return false;
                default:
                    break;
            }
        }
        return true;
    }

    private static boolean isQuote(char c) {
        return c == '"' || c == '\'';
    }

    /**
     * Whether [keyword] (in lower case) starts at [from] in [text], ASCII letters compared in any case, as Gson compares keywords.
     * zh-CN: [text] 中 [from] 处是否以 [keyword] (小写) 开头, ASCII 字母不区分大小写, 与 Gson 比较关键字的方式相同.
     */
    private static boolean startsWithKeyword(@NonNull String text, int from, @NonNull String keyword) {
        if (from < 0 || from + keyword.length() > text.length()) return false;
        for (int i = 0; i < keyword.length(); i++) {
            char c = text.charAt(from + i);
            if (c >= 'A' && c <= 'Z') c = (char) (c + ('a' - 'A'));
            if (c != keyword.charAt(i)) return false;
        }
        return true;
    }

    private static boolean isKeyword(@NonNull String text, int from, int to, @NonNull String keyword) {
        return to - from == keyword.length() && startsWithKeyword(text, from, keyword);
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
     * A key found in the text.
     * zh-CN: 文本中找到的一个键.
     */
    static final class Key {

        /**
         * The index of the opening quote, or of the first character of an unquoted key.
         * zh-CN: 开引号的下标, 或未加引号的键的首字符的下标.
         */
        final int start;

        /**
         * The index of the colon after the key.
         * zh-CN: 键之后的冒号的下标.
         */
        final int colon;

        /**
         * The name as Gson reads it: unescaped (see {@link #unescape}) if quoted, as written if not.
         * zh-CN: Gson 读出的名称: 加引号的已反转义 (见 {@link #unescape}), 未加引号的为原文.
         */
        @NonNull
        final String name;

        /**
         * The name sanitized as Gson compares it (see {@link #sanitize}).
         * zh-CN: 按 Gson 的比较方式清洗后的名称 (见 {@link #sanitize}).
         */
        @NonNull
        final String sanitizedName;

        /**
         * {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION}, or {@link #NOT_A_KEY} for a double-quoted key found
         * outside the structure (see {@link #keys()}).
         * zh-CN: {@link #TOP_LEVEL}, {@link #BUILD_SECTION}, {@link #OTHER_SECTION}; 在结构之外找到的双引号键 (见 {@link #keys()})
         * 为 {@link #NOT_A_KEY}.
         */
        final byte label;

        Key(int start, int colon, @NonNull String name, @NonNull String sanitizedName, byte label) {
            this.start = start;
            this.colon = colon;
            this.name = name;
            this.sanitizedName = sanitizedName;
            this.label = label;
        }

        @NonNull
        @Override
        public String toString() {
            return name + "@" + start + "/" + label;
        }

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
