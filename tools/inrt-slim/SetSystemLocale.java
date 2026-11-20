import android.content.res.Configuration;
import android.os.LocaleList;

/**
 * Prints the system locales and, given a list of language tags, first changes them in place the way Settings does
 * (com.android.internal.app.LocalePicker.updateLocales: a persistent configuration with userSetLocale), without a reboot
 * or a zygote restart. Run as shell (CHANGE_CONFIGURATION) through app_process, API 24 and above:
 * CLASSPATH=/data/local/tmp/set-system-locale.dex app_process /system/bin SetSystemLocale [zh-CN,en-US]
 * Used by packaged_texts_check.py below Android 13, where apps have no app language of their own.
 * zh-CN: 输出系统语言; 给出语言标签列表时先按 "设置" 的方式原地修改 (com.android.internal.app.LocalePicker.updateLocales:
 * zh-CN: 带 userSetLocale 的持久配置), 不重启也不重启 zygote. 以 shell 身份 (CHANGE_CONFIGURATION) 经 app_process 运行, API 24 起可用.
 * zh-CN: packaged_texts_check.py 在 Android 13 以下 (应用没有自己的应用语言) 时使用.
 */
public class SetSystemLocale {

    public static void main(String[] args) throws Exception {
        Object am = activityManager();
        Configuration config = (Configuration) am.getClass().getMethod("getConfiguration").invoke(am);
        if (args.length > 0) {
            config.setLocales(LocaleList.forLanguageTags(args[0]));
            Configuration.class.getField("userSetLocale").setBoolean(config, true);
            update(am, config);
            config = (Configuration) am.getClass().getMethod("getConfiguration").invoke(am);
        }
        System.out.println("locales=" + config.getLocales().toLanguageTags());
    }

    /**
     * IActivityManager: ActivityManager.getService from API 26, ActivityManagerNative.getDefault before.
     * zh-CN: IActivityManager: API 26 起为 ActivityManager.getService, 之前为 ActivityManagerNative.getDefault.
     */
    private static Object activityManager() throws Exception {
        try {
            return Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        } catch (NoSuchMethodException e) {
            return Class.forName("android.app.ActivityManagerNative").getMethod("getDefault").invoke(null);
        }
    }

    /**
     * updatePersistentConfigurationWithAttribution from API 30, updatePersistentConfiguration before.
     * zh-CN: API 30 起为 updatePersistentConfigurationWithAttribution, 之前为 updatePersistentConfiguration.
     */
    private static void update(Object am, Configuration config) throws Exception {
        try {
            am.getClass().getMethod("updatePersistentConfigurationWithAttribution", Configuration.class, String.class, String.class)
                    .invoke(am, config, "com.android.shell", null);
        } catch (NoSuchMethodException e) {
            am.getClass().getMethod("updatePersistentConfiguration", Configuration.class).invoke(am, config);
        }
    }
}
