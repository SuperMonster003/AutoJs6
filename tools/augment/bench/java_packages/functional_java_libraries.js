// Java direct access (core/plugin/javapackage): the classes of org.apache.commons.lang3, org.apache.commons.io and
// com.fasterxml.jackson from the Java Libraries plugin, used as before AutoJs6 6.8.0.
// Run by tools/augment/device_java_packages_check.py with the plugin available. Prints "AJ6JP <item> <json>".
// Values are compared as strings, so a Java Boolean or Integer reads the same however Rhino wraps it.

var PLUGIN = 'io.github.supermonster003.autojs6.plugin.java.libraries';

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

// The base.apk of the installed plugin; a class loaded from it names this path in its PathClassLoader.
function pluginApk() {
    return String(context.getPackageManager().getApplicationInfo(PLUGIN, 0).sourceDir);
}

function fromPlugin(clazz) {
    var loader = String(clazz.getClassLoader());
    return [loader.indexOf('dalvik.system.PathClassLoader') === 0, loader.indexOf(pluginApk()) >= 0];
}

attempt('typeof', function () {
    return [typeof org.apache.commons.lang3.StringUtils, typeof org.apache.commons.io.IOUtils, typeof com.fasterxml.jackson.databind.ObjectMapper];
});
attempt('lang3-is-blank', function () {
    var StringUtils = org.apache.commons.lang3.StringUtils;
    return [String(StringUtils.isBlank('  ')), String(StringUtils.isBlank('a')), String(StringUtils.isBlank(null))];
});
attempt('lang3-abbreviate', function () {
    importClass(org.apache.commons.lang3.StringUtils);
    return String(StringUtils.abbreviate('abcdefgh', 6));
});
attempt('io-to-string', function () {
    var bytes = new java.lang.String('hello io').getBytes('UTF-8');
    return String(org.apache.commons.io.IOUtils.toString(new java.io.ByteArrayInputStream(bytes), 'UTF-8'));
});
attempt('io-filename', function () {
    return String(Packages.org.apache.commons.io.FilenameUtils.getExtension('a/b.tar.gz'));
});
attempt('io-file-utils', function () {
    var FileUtils = org.apache.commons.io.FileUtils;
    var file = new java.io.File(context.getCacheDir(), 'aj6-jl-check.txt');
    try {
        FileUtils.writeStringToFile(file, 'x1', 'UTF-8');
        return String(FileUtils.readFileToString(file, 'UTF-8'));
    } finally {
        file['delete']();
    }
});
attempt('jackson-write', function () {
    importPackage(com.fasterxml.jackson.databind);
    var map = new java.util.LinkedHashMap();
    map.put('name', 'aj6');
    map.put('ok', java.lang.Boolean.TRUE);
    return String(new ObjectMapper().writeValueAsString(map));
});
attempt('jackson-tree', function () {
    var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree('{"a":[1,2,3],"b":{"c":"d"}}');
    return [String(node.get('a').size()), String(node.path('b').path('c').asText())];
});
attempt('jackson-read', function () {
    var map = new com.fasterxml.jackson.databind.ObjectMapper().readValue('{"k":"v","n":2}', java.util.Map);
    return [String(map.get('k')), String(map.get('n'))];
});
attempt('jackson-core', function () {
    return String(new com.fasterxml.jackson.core.JsonFactory().getFormatName());
});
attempt('jackson-annotation', function () {
    return typeof com.fasterxml.jackson.annotation.JsonProperty;
});
attempt('lang3-loader', function () {
    return fromPlugin(new org.apache.commons.lang3.mutable.MutableInt(1).getClass());
});
attempt('io-loader', function () {
    return fromPlugin(new org.apache.commons.io.output.StringBuilderWriter().getClass());
});
attempt('jackson-loader', function () {
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var core = mapper.getFactory().getClass();
    return fromPlugin(mapper.getClass()).concat([String(core.getClassLoader().equals(mapper.getClass().getClassLoader())) === 'true']);
});
