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
import org.intellij.lang.annotations.Language;
import org.jetbrains.annotations.NotNull;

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
     * Regex fallback parser, used only when both Gson and {@code JsonUtils.repairJson} have failed.
     * <p>
     * The patterns run on the text in which the top-level sections {@code node}, {@code bun} and {@code agent} are replaced by spaces (D11).
     * The generic words {@code version}, {@code package}, {@code signature}, {@code ignore} and {@code feature} count only as top-level keys,
     * the canonical keys {@code id}, {@code number} and {@code time} only directly in the {@code build} section (D9 / D10,
     * see {@link ProjectConfigFallbackScanner}). Within one pattern the last match wins; of several patterns for one field
     * the one run later wins, so the canonical key (marked as preferred) runs last.
     * <p>
     * Keys and values may be written with double or single quotes (D15, T27): a key inside a single-quoted string does not count,
     * and a single-quoted key counts only where the scanner found a key. String values are read by their quotes
     * and, like list items, unescaped as Gson does (D14, T25). The top-level keys taken for the {@code launchConfig} and {@code build}
     * sections are recorded as written, so that saving keeps aliases such as {@code launch} or {@code buildInfo} (D13, T28).
     * <p>
     * zh-CN:
     * <p>
     * 正则兜底解析, 只在 Gson 与 {@code JsonUtils.repairJson} 都失败时使用.
     * <p>
     * 各模式在顶层 {@code node}, {@code bun}, {@code agent} 三段被替换为空格后的文本上匹配 (D11).
     * 通用词 {@code version}, {@code package}, {@code signature}, {@code ignore}, {@code feature} 只算顶层键,
     * 规范键 {@code id}, {@code number}, {@code time} 只在直接位于 {@code build} 段内时识别 (D9 / D10, 见 {@link ProjectConfigFallbackScanner}).
     * 同一模式内最后一处匹配有效; 同一字段的多个模式中后执行的覆盖先执行的, 所以规范键 (标为优先) 最后执行.
     * <p>
     * 键与值可以用双引号或单引号书写 (D15, T27): 位于单引号字符串内部的键不计入, 单引号写的键只在扫描器认作键的位置计入.
     * 字符串值按引号读出, 与列表项一样按 Gson 的方式反转义 (D14, T25). 取作 {@code launchConfig} 与 {@code build} 段的顶层键
     * 记录原写法, 保存时保留 {@code launch}, {@code buildInfo} 等别名 (D13, T28).
     */
    @SuppressWarnings("SameParameterValue")
    private static ProjectConfig tryReadCrucialData(String text, String jsonFilePath, boolean detectConflicts) {
        ProjectConfig projectConfig = new ProjectConfig();
        LaunchConfig launchConfig = new LaunchConfig();
        BuildInfo buildInfo = new BuildInfo();

        ProjectConfigFallbackScanner scanner = new ProjectConfigFallbackScanner(text);
        KeyFilter topLevelOnly = (keyStart, key) -> scanner.labelAt(keyStart) == ProjectConfigFallbackScanner.TOP_LEVEL;
        KeyFilter buildSectionOnly = (keyStart, key) -> scanner.labelAt(keyStart) == ProjectConfigFallbackScanner.BUILD_SECTION;
        KeyFilter featureAtTopLevel = (keyStart, key) -> !"feature".equalsIgnoreCase(key) || topLevelOnly.accepts(keyStart, key);
        KeyFilter signatureAtTopLevel = (keyStart, key) -> !"signature".equalsIgnoreCase(key) || topLevelOnly.accepts(keyStart, key);

        Pattern namePattern = Pattern.compile(stringPatternWithKeyCapture("name"), Pattern.CASE_INSENSITIVE);
        Pattern nameAliasPattern = Pattern.compile(stringPatternWithKeyCapture("projectName"), Pattern.CASE_INSENSITIVE);
        Pattern versionNamePattern = Pattern.compile(stringPatternWithKeyCapture("versionName"), Pattern.CASE_INSENSITIVE);
        Pattern versionNameAliasPattern = Pattern.compile(stringPatternWithKeyCapture("version"), Pattern.CASE_INSENSITIVE);
        Pattern versionCodePattern = Pattern.compile(numberPatternWithKeyCapture("versionCode"), Pattern.CASE_INSENSITIVE);
        Pattern packageNamePattern = Pattern.compile(stringPatternWithKeyCapture("packageName"), Pattern.CASE_INSENSITIVE);
        Pattern packageNameAliasPattern = Pattern.compile(stringPatternWithKeyCapture("package"), Pattern.CASE_INSENSITIVE);
        Pattern mainPattern = Pattern.compile(stringPatternWithKeyCapture("main"), Pattern.CASE_INSENSITIVE);
        Pattern mainAliasPattern = Pattern.compile(stringPatternWithKeyCapture(
                "mainName|mainScript|mainScriptName|mainScriptFile|mainScriptFileName|mainFile|mainFileName"), Pattern.CASE_INSENSITIVE);
        Pattern projectTypePattern = Pattern.compile(stringPatternWithKeyCapture("type"), Pattern.CASE_INSENSITIVE);
        Pattern projectTypeAliasPattern = Pattern.compile(stringPatternWithKeyCapture("projectType"), Pattern.CASE_INSENSITIVE);
        Pattern iconPattern = Pattern.compile(stringPatternWithKeyCapture("icon"), Pattern.CASE_INSENSITIVE);
        Pattern iconAliasPattern = Pattern.compile(stringPatternWithKeyCapture("iconPath"), Pattern.CASE_INSENSITIVE);

        Pattern assetsPattern = Pattern.compile(listPatternWithKeyCapture("asset"), Pattern.CASE_INSENSITIVE);
        Pattern abisPattern = Pattern.compile(listPatternWithKeyCapture("abi"), Pattern.CASE_INSENSITIVE);
        Pattern libsPattern = Pattern.compile(listPatternWithKeyCapture("lib"), Pattern.CASE_INSENSITIVE);
        Pattern useFeaturesPattern = Pattern.compile(listPatternWithKeyCapture("useFeature"), Pattern.CASE_INSENSITIVE);
        Pattern useFeaturesAliasPattern = Pattern.compile(listPatternWithKeyCapture("feature"), Pattern.CASE_INSENSITIVE);

        Pattern permissionsPattern = Pattern.compile(listPatternWithKeyCapture("permission"), Pattern.CASE_INSENSITIVE);
        Pattern signatureSchemePattern = Pattern.compile(stringPatternWithKeyCapture("signatureScheme"), Pattern.CASE_INSENSITIVE);
        Pattern signatureSchemeAliasPattern = Pattern.compile(stringPatternWithKeyCapture("signatureSchemes|signature"), Pattern.CASE_INSENSITIVE);

        Pattern ignoredDirsPattern = Pattern.compile(listPatternWithKeyCapture("ignoredDir"), Pattern.CASE_INSENSITIVE);
        Pattern ignorePattern = Pattern.compile(listPatternWithKeyCapture("ignore"), Pattern.CASE_INSENSITIVE);
        Pattern excludeDirsPattern = Pattern.compile(listPatternWithKeyCapture("excludeDir"), Pattern.CASE_INSENSITIVE);
        Pattern excludedDirsPattern = Pattern.compile(listPatternWithKeyCapture("excludedDir"), Pattern.CASE_INSENSITIVE);

        Pattern buildTimePattern = Pattern.compile(numberPatternWithKeyCapture("buildTime"), Pattern.CASE_INSENSITIVE);
        Pattern buildNumberPattern = Pattern.compile(numberPatternWithKeyCapture("buildNumber"), Pattern.CASE_INSENSITIVE);
        Pattern buildIdPattern = Pattern.compile(stringPatternWithKeyCapture("buildId"), Pattern.CASE_INSENSITIVE);
        Pattern buildTimeKeyPattern = Pattern.compile(numberPatternWithKeyCapture("time"), Pattern.CASE_INSENSITIVE);
        Pattern buildNumberKeyPattern = Pattern.compile(numberPatternWithKeyCapture("number"), Pattern.CASE_INSENSITIVE);
        Pattern buildIdKeyPattern = Pattern.compile(stringPatternWithKeyCapture("id"), Pattern.CASE_INSENSITIVE);

        Pattern launchConfigHideLogsPattern = Pattern.compile(booleanPatternWithKeyCapture("hideLogs"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigShowLogsPattern = Pattern.compile(booleanPatternWithKeyCapture("showLogs"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigDisplayLogsPattern = Pattern.compile(booleanPatternWithKeyCapture("displayLogs"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigLogsVisiblePattern = Pattern.compile(booleanPatternWithKeyCapture("logsVisible"), Pattern.CASE_INSENSITIVE);

        Pattern launchConfigHideSplashPattern = Pattern.compile(booleanPatternWithKeyCapture("hideSplash"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigShowSplashPattern = Pattern.compile(booleanPatternWithKeyCapture("showSplash"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigDisplaySplashPattern = Pattern.compile(booleanPatternWithKeyCapture("displaySplash"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigSplashVisiblePattern = Pattern.compile(booleanPatternWithKeyCapture("splashVisible"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigHideLauncherPattern = Pattern.compile(booleanPatternWithKeyCapture("hideLauncher"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigShowLauncherPattern = Pattern.compile(booleanPatternWithKeyCapture("showLauncher"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigDisplayLauncherPattern = Pattern.compile(booleanPatternWithKeyCapture("displayLauncher"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigLauncherVisiblePattern = Pattern.compile(booleanPatternWithKeyCapture("launcherVisible"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigHideLogShortcutPattern = Pattern.compile(booleanPatternWithKeyCapture("hideLogShortcut"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigShowLogShortcutPattern = Pattern.compile(booleanPatternWithKeyCapture("showLogShortcut"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigDisplayLogShortcutPattern = Pattern.compile(booleanPatternWithKeyCapture("displayLogShortcut"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigLogShortcutVisiblePattern = Pattern.compile(booleanPatternWithKeyCapture("logShortcutVisible"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigHideSettingsShortcutPattern = Pattern.compile(booleanPatternWithKeyCapture("hideSettingsShortcut"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigShowSettingsShortcutPattern = Pattern.compile(booleanPatternWithKeyCapture("showSettingsShortcut"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigDisplaySettingsShortcutPattern = Pattern.compile(booleanPatternWithKeyCapture("displaySettingsShortcut"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigSettingsShortcutVisiblePattern = Pattern.compile(booleanPatternWithKeyCapture("settingsShortcutVisible"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigAutoRunOnBootPattern = Pattern.compile(booleanPatternWithKeyCapture("autoRunOnBoot"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigBootRunPattern = Pattern.compile(booleanPatternWithKeyCapture("bootRun"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigBootAutoStartPattern = Pattern.compile(booleanPatternWithKeyCapture("bootAutoStart"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigAutoStartOnBootPattern = Pattern.compile(booleanPatternWithKeyCapture("autoStartOnBoot"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigRunOnBootPattern = Pattern.compile(booleanPatternWithKeyCapture("runOnBoot"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigRequiresSharedStoragePattern = Pattern.compile(booleanPatternWithKeyCapture("requiresSharedStorage"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigSplashTextPattern = Pattern.compile(stringPatternWithKeyCapture("splashText"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigSlugTextPattern = Pattern.compile(stringPatternWithKeyCapture("slugText"), Pattern.CASE_INSENSITIVE);
        Pattern launchConfigSlugPattern = Pattern.compile(stringPatternWithKeyCapture("slug"), Pattern.CASE_INSENSITIVE);

        setFieldIfMatchesWithKey(nameAliasPattern, scanner, null, "name", projectConfig::setName, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(namePattern, scanner, "name", projectConfig::setName, projectConfig, detectConflicts); /* 优先. */
        setFieldIfMatchesWithKey(versionNameAliasPattern, scanner, topLevelOnly, "versionName", projectConfig::setVersionName, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(versionNamePattern, scanner, "versionName", projectConfig::setVersionName, projectConfig, detectConflicts); /* 优先. */
        setFieldForDoubleIfMatchesWithKey(versionCodePattern, scanner, "versionCode", versionCode -> projectConfig.setVersionCode((int) versionCode), projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(packageNameAliasPattern, scanner, topLevelOnly, "packageName", projectConfig::setPackageName, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(packageNamePattern, scanner, "packageName", projectConfig::setPackageName, projectConfig, detectConflicts); /* 优先. */
        setFieldIfMatchesWithKey(mainAliasPattern, scanner, null, "main", projectConfig::setMainScriptFileName, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(mainPattern, scanner, "main", projectConfig::setMainScriptFileName, projectConfig, detectConflicts); /* 优先. */
        setFieldIfMatchesWithKey(projectTypePattern, scanner, "type", projectConfig::setProjectType, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(projectTypeAliasPattern, scanner, "type", projectConfig::setProjectType, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(iconAliasPattern, scanner, null, "icon", projectConfig::setIconPath, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(iconPattern, scanner, "icon", projectConfig::setIconPath, projectConfig, detectConflicts); /* 优先. */

        setListIfMatchesWithKey(assetsPattern, scanner, "assets", projectConfig::setAssets, projectConfig, detectConflicts);
        setListIfMatchesWithKey(abisPattern, scanner, "abis", projectConfig::setAbis, projectConfig, detectConflicts);
        setListIfMatchesWithKey(libsPattern, scanner, "libs", projectConfig::setLibs, projectConfig, detectConflicts);
        setListIfMatchesWithKey(useFeaturesAliasPattern, scanner, featureAtTopLevel, "useFeatures", projectConfig::setFeatures, projectConfig, detectConflicts);
        setListIfMatchesWithKey(useFeaturesPattern, scanner, "useFeatures", projectConfig::setFeatures, projectConfig, detectConflicts); /* 优先. */

        setListIfMatchesWithKey(permissionsPattern, scanner, "permissions", projectConfig::setPermissions, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(signatureSchemeAliasPattern, scanner, signatureAtTopLevel, "signatureScheme", projectConfig::setSignatureScheme, projectConfig, detectConflicts);
        setFieldIfMatchesWithKey(signatureSchemePattern, scanner, "signatureScheme", projectConfig::setSignatureScheme, projectConfig, detectConflicts); /* 优先. */

        setListIfMatchesWithKey(ignoredDirsPattern, scanner, null, "excludeDirs", ignoredDirs -> ignoredDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);
        setListIfMatchesWithKey(ignorePattern, scanner, topLevelOnly, "excludeDirs", ignoredDirs -> ignoredDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);
        setListIfMatchesWithKey(excludeDirsPattern, scanner, "excludeDirs", excludeDirs -> excludeDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);
        setListIfMatchesWithKey(excludedDirsPattern, scanner, "excludeDirs", excludedDirs -> excludedDirs.forEach(projectConfig::excludeDir), projectConfig, detectConflicts);

        setFieldForDoubleIfMatchesWithKey(buildTimePattern, scanner, "time", buildTime -> buildInfo.setBuildTime((long) buildTime), buildInfo, detectConflicts);
        setFieldForDoubleIfMatchesWithKey(buildNumberPattern, scanner, "number", buildNumber -> buildInfo.setBuildNumber((long) buildNumber), buildInfo, detectConflicts);
        setFieldIfMatchesWithKey(buildIdPattern, scanner, "id", buildInfo::setBuildId, buildInfo, detectConflicts);
        setFieldForDoubleIfMatchesWithKey(buildTimeKeyPattern, scanner, buildSectionOnly, "time", buildTime -> buildInfo.setBuildTime((long) buildTime), buildInfo, detectConflicts); /* 优先. */
        setFieldForDoubleIfMatchesWithKey(buildNumberKeyPattern, scanner, buildSectionOnly, "number", buildNumber -> buildInfo.setBuildNumber((long) buildNumber), buildInfo, detectConflicts); /* 优先. */
        setFieldIfMatchesWithKey(buildIdKeyPattern, scanner, buildSectionOnly, "id", buildInfo::setBuildId, buildInfo, detectConflicts); /* 优先. */

        setFieldForBooleanIfMatchesWithKey(launchConfigHideLogsPattern, scanner, "logsVisible", true, value -> launchConfig.setLogsVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigShowLogsPattern, scanner, "logsVisible", launchConfig::setLogsVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigDisplayLogsPattern, scanner, "logsVisible", launchConfig::setLogsVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigLogsVisiblePattern, scanner, "logsVisible", launchConfig::setLogsVisible, launchConfig, detectConflicts); /* 优先. */

        setFieldForBooleanIfMatchesWithKey(launchConfigHideSplashPattern, scanner, "splashVisible", true, value -> launchConfig.setSplashVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigShowSplashPattern, scanner, "splashVisible", launchConfig::setSplashVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigDisplaySplashPattern, scanner, "splashVisible", launchConfig::setSplashVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigSplashVisiblePattern, scanner, "splashVisible", launchConfig::setSplashVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfMatchesWithKey(launchConfigHideLauncherPattern, scanner, "launcherVisible", true, value -> launchConfig.setLauncherVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigShowLauncherPattern, scanner, "launcherVisible", launchConfig::setLauncherVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigDisplayLauncherPattern, scanner, "launcherVisible", launchConfig::setLauncherVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigLauncherVisiblePattern, scanner, "launcherVisible", launchConfig::setLauncherVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfMatchesWithKey(launchConfigHideLogShortcutPattern, scanner, "logShortcutVisible", true, value -> launchConfig.setLogShortcutVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigShowLogShortcutPattern, scanner, "logShortcutVisible", launchConfig::setLogShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigDisplayLogShortcutPattern, scanner, "logShortcutVisible", launchConfig::setLogShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigLogShortcutVisiblePattern, scanner, "logShortcutVisible", launchConfig::setLogShortcutVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfMatchesWithKey(launchConfigHideSettingsShortcutPattern, scanner, "settingsShortcutVisible", true, value -> launchConfig.setSettingsShortcutVisible(!value), launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigShowSettingsShortcutPattern, scanner, "settingsShortcutVisible", launchConfig::setSettingsShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigDisplaySettingsShortcutPattern, scanner, "settingsShortcutVisible", launchConfig::setSettingsShortcutVisible, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigSettingsShortcutVisiblePattern, scanner, "settingsShortcutVisible", launchConfig::setSettingsShortcutVisible, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfMatchesWithKey(launchConfigAutoRunOnBootPattern, scanner, "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigBootRunPattern, scanner, "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigBootAutoStartPattern, scanner, "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigAutoStartOnBootPattern, scanner, "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts);
        setFieldForBooleanIfMatchesWithKey(launchConfigRunOnBootPattern, scanner, "runOnBoot", launchConfig::setRunOnBoot, launchConfig, detectConflicts); /* 优先. */
        setFieldForBooleanIfMatchesWithKey(launchConfigRequiresSharedStoragePattern, scanner, "requiresSharedStorage", launchConfig::setRequiresSharedStorage, launchConfig, detectConflicts);
        setFieldIfMatchesWithKey(launchConfigSplashTextPattern, scanner, "slug", launchConfig::setSlug, launchConfig, detectConflicts);
        setFieldIfMatchesWithKey(launchConfigSlugTextPattern, scanner, "slug", launchConfig::setSlug, launchConfig, detectConflicts);
        setFieldIfMatchesWithKey(launchConfigSlugPattern, scanner, "slug", launchConfig::setSlug, launchConfig, detectConflicts); /* 优先. */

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

    @NotNull
    @Language("RegExp")
    private static String listPatternWithKeyCapture(String name) {
        // Capture the quote and the matched key name up to the opening bracket; the list itself is read by ProjectConfigFallbackScanner.readStringList,
        // since a regular expression over a long list (about 1 MB) exhausts the backtracking stack of ICU and silently finds nothing.
        // The key may be written with double or single quotes, the closing quote being the same as the opening one (D15, T27).
        // zh-CN: 捕获引号与命中的 key 名称, 匹配到开括号为止; 列表本身由 ProjectConfigFallbackScanner.readStringList 读取,
        // zh-CN: 因为对长列表 (约 1 MB) 使用正则表达式会耗尽 ICU 的回溯栈, 静默地匹配不到任何内容.
        // zh-CN: key 可以用双引号或单引号书写, 闭引号与开引号相同 (D15, T27).
        return "([\"'])(" + parseNamePattern(name) + "(?:s|list)?)\\1\\s*:\\s*\\[";
    }

    @NotNull
    @Language("RegExp")
    private static String numberPatternWithKeyCapture(String name) {
        // Capture the quote, the matched key name and the numeric content, which may be enclosed in either quote.
        // zh-CN: 捕获引号, 命中的 key 名称与数值内容, 数值两侧可有任一种引号.
        return "([\"'])(" + parseNamePattern(name) + ")\\1\\s*:\\s*[\"']?(\\d+)[\"']?";
    }

    @NotNull
    @Language("RegExp")
    private static String booleanPatternWithKeyCapture(String name) {
        // Capture the quote, the matched key name and the boolean content, which may be enclosed in either quote.
        // zh-CN: 捕获引号, 命中的 key 名称与布尔值内容, 布尔值两侧可有任一种引号.
        return "([\"'])(" + parseNamePattern(name) + ")\\1\\s*:\\s*[\"']?(true|false)[\"']?";
    }

    @NotNull
    @Language("RegExp")
    private static String stringPatternWithKeyCapture(String name) {
        // Capture the quote and the matched key name up to the opening quote of the value (either quote); the value is read
        // by ProjectConfigFallbackScanner.closingQuoteOf in one pass and unescaped (D14, T25), without a backtracking regular expression.
        // zh-CN: 捕获引号与命中的 key 名称, 匹配到值的开引号 (任一种引号) 为止; 值由 ProjectConfigFallbackScanner.closingQuoteOf
        // zh-CN: 一遍读出并反转义 (D14, T25), 不再使用会回溯的正则表达式.
        return "([\"'])(" + parseNamePattern(name) + ")\\1\\s*:\\s*[\"']";
    }

    @NotNull
    private static String parseNamePattern(String name) {
        return name.replaceAll("(?<=[a-z])([A-Z]+)", "(?:$1|_$1)");
    }

    /**
     * Decides whether a match of a fallback pattern counts, by the index of the opening quote of its key and the key as written.
     * zh-CN: 按键的开引号下标与键的原文, 决定兜底模式的一处匹配是否计入.
     */
    @FunctionalInterface
    private interface KeyFilter {
        boolean accepts(int keyStart, String key);
    }

    /**
     * Whether the current match of a fallback pattern counts: its key must count for the scanner (T27) and be accepted by [filter]
     * (any such key if [filter] is null). Group 2 of each pattern is the key as written.
     * zh-CN: 兜底模式的当前匹配是否计入: 其键须被扫描器计入 (T27), 并被 [filter] 接受 ([filter] 为 null 时接受任何这样的键).
     * 各模式的第 2 组是键的原文.
     */
    private static boolean accepts(ProjectConfigFallbackScanner scanner, Matcher matcher, @Nullable KeyFilter filter) {
        int keyStart = matcher.start();
        return scanner.isCandidateKey(keyStart) && (filter == null || filter.accepts(keyStart, matcher.group(2)));
    }

    private static void setFieldIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            String canonicalKey,
            java.util.function.Consumer<String> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setFieldIfMatchesWithKey(pattern, scanner, null, canonicalKey, setter, recorder, detectConflicts);
    }

    private static void setFieldIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            @Nullable KeyFilter filter,
            String canonicalKey,
            java.util.function.Consumer<String> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        String s = scanner.strippedText();
        Matcher matcher = pattern.matcher(s);
        String lastMatchedKey = null;
        String lastValue = null;
        int matches = 0;
        int from = 0;
        // The value is read from its opening quote to the unescaped closing one. A rejected match, or one whose value is not closed,
        // does not count and the search goes on from the next character, so that a key inside it is not skipped; after a match
        // that counts the search goes on after the value, as with the former pattern that also matched the value.
        // zh-CN: 值从开引号读到未转义的闭引号. 被拒或值未闭合的匹配不计入, 从下一个字符继续查找, 以免漏掉其中的 key;
        // zh-CN: 计入的匹配之后从值的后面继续查找, 与此前连同值一起匹配的模式相同.
        while (from <= s.length() && matcher.find(from)) {
            int keyStart = matcher.start();
            int valueStart = matcher.end() - 1;
            int valueEnd = accepts(scanner, matcher, filter) ? ProjectConfigFallbackScanner.closingQuoteOf(s, valueStart) : -1;
            if (valueEnd < 0) {
                from = keyStart + 1;
                continue;
            }
            matches++;
            lastMatchedKey = matcher.group(2);
            lastValue = ProjectConfigFallbackScanner.unescape(s, valueStart + 1, valueEnd);
            from = valueEnd + 1;
        }
        if (matches == 0) return;
        if (detectConflicts && matches > 1) {
            throw new IllegalArgumentException("Conflicting keys for \"" + canonicalKey + "\" in fallback parsing");
        }
        recorder.recordOriginalJsonKey(canonicalKey, Objects.requireNonNull(lastMatchedKey));
        setter.accept(lastValue);
    }

    private static void setFieldForDoubleIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            String canonicalKey,
            java.util.function.DoubleConsumer setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setFieldForDoubleIfMatchesWithKey(pattern, scanner, null, canonicalKey, setter, recorder, detectConflicts);
    }

    private static void setFieldForDoubleIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            @Nullable KeyFilter filter,
            String canonicalKey,
            java.util.function.DoubleConsumer setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        String s = scanner.strippedText();
        Matcher matcher = pattern.matcher(s);
        String lastMatchedKey = null;
        String lastValue = null;
        int matches = 0;
        int from = 0;
        // After a rejected match the search goes on from the next character, so that a key inside the rejected match is not skipped.
        // zh-CN: 匹配被拒后从下一个字符继续查找, 以免漏掉被拒匹配内部的 key.
        while (from <= s.length() && matcher.find(from)) {
            if (!accepts(scanner, matcher, filter)) {
                from = matcher.start() + 1;
                continue;
            }
            matches++;
            lastMatchedKey = matcher.group(2);
            lastValue = matcher.group(3);
            from = matcher.end();
        }
        if (matches == 0) return;
        if (detectConflicts && matches > 1) {
            throw new IllegalArgumentException("Conflicting keys for \"" + canonicalKey + "\" in fallback parsing");
        }
        recorder.recordOriginalJsonKey(canonicalKey, Objects.requireNonNull(lastMatchedKey));
        setter.accept(Double.parseDouble(Objects.requireNonNull(lastValue)));
    }

    private static void setFieldForBooleanIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            String canonicalKey,
            java.util.function.Consumer<Boolean> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setFieldForBooleanIfMatchesWithKey(pattern, scanner, canonicalKey, false, setter, recorder, detectConflicts);
    }

    /**
     * @param isReversed whether the key of [pattern] is a reversed alias (e.g. hideLogs for logsVisible); the [setter]
     *                   still negates the value itself, the flag only lets the recorder negate it again when writing back (issue #596).
     *                   zh-CN: [pattern] 的 key 是否为反向别名 (例如 logsVisible 的 hideLogs); 取反仍由 [setter] 完成,
     *                   该标记只让记录者在写回时再取反一次 (issue #596).
     */
    private static void setFieldForBooleanIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            String canonicalKey,
            boolean isReversed,
            java.util.function.Consumer<Boolean> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        String s = scanner.strippedText();
        Matcher matcher = pattern.matcher(s);
        String lastMatchedKey = null;
        String lastValue = null;
        int matches = 0;
        int from = 0;
        while (from <= s.length() && matcher.find(from)) {
            if (!accepts(scanner, matcher, null)) {
                from = matcher.start() + 1;
                continue;
            }
            matches++;
            lastMatchedKey = matcher.group(2);
            lastValue = matcher.group(3);
            from = matcher.end();
        }
        if (matches == 0) return;
        if (detectConflicts && matches > 1) {
            throw new IllegalArgumentException("Conflicting keys for \"" + canonicalKey + "\" in fallback parsing");
        }
        recorder.recordOriginalJsonKey(canonicalKey, Objects.requireNonNull(lastMatchedKey), isReversed);
        setter.accept(Boolean.parseBoolean(Objects.requireNonNull(lastValue)));
    }

    private static void setListIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            String canonicalKey,
            java.util.function.Consumer<List<String>> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        setListIfMatchesWithKey(pattern, scanner, null, canonicalKey, setter, recorder, detectConflicts);
    }

    private static void setListIfMatchesWithKey(
            Pattern pattern,
            ProjectConfigFallbackScanner scanner,
            @Nullable KeyFilter filter,
            String canonicalKey,
            java.util.function.Consumer<List<String>> setter,
            FuzzyDeserializer.OriginalJsonKeyAware recorder,
            boolean detectConflicts
    ) {
        String s = scanner.strippedText();
        Matcher matcher = pattern.matcher(s);
        String lastMatchedKey = null;
        List<String> lastList = null;
        int matches = 0;
        int from = 0;
        // A key whose value is not a list of strings does not count, and the search goes on from the next character,
        // as with the former pattern that also matched the list.
        // zh-CN: 值不是字符串列表的 key 不计入, 从下一个字符继续查找, 与此前连同列表一起匹配的模式相同.
        while (from <= s.length() && matcher.find(from)) {
            int keyStart = matcher.start();
            if (!accepts(scanner, matcher, filter)) {
                from = keyStart + 1;
                continue;
            }
            List<String> list = new ArrayList<>();
            int end = ProjectConfigFallbackScanner.readStringList(s, matcher.end() - 1, list);
            if (end < 0) {
                from = keyStart + 1;
                continue;
            }
            matches++;
            lastMatchedKey = matcher.group(2);
            lastList = list;
            from = end;
        }
        if (matches == 0) return;
        if (detectConflicts && matches > 1) {
            throw new IllegalArgumentException("Conflicting keys for \"" + canonicalKey + "\" in fallback parsing");
        }

        recorder.recordOriginalJsonKey(canonicalKey, Objects.requireNonNull(lastMatchedKey));
        setter.accept(Objects.requireNonNull(lastList));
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
