// Java direct access pilot (core/plugin/javapackage): the classes of net.sourceforge.pinyin4j used as before AutoJs6 6.8.0.
// Run by tools/augment/device_java_packages_check.py with the plugin available. Prints "AJ6JP <item> <json>".

function mark(item, value) {
    console.log('AJ6JP ' + item + ' ' + JSON.stringify(value));
}

function attempt(item, fn) {
    try {
        mark(item, ['ok', fn()]);
    } catch (e) {
        mark(item, ['throws', String(e && e.message || e)]);
    }
}

// U+6C49, U+56FD, U+4E2D: the three characters of the cases below.
var HAN = 27721, GUO = 22269, ZHONG = 20013;

attempt('typeof', function () {
    return typeof net.sourceforge.pinyin4j.PinyinHelper;
});
attempt('direct-call', function () {
    return String(net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(HAN)[0]);
});
attempt('packages-call', function () {
    return String(Packages.net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(GUO)[0]);
});
attempt('import-class', function () {
    importClass(net.sourceforge.pinyin4j.PinyinHelper);
    return String(PinyinHelper.toHanyuPinyinStringArray(ZHONG)[0]);
});
attempt('format', function () {
    importPackage(net.sourceforge.pinyin4j.format);
    var format = new HanyuPinyinOutputFormat();
    format.setToneType(HanyuPinyinToneType.WITH_TONE_MARK);
    format.setVCharType(HanyuPinyinVCharType.WITH_U_UNICODE);
    format.setCaseType(HanyuPinyinCaseType.UPPERCASE);
    return String(net.sourceforge.pinyin4j.PinyinHelper.toHanYuPinyinString(String.fromCharCode(ZHONG, GUO), format, ' ', true));
});
attempt('checked-exception', function () {
    var format = new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat();
    format.setToneType(net.sourceforge.pinyin4j.format.HanyuPinyinToneType.WITH_TONE_MARK);
    format.setVCharType(net.sourceforge.pinyin4j.format.HanyuPinyinVCharType.WITH_V);
    try {
        net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(HAN, format);
        return 'no throw';
    } catch (e) {
        return String(e.javaException ? e.javaException.getClass().getName() : e);
    }
});
attempt('class-loader', function () {
    var loader = String(new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat().getClass().getClassLoader());
    return [loader.indexOf('dalvik.system.PathClassLoader') === 0, loader.indexOf('io.github.supermonster003.autojs6.plugin.pinyin4j') >= 0];
});
attempt('module', function () {
    return String(pinyin4j.of(String.fromCharCode(HAN)));
});
