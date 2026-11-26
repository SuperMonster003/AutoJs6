package org.autojs.autojs.project;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.annotations.SerializedName;
import org.autojs.autojs.annotation.DeserializedMethodName;
import org.autojs.autojs.annotation.SerializedNameCompatible;
import org.autojs.autojs.annotation.SerializedNameCompatible.With;
import org.autojs.autojs.apkbuilder.keystore.KeyStore;
import org.autojs.autojs.model.explorer.ExplorerPage;
import org.autojs.autojs.pio.PFiles;
import org.autojs.autojs.pio.UncheckedIOException;
import org.autojs.autojs.util.JsonUtils;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Created by Stardust on Jan 24, 2018.
 * Modified by SuperMonster003 as of Jan 6, 2026.
 * Modified by JetBrains AI Assistant (GPT-5.3-Codex (xhigh)) as of Mar 9, 2026.
 */
public class ProjectConfig implements FuzzyDeserializer.OriginalJsonKeyAware {

    public static final String CONFIG_FILE_NAME = "project.json";
    public static final String DEFAULT_MAIN_SCRIPT_FILE_NAME = "main.js";

    private static final String TAG = "ProjectConfig";

    public static final List<String> DEFAULT_PERMISSIONS = Arrays.asList(
            "android.permission.WAKE_LOCK",
            "android.permission.INTERNET",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "android.permission.SYSTEM_ALERT_WINDOW"
    );

    private static final Gson sGson = new GsonBuilder()
            .registerTypeAdapter(ProjectConfig.class, new FuzzyDeserializer<ProjectConfig>())
            .registerTypeAdapter(LaunchConfig.class, new FuzzyDeserializer<LaunchConfig>())
            .registerTypeAdapter(ScriptConfig.class, new FuzzyDeserializer<ScriptConfig>())
            .registerTypeAdapter(BuildInfo.class, new FuzzyDeserializer<BuildInfo>())
            .setStrictness(Strictness.LENIENT)
            .setPrettyPrinting()
            .create();

    /**
     * Remember original JSON keys to preserve them on serialization (canonicalKey -> originalKey).
     * zh-CN: 记录原始 JSON key, 用于序列化写回时保留原 key (canonicalKey -> originalKey).
     */
    private final transient Map<String, String> mOriginalJsonKeys = new LinkedHashMap<>();

    @SerializedName("excludeDirs")
    @SerializedNameCompatible(with = {
            @With(value = "ignoredDirs", target = {"AutoJs4", "AutoX"}),
            @With(value = "ignore", target = {"Unknown"}),
            @With(value = "excludedDirs"),
    })
    private final List<String> mExcludedDirs = new ArrayList<>();

    @SerializedName("name")
    @SerializedNameCompatible(with = {
            @With(value = "projectName"),
    })
    private String mName;

    @SerializedName("versionName")
    @SerializedNameCompatible(with = {
            @With(value = "version"),
    })
    private String mVersionName;

    @SerializedName("versionCode")
    private int mVersionCode = 1;

    @SerializedName("packageName")
    @SerializedNameCompatible(with = {
            @With(value = "package"),
    })
    private String mPackageName;

    @SerializedName("main")
    @SerializedNameCompatible(with = {
            @With(value = "mainName"),
            @With(value = "mainScript"),
            @With(value = "mainScriptName"),
            @With(value = "mainScriptFile"),
            @With(value = "mainScriptFileName"),
            @With(value = "mainFile"),
            @With(value = "mainFileName"),
    })
    private String mMainScriptFileName = DEFAULT_MAIN_SCRIPT_FILE_NAME;

    @Nullable
    @SerializedName("type")
    @SerializedNameCompatible(with = {
            @With(value = "projectType"),
    })
    private String mProjectType;

    @Nullable
    @SerializedName(value = "assets")
    @SerializedNameCompatible(with = {
            @With(value = "asset"),
            @With(value = "assetList"),
    })
    private List<String> mAssets = new ArrayList<>();

    @SerializedName("launchConfig")
    @SerializedNameCompatible(with = {
            @With(value = "launch"),
    })
    private LaunchConfig mLaunchConfig = new LaunchConfig();

    @SerializedName("build")
    @SerializedNameCompatible(with = {
            @With(value = "buildInfo"),
    })
    private BuildInfo mBuildInfo = new BuildInfo();

    @SerializedName("icon")
    @SerializedNameCompatible(with = {
            @With(value = "iconPath"),
    })
    private String mIconPath;

    private transient Callable<Bitmap> mIconBitmapGetter;

    @Nullable
    @SerializedName(value = "abis")
    @SerializedNameCompatible(with = {
            @With(value = "abi"),
            @With(value = "abiList"),
    })
    private List<String> mAbis = new ArrayList<>();

    @Nullable
    @SerializedName(value = "libs")
    @SerializedNameCompatible(with = {
            @With(value = "lib"),
            @With(value = "libList"),
    })
    private List<String> mLibs = new ArrayList<>();

    @Nullable
    @SerializedName("node")
    private NodeConfig mNodeConfig;

    @Nullable
    @SerializedName("bun")
    private BunConfig mBunConfig;

    /** Optional Agent registration; execution validates its strict schema separately. */
    @Nullable
    @SerializedName("agent")
    private AgentManifest mAgent;

    @SerializedName("permissions")
    @SerializedNameCompatible(with = {
            @With(value = "permission"),
            @With(value = "permissionList"),
    })
    private List<String> mPermissions = new ArrayList<>(DEFAULT_PERMISSIONS);

    @SerializedName("signatureScheme")
    @SerializedNameCompatible(with = {
            @With(value = "signatureSchemes"),
            @With(value = "signature"),
    })
    @DeserializedMethodName(method = "normalizeSignatureScheme", parameterTypes = {String.class})
    private String mSignatureScheme = "V1 + V2";

    @Nullable
    private transient KeyStore mKeyStore = null;

    @SerializedName(value = "useFeatures")
    @SerializedNameCompatible(with = {
            @With(value = "useFeature"),
            @With(value = "useFeatureList"),
            @With(value = "features"),
            @With(value = "feature"),
            @With(value = "featureList"),
    })
    private List<String> mFeatures = new ArrayList<>();

    /**
     * Whether the packaged app declares the accessibility service (docs/inrt-slim/ROADMAP.md P1.5, D7). Null (the field
     * missing) and true declare it, as before; the build page writes only false.
     * zh-CN: 打包应用是否声明无障碍服务 (docs/inrt-slim/ROADMAP.md P1.5, D7). null (缺省) 与 true 均为声明, 与以前相同; 打包页只写 false.
     */
    @Nullable
    @SerializedName("accessibilityService")
    private Boolean mAccessibilityService;

    /**
     * Whether the packaged app declares the notification listener service (P1.5, D7); null and true declare it.
     * zh-CN: 打包应用是否声明通知监听服务 (P1.5, D7); null 与 true 均为声明.
     */
    @Nullable
    @SerializedName("notificationListenerService")
    private Boolean mNotificationListenerService;

    /**
     * Languages the packaged app keeps (P3.3, D5, D10), as {@link org.autojs.autojs.core.pref.Language#languageTag}s.
     * Null or empty keeps every language; the build page writes nothing when every language is selected.
     * zh-CN: 打包应用保留的语言 (P3.3, D5, D10), 取 {@link org.autojs.autojs.core.pref.Language#languageTag}.
     * null 或空数组为全部保留; 全选时打包页不写这个字段.
     */
    @Nullable
    @SerializedName("locales")
    private List<String> mLocales;

    @Nullable
    private transient String mSourcePath = null;

    public static ProjectConfig fromJson(String json) {
        if (json == null) {
            return null;
        }
        ProjectConfig config = sGson.fromJson(json, ProjectConfig.class);
        if (!isValid(config)) {
            return null;
        }
        return config;
    }

    /**
     * Parses the project fields required to execute a project without requiring APK packaging
     * metadata. User-facing script projects may intentionally omit package and version fields;
     * callers that build an APK must continue using {@link #fromJson(String)}.
     */
    @Nullable
    public static ProjectConfig fromJsonForExecution(String json) {
        if (json == null) {
            return null;
        }
        ProjectConfig config = sGson.fromJson(json, ProjectConfig.class);
        return isValidForExecution(config) ? config : null;
    }

    /**
     * Reads a project.json to switch it to canonical keys ({@link #getAliasKeys()}, {@link #useCanonicalKeys()}, D16):
     * only as normal reading does (Gson, lenient), never through {@code JsonUtils.repairJson} or the regex fallback
     * {@link #tryReadCrucialData} (T41). Both recover a file that is not valid: the repair edits the text before reading
     * (it inserts quotes after colons, which can change values), the fallback reads only the keys it knows; writing either result
     * could change more than the key names. Packaging metadata is not validated. Returns {@code null} when the read fails.
     * <p>
     * zh-CN: 读取 project.json 以改用规范键名 ({@link #getAliasKeys()}, {@link #useCanonicalKeys()}, D16): 只按正常读取的方式
     * (Gson 宽松模式), 不经 {@code JsonUtils.repairJson} 或正则兜底 {@link #tryReadCrucialData} (T41). 两者都是在还原不合法的文件:
     * 修复会在读取前改动文本 (在冒号后插入引号, 可能改变取值), 兜底只读它认识的键; 写回它们的结果可能改动键名以外的内容.
     * 不校验打包所需的字段. 读取失败时返回 {@code null}.
     */
    @Nullable
    public static ProjectConfig fromJsonForCanonicalKeys(@Nullable String json) {
        if (json == null) {
            return null;
        }
        try {
            return sGson.fromJson(json, ProjectConfig.class);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isValid(ProjectConfig config) {
        if (!isValidForExecution(config)) {
            return false;
        }
        if (TextUtils.isEmpty(config.getPackageName())) {
            return false;
        }
        if (TextUtils.isEmpty(config.getVersionName())) {
            return false;
        }
        return config.getVersionCode() != -1;
    }

    private static boolean isValidForExecution(ProjectConfig config) {
        return config != null
                && !TextUtils.isEmpty(config.getName())
                && !TextUtils.isEmpty(config.getMainScriptFileName());
    }

    public static ProjectConfig fromAssets(Context context, String path) {
        try {
            return fromJson(PFiles.read(context.getAssets().open(path)));
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static ProjectConfig fromFile(File file) {
        return fromFilePath(file.getPath());
    }

    public static ProjectConfig fromFilePath(String path) {
        String fileContents = null;
        try {
            fileContents = PFiles.read(path);
            return fromJson(fileContents);
        } catch (UncheckedIOException e) {
            if (e.getCause() instanceof FileNotFoundException) {
                return null;
            }
            throw e;
        } catch (Exception e1) {
            Log.d(TAG, "Failed to read json from file: " + path + " (" + e1.getMessage() + ")");
            if (fileContents == null) return null;
            try {
                ProjectConfig repaired = fromJson(JsonUtils.repairJson(fileContents));
                Log.d(TAG, "Successfully read repaired json from file: " + path);
                return repaired;
            } catch (Exception e2) {
                Log.d(TAG, "Failed to read repaired json from file: " + path + " (" + e2.getMessage() + ")");
                try {
                    ProjectConfig crucialData = tryReadCrucialData(fileContents, path, false);
                    Log.d(TAG, "Successfully read crucial data from file: " + path);
                    return crucialData;
                } catch (Exception e3) {
                    Log.d(TAG, "Failed to read crucial data from file: " + path + " (" + e3.getMessage() + ")");
                    return null;
                }
            }
        }
    }

    /**
     * Fallback parser, used only when both Gson and {@code JsonUtils.repairJson} have failed.
     * <p>
     * It reads the keys that {@link ProjectConfigFallbackScanner} finds in the text in which the top-level sections {@code node},
     * {@code bun} and {@code agent} are replaced by spaces (D11). Key names are compared as Gson compares them: unescaped,
     * then reduced to ASCII letters and digits in lower case (D18, T75), so an alias such as {@code version_name} or a name
     * written with Unicode escapes counts as well. Keys, string values and list items may be written with double quotes, single quotes
     * or none, by the literal rules of the lenient mode of Gson (D15 / D19 / D27, T27 / T77 / T120 - T122); string values and list items are unescaped
     * as Gson does (D14, T25). A double-quoted key outside the structure (for example in a comment) still counts, as in P8 (Q14, T76).
     * The generic words {@code version}, {@code package}, {@code signature}, {@code ignore} and {@code feature} count only as top-level keys,
     * the canonical keys {@code id}, {@code number} and {@code time} only directly in the {@code build} section (D9 / D10).
     * Within one rule the last key whose value can be read wins; of several rules for one field the one run later wins,
     * so the canonical key (marked as preferred) runs last. The top-level keys taken for the {@code launchConfig} and {@code build}
     * sections are recorded as written, so that saving keeps aliases such as {@code launch} or {@code buildInfo} (D13, T28).
     * <p>
     * zh-CN:
     * <p>
     * 兜底解析, 只在 Gson 与 {@code JsonUtils.repairJson} 都失败时使用.
     * <p>
     * 读取 {@link ProjectConfigFallbackScanner} 在顶层 {@code node}, {@code bun}, {@code agent} 三段被替换为空格后的文本中找到的键 (D11).
     * 键名按 Gson 的方式比较: 先反转义, 再只保留 ASCII 字母与数字并转为小写 (D18, T75), 所以 {@code version_name} 这类别名
     * 与用 Unicode 转义写的键名同样识别. 键, 字符串值与列表项可以用双引号, 单引号书写, 也可以不加引号, 规则与 Gson 宽松模式的字面量规则一致
     * (D15 / D19 / D27, T27 / T77 / T120 - T122); 字符串值与列表项按 Gson 的方式反转义 (D14, T25). 结构之外 (例如注释里) 的双引号键仍计入,
     * 与 P8 相同 (Q14, T76). 通用词 {@code version}, {@code package}, {@code signature}, {@code ignore}, {@code feature} 只算顶层键,
     * 规范键 {@code id}, {@code number}, {@code time} 只在直接位于 {@code build} 段内时识别 (D9 / D10).
     * 同一规则内最后一个能读出值的键有效; 同一字段的多条规则中后执行的覆盖先执行的, 所以规范键 (标为优先) 最后执行.
     * 取作 {@code launchConfig} 与 {@code build} 段的顶层键记录原写法, 保存时保留 {@code launch}, {@code buildInfo} 等别名 (D13, T28).
     */
    @SuppressWarnings("SameParameterValue")
    private static ProjectConfig tryReadCrucialData(String text, String jsonFilePath, boolean detectConflicts) {
        ProjectConfig projectConfig = new ProjectConfig();
        LaunchConfig launchConfig = new LaunchConfig();
        BuildInfo buildInfo = new BuildInfo();

        ProjectConfigFallbackScanner scanner = new ProjectConfigFallbackScanner(text);
        KeyFilter topLevelOnly = key -> key.label == ProjectConfigFallbackScanner.TOP_LEVEL;
        KeyFilter buildSectionOnly = key -> key.label == ProjectConfigFallbackScanner.BUILD_SECTION;
        KeyFilter featureAtTopLevel = key -> !"feature".equals(key.sanitizedName) || topLevelOnly.accepts(key);
        KeyFilter signatureAtTopLevel = key -> !"signature".equals(key.sanitizedName) || topLevelOnly.accepts(key);

        setFieldIfFound(scanner, names("projectName"), "name", projectConfig::setName, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("name"), "name", projectConfig::setName, projectConfig, detectConflicts); /* 优先. */
        setFieldIfFound(scanner, names("version"), topLevelOnly, "versionName", projectConfig::setVersionName, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("versionName"), "versionName", projectConfig::setVersionName, projectConfig, detectConflicts); /* 优先. */
        setFieldForDoubleIfFound(scanner, names("versionCode"), "versionCode", versionCode -> projectConfig.setVersionCode((int) versionCode), projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("package"), topLevelOnly, "packageName", projectConfig::setPackageName, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("packageName"), "packageName", projectConfig::setPackageName, projectConfig, detectConflicts); /* 优先. */
        setFieldIfFound(scanner, names("mainName", "mainScript", "mainScriptName", "mainScriptFile", "mainScriptFileName", "mainFile", "mainFileName"),
                "main", projectConfig::setMainScriptFileName, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("main"), "main", projectConfig::setMainScriptFileName, projectConfig, detectConflicts); /* 优先. */
        setFieldIfFound(scanner, names("type"), "type", projectConfig::setProjectType, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("projectType"), "type", projectConfig::setProjectType, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("iconPath"), "icon", projectConfig::setIconPath, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("icon"), "icon", projectConfig::setIconPath, projectConfig, detectConflicts); /* 优先. */

        setListIfFound(scanner, listNames("asset"), "assets", projectConfig::setAssets, projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("abi"), "abis", projectConfig::setAbis, projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("lib"), "libs", projectConfig::setLibs, projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("feature"), featureAtTopLevel, "useFeatures", projectConfig::setFeatures, projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("useFeature"), "useFeatures", projectConfig::setFeatures, projectConfig, detectConflicts); /* 优先. */

        setListIfFound(scanner, listNames("permission"), "permissions", projectConfig::setPermissions, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("signatureSchemes", "signature"), signatureAtTopLevel, "signatureScheme", projectConfig::setSignatureScheme, projectConfig, detectConflicts);
        setFieldIfFound(scanner, names("signatureScheme"), "signatureScheme", projectConfig::setSignatureScheme, projectConfig, detectConflicts); /* 优先. */

        setListIfFound(scanner, listNames("ignoredDir"), "excludeDirs", ignoredDirs -> ignoredDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("ignore"), topLevelOnly, "excludeDirs", ignoredDirs -> ignoredDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("excludeDir"), "excludeDirs", excludeDirs -> excludeDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);
        setListIfFound(scanner, listNames("excludedDir"), "excludeDirs", excludedDirs -> excludedDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);

        setFieldForDoubleIfFound(scanner, names("buildTime"), "time", buildTime -> buildInfo.setBuildTime((long) buildTime), buildInfo, detectConflicts);
        setFieldForDoubleIfFound(scanner, names("buildNumber"), "number", buildNumber -> buildInfo.setBuildNumber((long) buildNumber), buildInfo, detectConflicts);
        setFieldIfFound(scanner, names("buildId"), "id", buildInfo::setBuildId, buildInfo, detectConflicts);
        setFieldForDoubleIfFound(scanner, names("time"), buildSectionOnly, "time", buildTime -> buildInfo.setBuildTime((long) buildTime), buildInfo, detectConflicts); /* 优先. */
        setFieldForDoubleIfFound(scanner, names("number"), buildSectionOnly, "number", buildNumber -> buildInfo.setBuildNumber((long) buildNumber), buildInfo, detectConflicts); /* 优先. */
        setFieldIfFound(scanner, names("id"), buildSectionOnly, "id", buildInfo::setBuildId, buildInfo, detectConflicts); /* 优先. */

        setFieldForBooleanIfFound(scanner, names("hideLogs"), "logsVisible", true, value -> launchConfig.setLogsVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("showLogs"), "logsVisible", launchConfig::setLogsVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("displayLogs"), "logsVisible", launchConfig::setLogsVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("logsVisible"), "logsVisible", launchConfig::setLogsVisible, launchConfig, detectConflicts); /* 优先. */

        setFieldForBooleanIfFound(scanner, names("hideSplash"), "splashVisible", true, value -> launchConfig.setSplashVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("showSplash"), "splashVisible", launchConfig::setSplashVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("displaySplash"), "splashVisible", launchConfig::setSplashVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("splashVisible"), "splashVisible", launchConfig::setSplashVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfFound(scanner, names("hideLauncher"), "launcherVisible", true, value -> launchConfig.setLauncherVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("showLauncher"), "launcherVisible", launchConfig::setLauncherVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("displayLauncher"), "launcherVisible", launchConfig::setLauncherVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("launcherVisible"), "launcherVisible", launchConfig::setLauncherVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfFound(scanner, names("hideLogShortcut"), "logShortcutVisible", true, value -> launchConfig.setLogShortcutVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("showLogShortcut"), "logShortcutVisible", launchConfig::setLogShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("displayLogShortcut"), "logShortcutVisible", launchConfig::setLogShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("logShortcutVisible"), "logShortcutVisible", launchConfig::setLogShortcutVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfFound(scanner, names("hideSettingsShortcut"), "settingsShortcutVisible", true, value -> launchConfig.setSettingsShortcutVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("showSettingsShortcut"), "settingsShortcutVisible", launchConfig::setSettingsShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("displaySettingsShortcut"), "settingsShortcutVisible", launchConfig::setSettingsShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("settingsShortcutVisible"), "settingsShortcutVisible", launchConfig::setSettingsShortcutVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfFound(scanner, names("autoRunOnBoot"), "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("bootRun"), "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("bootAutoStart"), "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("autoStartOnBoot"), "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfFound(scanner, names("runOnBoot"), "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfFound(scanner, names("requiresSharedStorage"), "requiresSharedStorage", launchConfig::setRequiresSharedStorage, launchConfig, detectConflicts);
        setFieldIfFound(scanner, names("splashText"), "slug", launchConfig::setSlug, launchConfig, detectConflicts);
        setFieldIfFound(scanner, names("slugText"), "slug", launchConfig::setSlug, launchConfig, detectConflicts);
        setFieldIfFound(scanner, names("slug"), "slug", launchConfig::setSlug, launchConfig, detectConflicts); /* 优先. */

        if (projectConfig.getName() == null || projectConfig.getName().isBlank()) {
            if (jsonFilePath.endsWith(CONFIG_FILE_NAME)) {
                File parentFile = new File(jsonFilePath).getParentFile();
                if (parentFile != null) {
                    projectConfig.setName(parentFile.getName());
                }
            }
        }

        // Keep the section keys as written, as the Gson path does (D13, T28); toJson skips a key equal to its canonical one.
        // zh-CN: 与 Gson 路径一样保留段名的原写法 (D13, T28); 与规范名相同的键由 toJson 跳过.
        String launchSectionKey = scanner.launchSectionKey();
        if (launchSectionKey != null) {
            projectConfig.recordOriginalJsonKey("launchConfig", launchSectionKey);
        }
        String buildSectionKey = scanner.buildSectionKey();
        if (buildSectionKey != null) {
            projectConfig.recordOriginalJsonKey("build", buildSectionKey);
        }
        projectConfig.setBuildInfo(buildInfo);
        projectConfig.setLaunchConfig(launchConfig);

        return projectConfig;
    }

    /**
     * The given key names sanitized as Gson compares them (D18, T75).
     * zh-CN: 按 Gson 的比较方式清洗后的给定键名 (D18, T75).
     */
    private static Set<String> names(String... names) {
        Set<String> sanitized = new HashSet<>();
        for (String name : names) {
            sanitized.add(ProjectConfigFallbackScanner.sanitize(name));
        }
        return sanitized;
    }

    /**
     * The names of a list key: the singular, the plural with an s and the singular followed by list, sanitized (D18, T75).
     * zh-CN: 列表键的名称: 单数, 加 s 的复数与单数加 list, 均已清洗 (D18, T75).
     */
    private static Set<String> listNames(String singular) {
        return names(singular, singular + "s", singular + "List");
    }

    /**
     * Decides whether a key counts for a rule of the fallback parser, by its label and sanitized name.
     * zh-CN: 按键的标签与清洗后的名称, 决定该键是否计入兜底解析的一条规则.
     */
    @FunctionalInterface
    private interface KeyFilter {
        boolean accepts(ProjectConfigFallbackScanner.Key key);
    }

    /**
     * Reads the value at [from] in [text] and passes it to [sink], returning the index after the value, or -1 if there is none.
     * zh-CN: 读取 [text] 中位于 [from] 的值并交给 [sink], 返回值之后的下标, 没有值时返回 -1.
     */
    @FunctionalInterface
    private interface ValueReader<T> {
        int read(String text, int from, java.util.function.Consumer<T> sink);
    }

    private static final class Found<T> {
        final ProjectConfigFallbackScanner.Key key;
        final T value;

        Found(ProjectConfigFallbackScanner.Key key, T value) {
            this.key = key;
            this.value = value;
        }
    }

    /**
     * The last key whose sanitized name is in [names], accepted by [filter] (any such key if [filter] is null) and whose value
     * [reader] reads after the colon and optional whitespace, with that value; null if there is none. A key whose value cannot be read
     * does not count. After a key that counts, keys that start before the end of its value are skipped, as with the former patterns
     * that also matched the value.
     * zh-CN: 清洗后的名称在 [names] 中, 被 [filter] 接受 ([filter] 为 null 时接受任何这样的键), 且 [reader] 能在冒号与可选空白之后
     * 读出其值的最后一个键, 连同该值; 没有时为 null. 读不出值的键不计入. 计入一个键之后, 起点在其值末尾之前的键被跳过,
     * 与此前连同值一起匹配的模式相同.
     *
     * @throws IllegalArgumentException if [detectConflicts] is true and more than one key counts.
     * zh-CN: [detectConflicts] 为 true 且计入的键多于一个时抛出.
     */
    @Nullable
    private static <T> Found<T> findLast(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            @Nullable KeyFilter filter,
            ValueReader<T> reader,
            String canonicalKey,
            boolean detectConflicts
    ) {
        String s = scanner.strippedText();
        List<Object> holder = new ArrayList<>(1);
        ProjectConfigFallbackScanner.Key lastKey = null;
        Object lastValue = null;
        int matches = 0;
        int from = 0;
        for (ProjectConfigFallbackScanner.Key key : scanner.keys()) {
            if (key.start < from || !names.contains(key.sanitizedName) || filter != null && !filter.accepts(key)) continue;
            holder.clear();
            int end = reader.read(s, ProjectConfigFallbackScanner.skipWhitespace(s, key.colon + 1), holder::add);
            if (end < 0 || holder.isEmpty()) continue;
            matches++;
            lastKey = key;
            lastValue = holder.get(0);
            from = end;
        }
        if (matches == 0) return null;
        if (detectConflicts && matches > 1) {
            throw new IllegalArgumentException("Conflicting keys for \"" + canonicalKey + "\" in fallback parsing");
        }
        @SuppressWarnings("unchecked")
        T value = (T) lastValue;
        return new Found<>(Objects.requireNonNull(lastKey), value);
    }

    private static void setFieldIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            String canonicalKey,
            java.util.function.Consumer<String> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setFieldIfFound(scanner, names, null, canonicalKey, setter, recorder, detectConflicts);
    }

    private static void setFieldIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            @Nullable KeyFilter filter,
            String canonicalKey,
            java.util.function.Consumer<String> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        Found<String> found = findLast(scanner, names, filter, ProjectConfigFallbackScanner::readStringValue, canonicalKey, detectConflicts);
        if (found == null) return;
        recorder.recordOriginalJsonKey(canonicalKey, found.key.name);
        setter.accept(found.value);
    }

    private static void setFieldForDoubleIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            String canonicalKey,
            java.util.function.DoubleConsumer setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setFieldForDoubleIfFound(scanner, names, null, canonicalKey, setter, recorder, detectConflicts);
    }

    private static void setFieldForDoubleIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            @Nullable KeyFilter filter,
            String canonicalKey,
            java.util.function.DoubleConsumer setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        Found<String> found = findLast(scanner, names, filter, ProjectConfigFallbackScanner::readNumberValue, canonicalKey, detectConflicts);
        if (found == null) return;
        recorder.recordOriginalJsonKey(canonicalKey, found.key.name);
        setter.accept(Double.parseDouble(found.value));
    }

    private static void setFieldForBooleanIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            String canonicalKey,
            java.util.function.Consumer<Boolean> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setFieldForBooleanIfFound(scanner, names, canonicalKey, false, setter, recorder, detectConflicts);
    }

    /**
     * @param isReversed whether the keys in [names] are a reversed alias (e.g. hideLogs for logsVisible); the [setter]
     *                   still negates the value itself, the flag only lets the recorder negate it again when writing back (issue #596).
     *                   zh-CN: [names] 中的键是否为反向别名 (例如 logsVisible 的 hideLogs); 取反仍由 [setter] 完成,
     *                   该标记只让记录者在写回时再取反一次 (issue #596).
     */
    private static void setFieldForBooleanIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            String canonicalKey,
            boolean isReversed,
            java.util.function.Consumer<Boolean> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        Found<Boolean> found = findLast(scanner, names, null, ProjectConfigFallbackScanner::readBooleanValue, canonicalKey, detectConflicts);
        if (found == null) return;
        recorder.recordOriginalJsonKey(canonicalKey, found.key.name, isReversed);
        setter.accept(found.value);
    }

    private static void setListIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            String canonicalKey,
            java.util.function.Consumer<List<String>> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setListIfFound(scanner, names, null, canonicalKey, setter, recorder, detectConflicts);
    }

    private static void setListIfFound(
            ProjectConfigFallbackScanner scanner,
            Set<String> names,
            @Nullable KeyFilter filter,
            String canonicalKey,
            java.util.function.Consumer<List<String>> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        // A key whose value is not a list of strings does not count (see ProjectConfigFallbackScanner.readStringList).
        // zh-CN: 值不是字符串列表的 key 不计入 (见 ProjectConfigFallbackScanner.readStringList).
        ValueReader<List<String>> reader = (text, from, sink) -> {
            List<String> items = new ArrayList<>();
            int end = ProjectConfigFallbackScanner.readStringList(text, from, items);
            if (end >= 0) sink.accept(items);
            return end;
        };
        Found<List<String>> found = findLast(scanner, names, filter, reader, canonicalKey, detectConflicts);
        if (found == null) return;
        recorder.recordOriginalJsonKey(canonicalKey, found.key.name);
        setter.accept(found.value);
    }

    public static boolean isProject(ExplorerPage page) {
        // @Hint by SuperMonster003 on Dec 2, 2024.
        //  ! It is considered a valid project regardless of whether project.json
        //  ! contains the necessary information or can be parsed correctly.
        //  ! zh-CN: 无论 project.json 是否包含必要信息或是否可以正常解析, 都认为是一个有效项目.
        //  !
        //  # return fromProjectDir(page.getPath()) != null;
        return isProject(page.getPath());
    }

    public static boolean isProject(File file) {
        return isProject(file.getPath());
    }

    public static boolean isProject(String path) {
        String pathname = configFileOfDir(path);
        return new File(pathname).exists();
    }

    @Nullable
    public static ProjectConfig fromProjectDir(String path) {
        return fromFilePath(configFileOfDir(path));
    }

    /**
     * Reads a runnable project descriptor while keeping packaging metadata validation separate.
     */
    @Nullable
    public static ProjectConfig fromProjectDirForExecution(String path) {
        String configPath = configFileOfDir(path);
        try {
            return fromJsonForExecution(PFiles.read(configPath));
        } catch (UncheckedIOException e) {
            if (e.getCause() instanceof FileNotFoundException) {
                return null;
            }
            throw e;
        } catch (Exception e) {
            Log.d(TAG, "Failed to read execution json from file: " + configPath
                    + " (" + e.getMessage() + ")");
            return null;
        }
    }

    public static String configFileOfDir(String projectDir) {
        return PFiles.join(projectDir, CONFIG_FILE_NAME);
    }

    public static String normalizeSignatureScheme(String input) {
        Pattern pattern = Pattern.compile("v\\d+", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(input);
        Set<String> matches = new HashSet<>();
        while (matcher.find()) {
            matches.add(matcher.group().toUpperCase(Locale.ROOT));
        }
        if (matches.isEmpty()) {
            return input.trim();
        }
        return matches.stream().sorted().collect(Collectors.joining(" + "));
    }

    public BuildInfo getBuildInfo() {
        return mBuildInfo;
    }

    public ProjectConfig setBuildInfo(BuildInfo buildInfo) {
        mBuildInfo = buildInfo;
        return this;
    }

    public String getName() {
        return mName;
    }

    public ProjectConfig setName(String name) {
        mName = name;
        return this;
    }

    public String getVersionName() {
        return mVersionName;
    }

    public ProjectConfig setVersionName(String versionName) {
        mVersionName = versionName;
        return this;
    }

    public int getVersionCode() {
        return mVersionCode;
    }

    public ProjectConfig setVersionCode(int versionCode) {
        mVersionCode = versionCode;
        return this;
    }

    public String getPackageName() {
        return mPackageName;
    }

    public ProjectConfig setPackageName(String packageName) {
        mPackageName = packageName;
        return this;
    }

    /**
     * @deprecated This method is deprecated. Use {@link #getMainScriptFileName()} instead.
     */
    @Deprecated
    public String getMainScriptFile() {
        return getMainScriptFileName();
    }

    @NonNull
    public String getMainScriptFileName() {
        return mMainScriptFileName;
    }

    @Nullable
    public AgentManifest getAgent() {
        return mAgent;
    }

    public ProjectConfig setAgent(@Nullable AgentManifest agent) {
        mAgent = agent;
        return this;
    }

    public ProjectConfig setMainScriptFileName(String mainScriptFileName) {
        mMainScriptFileName = mainScriptFileName;
        return this;
    }

    @Nullable
    public String getProjectType() {
        return mProjectType;
    }

    public ProjectConfig setProjectType(@Nullable String projectType) {
        mProjectType = projectType;
        return this;
    }

    public List<String> getAssets() {
        if (mAssets == null) {
            mAssets = Collections.emptyList();
        }
        return mAssets;
    }

    public void setAssets(List<String> assets) {
        mAssets = assets;
    }

    public boolean addAsset(String assetRelativePath) {
        if (mAssets == null) {
            mAssets = new ArrayList<>();
        }
        for (String asset : mAssets) {
            if (new File(asset).equals(new File(assetRelativePath))) {
                return false;
            }
        }
        mAssets.add(assetRelativePath);
        return true;
    }

    public LaunchConfig getLaunchConfig() {
        return mLaunchConfig;
    }

    public void setLaunchConfig(@NonNull LaunchConfig launchConfig) {
        mLaunchConfig = launchConfig;
    }

    @Override
    public void recordOriginalJsonKey(@NonNull String canonicalKey, @NonNull String originalKey) {
        // Always overwrite to keep the "last key wins" behavior.
        // zh-CN: 始终覆盖, 以保持 "最后一个 key 生效" 的行为.
        mOriginalJsonKeys.put(canonicalKey, originalKey);
    }

    public String toJson(boolean detectConflicts) {
        // Serialize first using canonical keys, then rename keys to preserve the original ones.
        // zh-CN: 先按 canonical key 序列化, 再重命名 key 以保留原始 key.
        JsonElement tree = sGson.toJsonTree(this);
        if (!tree.isJsonObject()) {
            return sGson.toJson(this);
        }

        JsonObject obj = tree.getAsJsonObject();

        // Rename canonical keys to original keys if needed.
        // zh-CN: 如有需要, 将 canonical key 重命名为原始 key.
        for (Map.Entry<String, String> entry : mOriginalJsonKeys.entrySet()) {
            String canonicalKey = entry.getKey();
            String originalKey = entry.getValue();

            if (canonicalKey == null || originalKey == null) {
                continue;
            }
            if (canonicalKey.equals(originalKey)) {
                continue;
            }
            if (!obj.has(canonicalKey)) {
                continue;
            }

            if (obj.has(originalKey)) {
                // Detect or resolve conflicts depending on the flag.
                // zh-CN: 根据开关选择检测或静默解决冲突.
                if (detectConflicts) {
                    throw new IllegalStateException("Conflicting keys when serializing: \"" + canonicalKey + "\" and \"" + originalKey + "\"");
                }
                // Keep the existing original key and drop canonical key silently.
                // zh-CN: 静默保留原始 key, 丢弃 canonical key.
                obj.remove(canonicalKey);
                continue;
            }

            JsonElement value = obj.remove(canonicalKey);
            obj.add(originalKey, value);
        }

        applyNestedOriginalKeys(obj, detectConflicts);

        return sGson.toJson(obj);
    }

    private void applyNestedOriginalKeys(@NonNull JsonObject root, boolean detectConflicts) {
        applyNestedOriginalKeysForLaunchConfig(root, detectConflicts);
        applyNestedOriginalKeysForBuildInfo(root, detectConflicts);
    }

    private void applyNestedOriginalKeysForLaunchConfig(@NonNull JsonObject root, boolean detectConflicts) {
        if (mLaunchConfig == null) {
            return;
        }
        String key = resolveTopLevelJsonKey("launchConfig");
        JsonElement launchElement = root.get(key);
        if (launchElement == null || !launchElement.isJsonObject()) {
            return;
        }
        mLaunchConfig.applyOriginalJsonKeys(launchElement.getAsJsonObject(), detectConflicts);
    }

    private void applyNestedOriginalKeysForBuildInfo(@NonNull JsonObject root, boolean detectConflicts) {
        if (mBuildInfo == null) {
            return;
        }
        String key = resolveTopLevelJsonKey("build");
        JsonElement buildElement = root.get(key);
        if (buildElement == null || !buildElement.isJsonObject()) {
            return;
        }
        mBuildInfo.applyOriginalJsonKeys(buildElement.getAsJsonObject(), detectConflicts);
    }

    @NonNull
    private String resolveTopLevelJsonKey(@NonNull String canonicalKey) {
        String original = mOriginalJsonKeys.get(canonicalKey);
        return original == null || original.isBlank() ? canonicalKey : original;
    }

    /**
     * The keys of this config that {@link #toJson(boolean)} writes differently from their canonical keys, because they were read
     * from an alias or another spelling (D3 / D13): top-level keys first (section names included), then the keys of the
     * {@code launchConfig} and {@code build} sections, each in the order they were read. Empty when the config writes canonical keys only.
     * <p>
     * zh-CN: 本配置中 {@link #toJson(boolean)} 写法与规范键不同的键, 因为读取时用的是别名或其他写法 (D3 / D13):
     * 先列顶层键 (含段名), 再列 {@code launchConfig} 与 {@code build} 段内的键, 各按读取顺序. 只写规范键时为空.
     */
    @NonNull
    public List<KeyAlias> getAliasKeys() {
        List<KeyAlias> aliases = new ArrayList<>();
        JsonElement canonicalTree = sGson.toJsonTree(this);
        JsonElement savedTree = JsonParser.parseString(toJson(false));
        if (!canonicalTree.isJsonObject() || !savedTree.isJsonObject()) {
            return aliases;
        }
        JsonObject canonical = canonicalTree.getAsJsonObject();
        JsonObject saved = savedTree.getAsJsonObject();
        for (Map.Entry<String, String> entry : mOriginalJsonKeys.entrySet()) {
            String canonicalKey = entry.getKey();
            String originalKey = entry.getValue();
            if (canonicalKey == null || originalKey == null || canonicalKey.equals(originalKey) || !canonical.has(canonicalKey)) {
                continue;
            }
            boolean isSection = canonicalKey.equals("launchConfig") || canonicalKey.equals("build");
            aliases.add(new KeyAlias(null, originalKey, canonicalKey,
                    isSection ? null : saved.get(originalKey),
                    isSection ? null : canonical.get(canonicalKey)));
        }
        if (mLaunchConfig != null) {
            addSectionAliasKeys(aliases, "launchConfig", mLaunchConfig.aliasedJsonKeys(), canonical, saved);
        }
        if (mBuildInfo != null) {
            addSectionAliasKeys(aliases, "build", mBuildInfo.getAliasedJsonKeys(), canonical, saved);
        }
        return aliases;
    }

    private void addSectionAliasKeys(@NonNull List<KeyAlias> aliases, @NonNull String section, @NonNull Map<String, String> aliasedKeys,
                                     @NonNull JsonObject canonical, @NonNull JsonObject saved) {
        JsonElement canonicalSection = canonical.get(section);
        JsonElement savedSection = saved.get(resolveTopLevelJsonKey(section));
        if (canonicalSection == null || !canonicalSection.isJsonObject()) {
            return;
        }
        JsonObject canonicalObject = canonicalSection.getAsJsonObject();
        JsonObject savedObject = savedSection != null && savedSection.isJsonObject() ? savedSection.getAsJsonObject() : null;
        for (Map.Entry<String, String> entry : aliasedKeys.entrySet()) {
            String canonicalKey = entry.getKey();
            String originalKey = entry.getValue();
            if (!canonicalObject.has(canonicalKey)) {
                continue;
            }
            aliases.add(new KeyAlias(section, originalKey, canonicalKey,
                    savedObject == null ? null : savedObject.get(originalKey),
                    canonicalObject.get(canonicalKey)));
        }
    }

    /**
     * Switches this config to canonical keys: forgets the keys recorded on reading (top level, {@code launchConfig} and {@code build}),
     * so that {@link #toJson(boolean)} writes every key as its canonical key from now on, the value of a reversed alias such as
     * {@code hideLogs} negated, and a section alias such as {@code launch} as the canonical section name (D16). The values in memory do not change.
     * <p>
     * zh-CN: 改用规范键名: 清除读取时记录的键名 (顶层, {@code launchConfig} 与 {@code build}), 此后 {@link #toJson(boolean)}
     * 把每个键写为规范键, {@code hideLogs} 等反向别名的值取反, {@code launch} 等段名别名写为规范段名 (D16). 内存中的取值不变.
     */
    public void useCanonicalKeys() {
        mOriginalJsonKeys.clear();
        if (mLaunchConfig != null) {
            mLaunchConfig.forgetOriginalJsonKeys();
        }
        if (mBuildInfo != null) {
            mBuildInfo.forgetOriginalJsonKeys();
        }
    }

    /**
     * A key that {@link ProjectConfig#toJson(boolean)} writes differently from its canonical key ({@link ProjectConfig#getAliasKeys()}, D16).
     * {@code section} is {@code null} for a top-level key, otherwise the canonical name of its section ({@code launchConfig} or {@code build}).
     * {@code originalValue} and {@code canonicalValue} are the values written under the original key and under the canonical key
     * (both {@code null} for a section name); they differ for a reversed alias holding a boolean.
     * <p>
     * zh-CN: {@link ProjectConfig#toJson(boolean)} 写法与规范键不同的一个键 ({@link ProjectConfig#getAliasKeys()}, D16).
     * 顶层键的 {@code section} 为 {@code null}, 否则为所在段的规范名 ({@code launchConfig} 或 {@code build}).
     * {@code originalValue} 与 {@code canonicalValue} 是写在原键与规范键下的值 (段名两者都为 {@code null}); 布尔值的反向别名两者不同.
     */
    public static final class KeyAlias {

        @Nullable
        public final String section;
        @NonNull
        public final String originalKey;
        @NonNull
        public final String canonicalKey;
        @Nullable
        public final JsonElement originalValue;
        @Nullable
        public final JsonElement canonicalValue;

        KeyAlias(@Nullable String section, @NonNull String originalKey, @NonNull String canonicalKey,
                 @Nullable JsonElement originalValue, @Nullable JsonElement canonicalValue) {
            this.section = section;
            this.originalKey = originalKey;
            this.canonicalKey = canonicalKey;
            this.originalValue = originalValue;
            this.canonicalValue = canonicalValue;
        }

        /**
         * Whether the value changes with the key, as for a reversed alias (e.g. {@code "hideLogs": true} -> {@code "logsVisible": false}).
         * zh-CN: 值是否随键名改变, 例如反向别名 ({@code "hideLogs": true} -> {@code "logsVisible": false}).
         */
        public boolean isValueChanged() {
            return originalValue != null && canonicalValue != null && !originalValue.equals(canonicalValue);
        }

        @NonNull
        @Override
        public String toString() {
            String prefix = section == null ? "" : section + ".";
            String values = isValueChanged() ? " (" + originalValue + " -> " + canonicalValue + ")" : "";
            return prefix + originalKey + " -> " + prefix + canonicalKey + values;
        }
    }

    public String getIconPath() {
        return mIconPath;
    }

    public ProjectConfig setIconPath(String iconPath) {
        mIconPath = iconPath;
        mIconBitmapGetter = () -> BitmapFactory.decodeFile(iconPath);
        return this;
    }

    public Callable<Bitmap> getIconBitmapGetter() {
        return mIconBitmapGetter;
    }

    public ProjectConfig setIconGetter(@Nullable Callable<Bitmap> getter) {
        mIconBitmapGetter = getter;
        return this;
    }

    public List<String> getAbis() {
        if (mAbis == null) {
            setAbis(Collections.emptyList());
        }
        return mAbis;
    }

    public ProjectConfig setAbis(@Nullable List<String> abis) {
        mAbis = abis;
        return this;
    }

    public List<String> getLibs() {
        if (mLibs == null) {
            setLibs(Collections.emptyList());
        }
        return mLibs;
    }

    public ProjectConfig setLibs(@Nullable List<String> libs) {
        mLibs = libs;
        return this;
    }

    public String getBuildDir() {
        return "build";
    }

    @NonNull
    public List<String> getFeatures() {
        return mFeatures;
    }

    public void setFeatures(@NonNull List<String> features) {
        mFeatures = features;
    }

    public boolean isAccessibilityServiceDeclared() {
        return !Boolean.FALSE.equals(mAccessibilityService);
    }

    /** Stores null for true, so that a project keeping the default writes no field. zh-CN: true 存为 null, 使默认值不写入字段. */
    public ProjectConfig setAccessibilityServiceDeclared(boolean declared) {
        mAccessibilityService = declared ? null : Boolean.FALSE;
        return this;
    }

    public boolean isNotificationListenerServiceDeclared() {
        return !Boolean.FALSE.equals(mNotificationListenerService);
    }

    /** Stores null for true, as {@link #setAccessibilityServiceDeclared(boolean)}. zh-CN: true 存为 null, 同上. */
    public ProjectConfig setNotificationListenerServiceDeclared(boolean declared) {
        mNotificationListenerService = declared ? null : Boolean.FALSE;
        return this;
    }

    /** The retained languages; empty keeps every language. zh-CN: 保留的语言; 空列表为全部保留. */
    @NonNull
    public List<String> getLocales() {
        return mLocales == null ? Collections.emptyList() : mLocales;
    }

    /** Stores null for null or empty, so that "every language" writes no field. zh-CN: null 或空列表存为 null, 使 "全部语言" 不写入字段. */
    public ProjectConfig setLocales(@Nullable List<String> locales) {
        mLocales = locales == null || locales.isEmpty() ? null : new ArrayList<>(locales);
        return this;
    }

    public List<File> getExcludedDirs() {
        return mExcludedDirs.stream().map(dir -> {
            if (dir.endsWith("/")) {
                dir = dir.substring(0, dir.length() - 1);
            }
            if (mSourcePath == null) {
                throw new IllegalStateException("Source path is not set");
            }
            if (dir.startsWith(mSourcePath)) {
                return new File(dir);
            }
            return new File(mSourcePath, dir);
        }).distinct().collect(Collectors.toList());
    }

    public ProjectConfig excludeDir(String dirToExclude) {
        if (!mExcludedDirs.contains(dirToExclude)) {
            mExcludedDirs.add(dirToExclude);
        }
        return this;
    }

    /**
     * The excluded directories as written in project.json (the project edit page shows and edits them).
     * zh-CN: project.json 中写的排除目录 (项目编辑页显示与编辑它们).
     */
    @NonNull
    public List<String> getExcludedDirNames() {
        return Collections.unmodifiableList(mExcludedDirs);
    }

    /**
     * Replaces the excluded directories, without duplicates. zh-CN: 替换排除目录 (不含重复项).
     */
    public ProjectConfig setExcludedDirs(@Nullable List<String> dirs) {
        mExcludedDirs.clear();
        if (dirs != null) {
            dirs.forEach(this::excludeDir);
        }
        return this;
    }

    @Nullable
    public String getSourcePath() {
        return mSourcePath;
    }

    public ProjectConfig setSourcePath(@Nullable String sourcePath) {
        mSourcePath = sourcePath;
        return this;
    }

    public List<String> getPermissions() {
        return Objects.requireNonNullElse(mPermissions, DEFAULT_PERMISSIONS);
    }

    public ProjectConfig setPermissions(List<String> permissions) {
        mPermissions = permissions;
        return this;
    }

    @Nullable
    public NodeConfig getNodeConfig() {
        return mNodeConfig;
    }

    public ProjectConfig setNodeConfig(@Nullable NodeConfig nodeConfig) {
        mNodeConfig = nodeConfig;
        return this;
    }

    @Nullable
    public BunConfig getBunConfig() { return mBunConfig; }

    public ProjectConfig setBunConfig(@Nullable BunConfig bunConfig) {
        mBunConfig = bunConfig;
        return this;
    }

    public String getSignatureScheme() {
        return mSignatureScheme;
    }

    public ProjectConfig setSignatureScheme(String signatureScheme) {
        mSignatureScheme = normalizeSignatureScheme(signatureScheme);
        return this;
    }

    @Nullable
    public KeyStore getKeyStore() {
        return mKeyStore;
    }

    public ProjectConfig setKeyStore(@Nullable KeyStore keyStore) {
        mKeyStore = keyStore;
        return this;
    }

    public static class BunConfig {
        @Nullable
        @SerializedName("timeoutMs")
        private Long mTimeoutMs;

        @Nullable
        public Long getTimeoutMs() { return mTimeoutMs; }

        public BunConfig setTimeoutMs(@Nullable Long timeoutMs) {
            mTimeoutMs = timeoutMs;
            return this;
        }

        @SerializedName("hostCapabilities")
        private List<String> mHostCapabilities = new ArrayList<>();

        public List<String> getHostCapabilities() {
            return mHostCapabilities == null ? Collections.emptyList() : mHostCapabilities;
        }

        public BunConfig setHostCapabilities(List<String> capabilities) {
            mHostCapabilities = capabilities;
            return this;
        }
    }

    public static class NodeConfig {

        @Nullable
        @SerializedName("backend")
        private String mBackend;

        @Nullable
        @SerializedName("timeoutMs")
        private Long mTimeoutMs;

        @Nullable
        @SerializedName("executionMode")
        private String mExecutionMode;

        @Nullable
        @SerializedName("entryDirective")
        private String mEntryDirective;

        @Nullable
        @SerializedName("permissions")
        private List<String> mPermissions;

        @Nullable
        public String getBackend() {
            return mBackend;
        }

        public NodeConfig setBackend(@Nullable String backend) {
            mBackend = backend;
            return this;
        }

        @Nullable
        public Long getTimeoutMs() {
            return mTimeoutMs;
        }

        public NodeConfig setTimeoutMs(@Nullable Long timeoutMs) {
            mTimeoutMs = timeoutMs;
            return this;
        }

        @Nullable
        public String getExecutionMode() {
            return mExecutionMode;
        }

        public NodeConfig setExecutionMode(@Nullable String executionMode) {
            mExecutionMode = executionMode;
            return this;
        }

        @Nullable
        public String getEntryDirective() {
            return mEntryDirective;
        }

        public NodeConfig setEntryDirective(@Nullable String entryDirective) {
            mEntryDirective = entryDirective;
            return this;
        }

        public List<String> getPermissions() {
            return Objects.requireNonNullElse(mPermissions, Collections.emptyList());
        }

        public NodeConfig setPermissions(@Nullable List<String> permissions) {
            mPermissions = permissions;
            return this;
        }
    }

}
