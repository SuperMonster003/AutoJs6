package org.autojs.autojs.network;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.Spanned;
import android.util.Log;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.afollestad.materialdialogs.DialogAction;
import com.afollestad.materialdialogs.MaterialDialog;
import com.afollestad.materialdialogs.internal.MDButton;
import com.google.android.material.snackbar.BaseTransientBottomBar;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import okhttp3.ResponseBody;
import org.autojs.autojs.core.pref.Language;
import org.autojs.autojs.core.pref.keys.MiscStateKeys;
import org.autojs.autojs.core.ui.widget.CustomSnackbar;
import org.autojs.autojs.HostUi;
import org.autojs.autojs.network.api.StreamingUrlApi;
import org.autojs.autojs.network.github.GitHubApiException;
import org.autojs.autojs.network.github.GitHubRelease;
import org.autojs.autojs.network.github.GitHubReleaseAsset;
import org.autojs.autojs.network.github.GitHubReleaseAssetPicker;
import org.autojs.autojs.network.github.GitHubReleaseClient;
import org.autojs.autojs.network.github.GitHubRepositoryNotFoundException;
import org.autojs.autojs.network.github.GitHubResponseFormatException;
import org.autojs.autojs.network.entity.ExtendedVersionInfo;
import org.autojs.autojs.network.entity.VersionInfo;
import org.autojs.autojs.network.update.AppUpdateSource;
import org.autojs.autojs.network.update.AppUpdateSourceOverride;
import org.autojs.autojs.network.update.AppUpdateState;
import org.autojs.autojs.network.update.AppUpdateTarget;
import org.autojs.autojs.network.update.AppUpdateUi;
import org.autojs.autojs.network.update.AppUpdates;
import org.autojs.autojs.tool.SimpleObserver;
import org.autojs.autojs.util.AndroidUtils;
import org.autojs.autojs.util.IntentUtils;
import org.autojs.autojs.util.IntentUtils.SnackExceptionHolder;
import org.autojs.autojs.util.MarkdownHtml;
import org.autojs.autojs.util.SnackbarUtils;
import org.autojs.autojs.util.UpdateUtils;
import org.autojs.autojs.util.ViewUtils;
import org.autojs.autojs6.R;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import retrofit2.Retrofit;
import retrofit2.adapter.rxjava2.RxJava2CallAdapterFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Created by Stardust on Sep 20, 2017.
 * Modified by SuperMonster003 as of Feb 26, 2022.
 *
 * @noinspection CallToPrintStackTrace, unused, ResultOfMethodCallIgnored
 */
@SuppressLint("CheckResult")
public class UpdateChecker {

    public static final String URL_BASE_GITHUB_RAW = "https://raw.githubusercontent.com/";
    public static final String URL_BASE_GITHUB_HOME = "https://github.com/";

    private static final String TAG = UpdateChecker.class.getSimpleName();

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Context mContext;
    private final View mView;
    private final Executor mGitHubExecutor = Executors.newSingleThreadExecutor();

    private final PromptMode mPromptMode;
    private final SimpleObserver<ResponseBody> mCallback;

    private final String mGitHubUser;
    private final String mGitHubRepo;
    @Nullable
    private final AppUpdateSource mSourceOverride;
    private final String mGitHubMainBranch;
    private final String mGitHubVersionProperties;

    private final String mUrlVersionPropsRaw;
    private final String mRrlVersionPropsBlob;
    private final GitHubChangeLogProvider mGitHubChangelogFileProvider;

    private MaterialDialog mUpdateDialog;
    private MaterialDialog mPendingDialog;

    private UpdateChecker(Context context,
                          View view,
                          String gitHubUser,
                          String gitHubRepo,
                          String gitHubMainBranch,
                          String gitHubVersionProperties,
                          GitHubChangeLogProvider gitHubChangelogFileProvider,
                          PromptMode promptMode,
                          SimpleObserver<ResponseBody> callback
    ) {
        mContext = context;
        mView = view;
        mPromptMode = promptMode;
        mCallback = callback;

        // Debug builds only: a local update source set by the device tool (plugin-center P11.6); the release build has none (red line 13).
        // zh-CN: 仅 debug 构建: 设备工具设置的本机更新源 (plugin-center P11.6); release 构建没有 (红线 13).
        mSourceOverride = AppUpdateSourceOverride.read(context.getFilesDir());

        mGitHubUser = mSourceOverride != null ? mSourceOverride.getOwner() : gitHubUser;
        mGitHubRepo = mSourceOverride != null ? mSourceOverride.getRepo() : gitHubRepo;
        mGitHubMainBranch = gitHubMainBranch;
        mGitHubVersionProperties = gitHubVersionProperties;
        mGitHubChangelogFileProvider = gitHubChangelogFileProvider;

        if (mSourceOverride != null) {
            mUrlVersionPropsRaw = mSourceOverride.getVersionPropertiesUrl();
            mRrlVersionPropsBlob = mSourceOverride.getVersionPropertiesUrl();
        } else {
            mUrlVersionPropsRaw = URL_BASE_GITHUB_RAW + gitHubUser + "/" + gitHubRepo + "/" + gitHubMainBranch + "/" + gitHubVersionProperties;
            mRrlVersionPropsBlob = URL_BASE_GITHUB_HOME + gitHubUser + "/" + gitHubRepo + "/" + "blob" + "/" + gitHubMainBranch + "/" + gitHubVersionProperties;
        }
    }

    // Release notes are GitHub-flavored Markdown; render them locally with the bundled CommonMark parser
    // instead of asking GitHub's /markdown endpoint (one fewer request, works with the anonymous rate limit).
    // zh-CN: release 说明是 GitHub 风格 Markdown, 用内置 CommonMark 解析器本地渲染, 不再请求 GitHub 的 /markdown 端点
    // (少一次请求, 且不受匿名限流影响).
    private static @Nullable Spanned renderReleaseNotes(@Nullable String markdownBody) {
        if (markdownBody == null || markdownBody.isBlank()) {
            return null;
        }
        try {
            String html = MarkdownHtml.markdownToHtml(markdownBody.replace("\r\n", "\n"));
            return Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public void checkNow() {
        checkNow(false);
    }

    public void checkNow(boolean isIgnoreLocalVersions) {
        mPendingDialog = new Dialog.Builder.Pending(mContext, R.string.text_checking_update).build();

        if (mPromptMode == PromptMode.DIALOG) {
            mPendingDialog.show();
        }

        AtomicReference<String> errorBlob = new AtomicReference<>();
        AtomicReference<String> errorRaw = new AtomicReference<>();

        Observable<ResponseBody> obsBlobSafe = getStreamingApi()
                .streamingUrl(mRrlVersionPropsBlob)
                .subscribeOn(Schedulers.io())
                .onErrorResumeNext(e -> {
                    Log.d(TAG, "Error from obsBlobSafe while parsing " + mGitHubVersionProperties);
                    errorBlob.set(e.getMessage());
                    e.printStackTrace();
                    return Observable.empty();
                });

        Observable<ResponseBody> obsRawSafe = getStreamingApi()
                .streamingUrl(mUrlVersionPropsRaw)
                .subscribeOn(Schedulers.io())
                .onErrorResumeNext(e -> {
                    Log.d(TAG, "Error from obsRawSafe while parsing " + mGitHubVersionProperties);
                    errorRaw.set(e.getMessage());
                    e.printStackTrace();
                    return Observable.empty();
                });

        Observable.amb(mSourceOverride != null ? List.of(obsRawSafe) : Arrays.asList(obsBlobSafe, obsRawSafe))
                .observeOn(AndroidSchedulers.mainThread())
                .switchIfEmpty(Observable.error(new ObservableEmptyException()))
                .subscribe(new SimpleObserver<>() {
                    @Override
                    public void onNext(@NotNull ResponseBody responseBody) {
                        MiscStateKeys.markNow(MiscStateKeys.LAST_UPDATES_CHECKED);

                        if (mPendingDialog.isShowing()) {
                            mPendingDialog.dismiss();
                        }

                        if (mCallback != null) {
                            mCallback.onNext(responseBody);
                            return;
                        }

                        mGitHubExecutor.execute(() -> {
                            VersionInfo versionInfo = getVersionInfo(responseBody);
                            if (versionInfo != null && versionInfo.getVersionCode() > 0) {
                                // A package of an older version than the one just found goes (T20: superseded); one already installed goes too.
                                // zh-CN: 比刚发现的版本旧的安装包被删除 (T20: 已被取代); 已安装的同样删除.
                                AppUpdates.cleanupInBackground(mContext, versionInfo.getVersionName(), versionInfo.getVersionCode());
                            }

                            switch (mPromptMode) {
                                case DIALOG -> {
                                    if (versionInfo == null) {
                                        ViewUtils.showToast(mContext, R.string.error_parse_version_info, true);
                                        return;
                                    }
                                    if (!isIgnoreLocalVersions && !(versionInfo.isNewer() && versionInfo.isNotIgnored())) {
                                        ViewUtils.showToast(mContext, R.string.text_is_latest_version, true);
                                        MiscStateKeys.markNow(MiscStateKeys.LAST_NO_NEWER_UPDATES);
                                        return;
                                    }
                                    mHandler.post(() -> showUpdateInfoDialog(versionInfo));
                                }
                                case SNACKBAR -> {
                                    if (versionInfo != null && versionInfo.isNewer() && versionInfo.isNotIgnored()) {
                                        mHandler.post(() -> showSnackBar(versionInfo));
                                    }
                                }
                            }
                        });
                    }

                    @Override
                    public void onError(@NonNull Throwable e) {
                        e.printStackTrace();

                        if (mPendingDialog.isShowing()) {
                            mPendingDialog.dismiss();
                        }

                        if (mCallback != null) {
                            mCallback.onError(e);
                            return;
                        }

                        if (mPromptMode == PromptMode.DIALOG) {
                            if (!(e instanceof ObservableEmptyException)) {
                                new Dialog.Builder.Prompt(mContext, R.string.error_check_for_update, e.getMessage())
                                        .positiveText(R.string.dialog_button_dismiss)
                                        .positiveColorRes(R.color.dialog_button_default)
                                        .build().show();
                                return;
                            }
                            if (errorBlob.get() != null || errorRaw.get() != null) {
                                StringBuilder message = new StringBuilder();
                                if (errorBlob.get() != null) {
                                    message.append("Error message of blob:\n\n").append(errorBlob.get());
                                }
                                if (errorRaw.get() != null) {
                                    if (message.length() > 0) {
                                        message.append("\n\n");
                                    }
                                    message.append("Error message of raw:\n\n").append(errorRaw.get());
                                }
                                new Dialog.Builder.Prompt(mContext, R.string.error_check_for_update, message.toString())
                                        .positiveText(R.string.dialog_button_dismiss)
                                        .positiveColorRes(R.color.dialog_button_default)
                                        .build().show();
                            } else {
                                new Dialog.Builder.Prompt(mContext, R.string.error_check_for_update,
                                        R.string.error_failed_to_retrieve_version_properties_file_to_parse_version_information)
                                        .positiveText(R.string.dialog_button_dismiss)
                                        .positiveColorRes(R.color.dialog_button_default)
                                        .build().show();
                            }
                        }
                    }
                });
    }

    @Nullable
    private VersionInfo getVersionInfo(ResponseBody responseBody) {
        try {
            return new VersionInfo(responseBody.string());
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    @NonNull
    private StreamingUrlApi getStreamingApi() {
        return getStreamingApi(UpdateChecker.URL_BASE_GITHUB_HOME);
    }

    @NonNull
    private StreamingUrlApi getStreamingApi(String baseUrl) {
        return new Retrofit.Builder()
                .baseUrl(baseUrl)
                .addCallAdapterFactory(RxJava2CallAdapterFactory.create())
                .build()
                .create(StreamingUrlApi.class);
    }

    private void showSnackBar(@NonNull VersionInfo versionInfo) {
        String ver = versionInfo.getVersionName();
        // A package of this version that rests downloaded is installed from the snackbar without a request (plugin-center D20).
        // zh-CN: 该版本的安装包已下载时, 提示条直接安装, 不发请求 (plugin-center D20).
        AppUpdateState.Downloaded downloaded = AppUpdates.downloadedOf(mContext, ver);
        String content = mContext.getString(downloaded != null ? R.string.text_new_version_downloaded : R.string.text_new_version_found) + ": " + ver;

        CustomSnackbar snackbar = SnackbarUtils.coverNavigationBar(CustomSnackbar.make(mView, content, BaseTransientBottomBar.LENGTH_INDEFINITE)
                .setAnimationMode(BaseTransientBottomBar.ANIMATION_MODE_SLIDE)
                .setActionOne(downloaded != null ? R.string.text_install : R.string.text_updates_snack_bar_act_view, v -> {
                    if (downloaded != null) {
                        AppUpdateUi.install(mView.getContext(), downloaded);
                    } else {
                        showUpdateInfoDialog(versionInfo, mView.getContext());
                    }
                })
                .setActionTwo(R.string.text_updates_snack_bar_act_later, v -> MiscStateKeys.markNow(MiscStateKeys.LAST_UPDATES_POSTPONED)));
        // Above a multi-select toolbar while one shows (docs/multi-column/ROADMAP.md P9.1, T64).
        // zh-CN: 多选工具栏显示期间位于其上方 (docs/multi-column/ROADMAP.md P9.1, T64).
        ViewUtils.anchorSnackbar(snackbar, mView).show();
    }

    private void showUpdateInfoDialog(@NonNull VersionInfo versionInfo) {
        showUpdateInfoDialog(versionInfo, mContext);
    }

    private void showUpdateInfoDialog(@NonNull VersionInfo versionInfo, Context context) {
        String propVersion = versionInfo.getVersionName();
        if (propVersion.isEmpty()) {
            new Dialog.Builder.Prompt(context, R.string.error_check_for_update, R.string.error_parse_version_info)
                    .build().show();
            return;
        }

        // The state of this version's package decides the main button: "Install" when it rests downloaded (D20, no request),
        // the progress dialog when it is on its way, "Update" otherwise.
        // zh-CN: 该版本安装包的状态决定主按钮: 已下载时为 "安装" (D20, 不发请求), 正在下载时打开进度框, 否则为 "立即更新".
        AppUpdateState.Downloaded downloaded = AppUpdates.downloadedOf(context, propVersion);

        mUpdateDialog = new Dialog.Builder.Update(context, versionInfo, downloaded).build();
        mPendingDialog = new Dialog.Builder.Pending(context, R.string.text_preparing).build();

        MDButton neutralButton = mUpdateDialog.getActionButton(DialogAction.NEUTRAL);
        neutralButton.setOnClickListener(null);

        MDButton negativeButton = mUpdateDialog.getActionButton(DialogAction.NEGATIVE);
        negativeButton.setOnClickListener(v -> mUpdateDialog.dismiss());

        MDButton positiveButton = mUpdateDialog.getActionButton(DialogAction.POSITIVE);
        positiveButton.setOnClickListener(null);
        if (downloaded != null) {
            setUpdateDialogButtonInstall(context, downloaded);
        }

        mUpdateDialog.show();

        mGitHubExecutor.execute(() -> {
            GitHubRelease release;
            try {
                GitHubReleaseClient client = mSourceOverride != null
                        ? GitHubReleaseClient.create(context, mSourceOverride.getApiBaseUrl())
                        : GitHubReleaseClient.create(context);
                release = client.getLatestRelease(mGitHubUser, mGitHubRepo);
            } catch (GitHubRepositoryNotFoundException e) {
                e.printStackTrace();
                Dialog.setDialogContent(mUpdateDialog, context.getString(R.string.error_invalid_github_repo, mGitHubRepo));
                return;
            } catch (GitHubApiException | GitHubResponseFormatException e) {
                // Non-2xx answers (no release, rate limit, invalid token) and malformed JSON: show GitHub's reason.
                // zh-CN: 非 2xx 应答 (无 release, 限流, 令牌无效) 与 JSON 格式异常: 附带 GitHub 给出的原因.
                e.printStackTrace();
                Dialog.setDialogContent(mUpdateDialog, context.getString(R.string.error_get_github_latest_release) + "\n\n" + e.getMessage());
                return;
            } catch (IOException | RuntimeException e) {
                e.printStackTrace();
                Dialog.setDialogContent(mUpdateDialog, R.string.error_cannot_connect_to_github);
                return;
            }

            mHandler.post(() -> setUpdateDialogButtonNeutral(context, release.getHtmlUrl()));

            String releaseTag = release.getTagName();
            if (!isTagMatches(releaseTag, propVersion)) {
                Dialog.setDialogContent(mUpdateDialog, R.string.error_corresponding_github_release_may_not_published);
                return;
            }

            fetchLatestChangelog(context, versionInfo, release, releaseTag);
            if (downloaded != null) {
                return;
            }
            List<GitHubReleaseAsset> assets = release.getAssets();
            if (assets.isEmpty()) {
                mHandler.post(() -> new Dialog.Builder
                        .Prompt(context, R.string.error_empty_github_release_assets)
                        .build().show());
                return;
            }
            mHandler.post(() -> setUpdateDialogButtonPositive(context, assets, versionInfo));
        });
    }

    private void fetchLatestChangelog(Context context, VersionInfo versionInfo, GitHubRelease release, String releaseTag) {
        Language language = Objects.requireNonNullElse(Language.getPrefLanguageOrNull(), Language.EN);
        String languageTag = language.getLocalCompatibleLanguageTag();
        // A local update source (debug, P11.6) has no changelog files: its release notes are shown.
        // zh-CN: 本机更新源 (debug, P11.6) 没有 changelog 文件: 显示其发布说明.
        String urlSuffix = mSourceOverride != null ? null : mGitHubChangelogFileProvider.with(languageTag);

        if (urlSuffix == null) {
            Spanned fallbackLatestReleaseNotes = getFallbackLatestReleaseNotes(release);
            if (fallbackLatestReleaseNotes == null) {
                Dialog.setDialogContent(mUpdateDialog, R.string.error_failed_to_retrieve_release_notes);
            } else {
                Dialog.setDialogContent(mUpdateDialog, fallbackLatestReleaseNotes);
            }
            return;
        }

        if (urlSuffix.startsWith("/")) {
            urlSuffix = urlSuffix.substring(1);
        }
        if (urlSuffix.startsWith("http://") || urlSuffix.startsWith("https://")) {
            throw new IllegalArgumentException("Field \"mGitHubChangelogFileProvider\" for UpdataChecker should provide a relative path instead of a full url");
        }
        String urlBlob = "https://github.com/" + mGitHubUser + "/" + mGitHubRepo + "/blob/" + mGitHubMainBranch + "/" + urlSuffix;
        String urlRaw = "https://raw.githubusercontent.com/" + mGitHubUser + "/" + mGitHubRepo + "/" + mGitHubMainBranch + "/" + urlSuffix;

        Observable<Spanned> obsBlob = getStreamingApi()
                .streamingUrl(urlBlob)
                .subscribeOn(Schedulers.io())
                .onErrorResumeNext(e -> {
                    Log.d(TAG, "Error from obsBlob while parsing latest changelog from " + urlBlob);
                    e.printStackTrace();
                    return Observable.never();
                })
                .flatMap(responseBody -> {
                    try {
                        String content = responseBody.string().trim();
                        Log.d(TAG, "Respond body string (first 500) got from github: " + content.substring(0, Math.min(content.length(), 500)));
                        String html = parseLatestChangelogFromHtml(content);
                        if (html != null && !html.isBlank()) {
                            String assembledHtml = assembleBlobDependenciesForSingleVersion(html, versionInfo.getVersionName(), urlBlob);
                            return Observable.just(Html.fromHtml(assembledHtml, Html.FROM_HTML_MODE_COMPACT));
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    return Observable.never();
                });

        Observable<Spanned> obsRaw = getStreamingApi()
                .streamingUrl(urlRaw)
                .subscribeOn(Schedulers.io())
                .onErrorResumeNext(e -> {
                    Log.d(TAG, "Error from obsRawSafe while parsing latest changelog from " + urlRaw);
                    e.printStackTrace();
                    return Observable.never();
                })
                .flatMap(responseBody -> {
                    try {
                        String content = responseBody.string().trim();
                        Log.d(TAG, "Respond body string got from github: " + content);
                        String markdown = parseLatestChangelogFromMarkdown(content, releaseTag);
                        if (markdown != null && !markdown.isBlank()) {
                            String assembledMarkdown = assembleRawDependenciesForSingleVersion(markdown, versionInfo.getVersionName(), urlRaw);
                            String assembledHtml = MarkdownHtml.markdownToHtml(assembledMarkdown);
                            return Observable.just(Html.fromHtml(assembledHtml, Html.FROM_HTML_MODE_COMPACT));
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    return Observable.never();
                });


        Observable.amb(Arrays.asList(obsBlob, obsRaw))
                .observeOn(AndroidSchedulers.mainThread())
                .timeout(23, TimeUnit.SECONDS)
                .subscribe(
                        changelogSpannedForSingleVersion -> {
                            Dialog.setDialogContent(mUpdateDialog, changelogSpannedForSingleVersion);
                        },
                        e -> {
                            e.printStackTrace();
                            Spanned fallbackLatestReleaseNotes = getFallbackLatestReleaseNotes(release);
                            if (fallbackLatestReleaseNotes == null) {
                                Dialog.setDialogContent(mUpdateDialog, R.string.error_failed_to_retrieve_release_notes);
                                return;
                            }
                            Dialog.setDialogContent(mUpdateDialog, fallbackLatestReleaseNotes);
                            if (language != Language.ZH_HANS) {
                                mHandler.post(() -> new Dialog.Builder
                                        .Prompt(context, R.string.text_prompt, R.string.content_failed_to_retrieve_changelog_of_current_language_with_zh_hans_release_notes_fallback)
                                        .build().show());
                            }
                        }
                );
    }

    private @NotNull String assembleBlobDependenciesForSingleVersion(@NotNull String changelog, String versionName, String markdownUrl) {
        String labelImprovement = mContext.getString(R.string.changelog_label_improvement);
        String labelDependency = mContext.getString(R.string.changelog_label_dependency);

        boolean isFiltered = false;

        List<String> filteredChangelog = new ArrayList<>();
        String[] items = changelog.split("\n");
        for (String item : items) {
            Log.d(TAG, "item: " + item);
            if (item.matches(".*\\b" + labelDependency + "\\b.*")) {
                isFiltered = true;
            } else {
                filteredChangelog.add(item);
            }
        }

        if (isFiltered) {
            String anchor = "v" + String.join("", versionName.split("\\."));
            String dependenciesSummary = mContext.getString(R.string.text_changelog_item_dependency);

            for (int i = filteredChangelog.size() - 1; i >= 0; i--) {
                String item = filteredChangelog.get(i);
                if (!item.isBlank()) {
                    String assembledHtml = "<li><code>" +
                                           labelImprovement +
                                           "</code> " +
                                           dependenciesSummary +
                                           " <em><a href=\"" +
                                           markdownUrl + "#" + anchor +
                                           "\" rel=\"nofollow\"><code>" +
                                           "CHANGELOG.md" +
                                           "</code></a></em></li>";
                    filteredChangelog.add(i + 1, assembledHtml);
                    break;
                }
            }
            return String.join("\n", filteredChangelog);
        }
        return changelog;
    }

    private @NotNull String assembleRawDependenciesForSingleVersion(@NotNull String changelog, String versionName, String markdownUrl) {
        String labelImprovement = mContext.getString(R.string.changelog_label_improvement);
        String labelDependency = mContext.getString(R.string.changelog_label_dependency);

        boolean isFiltered = false;

        List<String> filteredChangelog = new ArrayList<>();
        String[] items = changelog.split("\n");
        for (String item : items) {
            if (item.contains("`" + labelDependency + "`")) {
                isFiltered = true;
            } else {
                filteredChangelog.add(item);
            }
        }

        if (isFiltered) {
            String anchor = "v" + String.join("", versionName.split("\\."));
            String dependenciesSummary = mContext.getString(R.string.text_changelog_item_dependency);

            for (int i = filteredChangelog.size() - 1; i >= 0; i--) {
                String item = filteredChangelog.get(i);
                if (!item.isBlank()) {
                    String assembledMarkdown = "* `" + labelImprovement + "` " + dependenciesSummary + " _[`CHANGELOG.md`](" + markdownUrl + "#" + anchor + ")_";
                    filteredChangelog.add(i + 1, assembledMarkdown);
                    break;
                }
            }
            return String.join("\n", filteredChangelog);
        }
        return changelog;
    }

    @Nullable
    private String parseLatestChangelogFromHtml(String htmlContent) {
        Document document = Jsoup.parse(htmlContent);
        Element releaseDateHeading = document.selectFirst("div.markdown-heading");
        if (releaseDateHeading != null) {
            Element logList = null;
            Element tmp = releaseDateHeading;
            while ((tmp = tmp.nextElementSibling()) != null) {
                if ("ul".equals(tmp.tagName())) {
                    logList = tmp;
                    break;
                }
            }
            if (logList != null) {
                return logList.html();
            }
        }
        return null;
    }

    @Nullable
    private String parseLatestChangelogFromMarkdown(String markdown, String releaseTag) {
        Pattern pattern = Pattern.compile("#+\\s*" + releaseTag + "([\\s\\S]*?)(?=\\n#+\\s*v\\d+\\.\\d+|\\z)");
        Matcher matcher = pattern.matcher(markdown);
        if (matcher.find()) {
            String matchedContent = matcher.group(1);
            if (matchedContent != null) {
                return Pattern.compile("\n").splitAsStream(matchedContent.trim())
                        .filter(line -> line.matches("^[*-]\\s*`.*"))
                        .collect(Collectors.joining("\n"));
            }
        }
        return null;
    }

    @Nullable
    private Spanned getFallbackLatestReleaseNotes(GitHubRelease release) {
        Spanned htmlSpannedContent = renderReleaseNotes(release.getBody());
        if (htmlSpannedContent == null || htmlSpannedContent.toString().isBlank()) {
            Log.d(TAG, "Failed to fetch the latest release notes (fallback)");
            return null;
        }
        Log.d(TAG, "Fetch the latest release notes (fallback) successfully");
        return htmlSpannedContent;
    }

    private void setUpdateDialogButtonNeutral(Context context, @Nullable String htmlUrl) {
        String url = htmlUrl == null ? "" : htmlUrl;
        if (url.isEmpty()) return;

        mUpdateDialog.getActionButton(DialogAction.NEUTRAL).setText(R.string.dialog_button_view_with_browser);
        mUpdateDialog.getActionButton(DialogAction.NEUTRAL).setTextColor(context.getColor(R.color.dialog_button_hint));
        mUpdateDialog.getActionButton(DialogAction.NEUTRAL).setOnClickListener(v -> {
            IntentUtils.browse(context, url, new SnackExceptionHolder(mUpdateDialog.getView()));
        });
    }

    private void setUpdateDialogButtonInstall(@NonNull Context ctx, @NonNull AppUpdateState.Downloaded downloaded) {
        MDButton positiveButton = mUpdateDialog.getActionButton(DialogAction.POSITIVE);
        positiveButton.setText(R.string.text_install);
        positiveButton.setTextColor(ctx.getColor(R.color.dialog_button_attraction));
        positiveButton.setOnClickListener(v -> {
            if (!mUpdateDialog.isShowing()) {
                return;
            }
            mUpdateDialog.dismiss();
            AppUpdateUi.install(ctx, downloaded);
        });
    }

    private void setUpdateDialogButtonPositive(@NonNull Context ctx, List<GitHubReleaseAsset> assets, VersionInfo versionInfo) {
        MDButton positiveButton = mUpdateDialog.getActionButton(DialogAction.POSITIVE);
        positiveButton.setTextColor(ctx.getColor(R.color.dialog_button_attraction));
        positiveButton.setOnClickListener(v -> {
            if (!mUpdateDialog.isShowing()) {
                return;
            }
            mUpdateDialog.dismiss();
            // The same version on its way (the dialog was closed with "Background") or failed: show it again, a retry resumes.
            // zh-CN: 同一版本正在下载 (进度框经 "后台下载" 关闭) 或已失败: 重新显示, 重试即续传.
            AppUpdateState current = AppUpdates.state(ctx).getValue();
            AppUpdateTarget running = current.getTarget();
            if (running != null && running.getVersionName().equals(versionInfo.getVersionName()) && (current.isActive() || current instanceof AppUpdateState.Failed)) {
                AppUpdateUi.showState(ctx, current);
                return;
            }
            mPendingDialog.show();

            mGitHubExecutor.execute(() -> {
                List<String> abiList = AndroidUtils.getDeviceFilteredAbiList();
                abiList.add("universal");
                GitHubReleaseAssetPicker.Picked targetAsset = GitHubReleaseAssetPicker.pick(assets, abiList);

                mPendingDialog.dismiss();

                if (targetAsset == null || targetAsset.getAsset().getBrowserDownloadUrl() == null) {
                    mHandler.post(() -> new Dialog.Builder
                            .Prompt(ctx, R.string.error_parse_github_release_assets)
                            .positiveText(R.string.dialog_button_dismiss)
                            .positiveColorRes(R.color.dialog_button_default)
                            .build().show());
                    return;
                }

                versionInfo.setAbi(targetAsset.getAbi());
                versionInfo.setFileName(targetAsset.getAsset().getName());
                versionInfo.setSize(targetAsset.getAsset().getSize());
                versionInfo.setDownloadUrl(targetAsset.getAsset().getBrowserDownloadUrl());

                // Expected size and SHA-256 come from the asset (T21: the digest, when GitHub gives one, is the key and the check).
                // zh-CN: 预期大小与 SHA-256 来自资产 (T21: GitHub 提供 digest 时作为键与校验依据).
                AppUpdateTarget target = new AppUpdateTarget(
                        versionInfo.getVersionName(),
                        versionInfo.getVersionCode(),
                        targetAsset.getAbi(),
                        targetAsset.getAsset().getName(),
                        targetAsset.getAsset().getBrowserDownloadUrl(),
                        targetAsset.getAsset().getSha256(),
                        targetAsset.getAsset().getSize());

                mHandler.post(() -> AppUpdateUi.download(ctx, target));
            });
        });
    }

    public enum PromptMode {DIALOG, SNACKBAR}

    public interface GitHubChangeLogProvider {

        @Nullable
        String with(String languageTag);

    }

    public static class Builder {
        private final Context mContext;

        private View mView;
        private PromptMode mPromptMode;
        private SimpleObserver<ResponseBody> mCallback;

        private String mGitHubUser;
        private String mGitHubRepo;
        private String mGitHubMainBranch = "main";
        private String mGitHubVersionProperties = "version.properties";
        private GitHubChangeLogProvider mGitHubChangelogFileProvider = languageTag -> "app/src/main/assets-app/doc/CHANGELOG-" + languageTag + ".md";

        public Builder(Context context) {
            mContext = context;
            mGitHubUser = context.getString(R.string.developer_full_name);
            mGitHubRepo = context.getString(R.string.app_name);
        }

        public Builder(@NonNull View view) {
            this(view.getContext());
            mView = view;
        }

        public Builder setGitHubUser(String user) {
            mGitHubUser = user;
            return this;
        }

        public Builder setGitHubRepo(String repo) {
            mGitHubRepo = repo;
            return this;
        }

        public Builder setGitHubMainBranch(String branch) {
            mGitHubMainBranch = branch;
            return this;
        }

        public Builder setGitHubVersionProperties(String versionProperties) {
            mGitHubVersionProperties = versionProperties;
            return this;
        }

        public Builder setGitHubChangelogFileProvider(GitHubChangeLogProvider provider) {
            mGitHubChangelogFileProvider = provider;
            return this;
        }

        public Builder setPromptMode(PromptMode promptMode) {
            mPromptMode = promptMode;
            return this;
        }

        public Builder setCallback(SimpleObserver<ResponseBody> callback) {
            mCallback = callback;
            return this;
        }

        public UpdateChecker build() {
            return new UpdateChecker(mContext,
                    mView,
                    mGitHubUser,
                    mGitHubRepo,
                    mGitHubMainBranch,
                    mGitHubVersionProperties,
                    mGitHubChangelogFileProvider,
                    mPromptMode,
                    mCallback
            );
        }
    }

    private static class Dialog {

        private static final Handler mHandler = new Handler(Looper.getMainLooper());

        private static void setDialogContent(MaterialDialog dialog, String content) {
            mHandler.post(() -> dialog.setContent(content));
        }

        private static void setDialogContent(MaterialDialog dialog, Spanned content) {
            mHandler.post(() -> dialog.setContent(content));
        }

        private static void setDialogContent(MaterialDialog dialog, int resId) {
            mHandler.post(() -> dialog.setContent(resId));
        }

        private static class Builder {

            public static class Pending extends MaterialDialog.Builder {

                public Pending(Context context, int content) {
                    super(context);

                    // TODO by SuperMonster003 on May 29, 2022.
                    //  ! Add a "CANCEL" button for interruption.
                    //  ! Concurrent programming may be needed.
                    //  ! zh-CN:
                    //  ! 添加一个 "取消" 按钮用于中断操作.
                    //  ! 可能需要用到并发编程.
                    this
                            .content(content)
                            .cancelable(false);
                }

            }

            public static class Prompt extends MaterialDialog.Builder {

                public Prompt(Context context, int content) {
                    this(context, R.string.text_prompt, content);
                }

                public Prompt(Context context, int title, int content) {
                    this(context, title, context.getString(content));
                }

                public Prompt(Context context, int title, String content) {
                    super(context);
                    this
                            .title(title)
                            .content(content)
                            .positiveText(R.string.dialog_button_dismiss)
                            .positiveColorRes(R.color.dialog_button_default)
                            .cancelable(false);
                }

            }

            public static class Update extends MaterialDialog.Builder {

                public Update(Context context, VersionInfo versionInfo, @Nullable AppUpdateState.Downloaded downloaded) {
                    super(context);
                    List<MaterialDialog.OptionMenuItemSpec> options = new ArrayList<>();
                    if (downloaded != null) {
                        // D21: a copy of the downloaded package in the public Download directory.
                        // zh-CN: D21: 把已下载的安装包复制一份到公共 Download 目录.
                        options.add(new MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_save_to_download), parentDialog -> {
                            AppUpdateUi.saveToDownload(context, downloaded.getTarget(), downloaded.getKey());
                        }));
                    }
                    options.addAll(List.of(
                            new MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_ignore_current_update), parentDialog -> {
                                new MaterialDialog.Builder(context)
                                        .title(R.string.text_prompt)
                                        .content(R.string.prompt_add_ignored_app_version)
                                        .negativeText(R.string.dialog_button_cancel)
                                        .positiveText(R.string.dialog_button_confirm)
                                        .positiveColorRes(R.color.dialog_button_caution)
                                        .onPositive((tmpDialog, which) -> {
                                            UpdateUtils.addIgnoredVersion(versionInfo);
                                            ViewUtils.showToast(context, R.string.text_done);
                                            parentDialog.dismiss();
                                        })
                                        .show();
                            }),
                            new MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_release_history), parentDialog -> {
                                HostUi.getDelegate().openReleaseHistory(context);
                            })
                    ));
                    this
                            .title(versionInfo.getVersionName())
                            .options(options)
                            .content(R.string.text_retrieving_changelog)
                            .neutralText(R.string.dialog_button_view_with_browser)
                            .neutralColorRes(R.color.dialog_button_unavailable)
                            .negativeText(R.string.dialog_button_cancel)
                            .negativeColorRes(R.color.dialog_button_default)
                            .positiveText(R.string.dialog_button_update_now)
                            .positiveColorRes(R.color.dialog_button_unavailable)
                            .autoDismiss(false)
                            .cancelable(false);
                }

            }

        }

    }

    @Contract(pure = true)
    private static boolean isTagMatches(String releaseTag, String propVersion) {
        return releaseTag.endsWith(propVersion);
    }

    private static class ObservableEmptyException extends RuntimeException {
        /* Empty body. */
    }
}
