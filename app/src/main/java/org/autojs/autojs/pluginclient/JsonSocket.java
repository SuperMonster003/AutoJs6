package org.autojs.autojs.pluginclient;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.Pair;
import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.subjects.PublishSubject;
import io.reactivex.subjects.Subject;
import okio.ByteString;
import org.autojs.autojs.runtime.api.Device;
import org.autojs.autojs.tool.MapBuilder;
import org.autojs.autojs6.BuildConfig;
import org.autojs.autojs6.R;
import org.mozilla.javascript.NativeObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.nio.charset.StandardCharsets.UTF_8;

abstract public class JsonSocket extends Socket implements DevDebugTunnels.Peer, RemoteScriptLifecycle.Peer {

    public static final int HEADER_SIZE = 8;
    public static final int HANDSHAKE_TIMEOUT = 6400;

    /**
     * Protocol version spoken by this app. v2 adds ping/pong heartbeat and request/response messages.
     * zh-CN: 应用支持的协议版本. v2 增加 ping/pong 心跳与 request/response 消息.
     */
    public static final int PROTOCOL_VERSION = 2;

    /**
     * Max size of a single frame, used to detect desync early and prevent huge allocations.
     * zh-CN: 单帧最大长度, 用于尽早发现失步并避免超大内存分配.
     */
    public static final int MAX_FRAME_SIZE = 64 * 1024 * 1024;

    /**
     * Heartbeat (details in PeerLiveness): ping after HEARTBEAT_INTERVAL without a whole message, treat as dead after
     * HEARTBEAT_TIMEOUT without a byte; while a frame arrives, ping every RECEIVING_PING_INTERVAL as well.
     * zh-CN: 心跳 (细节见 PeerLiveness): HEARTBEAT_INTERVAL 内没有完整消息则发送 ping, HEARTBEAT_TIMEOUT 内没有任何字节则判定连接失效;
     * 接收一帧的途中另外每 RECEIVING_PING_INTERVAL 发送一次 ping.
     */
    public static final long HEARTBEAT_INTERVAL = 20_000L;
    public static final long HEARTBEAT_TIMEOUT = 60_000L;
    public static final long RECEIVING_PING_INTERVAL = 5_000L;

    /**
     * Max pending outbound messages per connection; exceeding it means the peer is not reading.
     * zh-CN: 每个连接的最大待发送消息数, 超出即认为对端已停止读取.
     */
    private static final int MAX_PENDING_WRITES = 4096;

    public static final String TYPE_HELLO = DevPluginService.TYPE_HELLO;
    public static final String TYPE_COMMAND = DevPluginService.TYPE_COMMAND;
    public static final String TYPE_BYTES_COMMAND = DevPluginService.TYPE_BYTES_COMMAND;
    public static final String TYPE_PING = DevPluginService.TYPE_PING;
    public static final String TYPE_PONG = DevPluginService.TYPE_PONG;
    public static final String TYPE_REQUEST = DevPluginService.TYPE_REQUEST;
    public static final String TYPE_RESPONSE = DevPluginService.TYPE_RESPONSE;
    public static final String TYPE_BYE = DevPluginService.TYPE_BYE;
    /** A 3-Probe Debugger tunnel frame (P2.4, docs/dev/debug-adapter-protocol-v1.md). zh-CN: 3-Probe Debugger 隧道帧 (P2.4). */
    public static final String TYPE_DAP = DevPluginService.TYPE_DAP;
    /** A script lifecycle event (`script.lifecycle`). zh-CN: 脚本生命周期事件 (`script.lifecycle`). */
    public static final String TYPE_SCRIPT = DevPluginService.TYPE_SCRIPT;

    /** `bye` reason: the person explicitly disconnected; the peer must not reconnect automatically. zh-CN: 用户显式断开, 对端不得自动重连. */
    public static final String BYE_REASON_USER = "user";
    /** `bye` reason: the app or extension is shutting down; reconnecting later is fine. zh-CN: 应用或插件正在退出, 稍后可重连. */
    public static final String BYE_REASON_SHUTDOWN = "shutdown";
    public static final String BYE_REASON_RESTART = "restart";
    public static final String BYE_REASON_REPLACED = "replaced";

    /** Capabilities announced in our hello; the extension (1.1.0+) reads them. zh-CN: 在 hello 中声明的能力, 插件 (1.1.0+) 据此判断. */
    public static final String FEATURE_HEARTBEAT = "heartbeat";
    public static final String FEATURE_REQUEST = "request";
    public static final String FEATURE_FS = "fs";
    public static final String FEATURE_BYE = "bye";
    /** `fs.read` accepts offset/length and `fs.write` accepts append (chunked transfer). zh-CN: 支持分块读写. */
    public static final String FEATURE_FS_CHUNKED = "fs.chunked";
    /** Understands the extension's `pending` hello and sends `qr_token` (pairing). zh-CN: 支持配对确认与二维码令牌. */
    public static final String FEATURE_PAIRING = "pairing";
    /**
     * Reports the start and end of the scripts the peer's commands started (`script` frames, `script.list`), when the peer
     * declared it too (host 6.8.1+, JetBrains plugin roadmap P7.4).
     * zh-CN: 对端也声明时, 报告由对端命令启动的脚本的开始与结束 (`script` 帧, `script.list`) (宿主 6.8.1+, JetBrains 插件路线图 P7.4).
     */
    public static final String FEATURE_SCRIPT_LIFECYCLE = "script.lifecycle";
    public static final String[] FEATURES = { FEATURE_HEARTBEAT, FEATURE_REQUEST, FEATURE_FS, FEATURE_BYE, FEATURE_FS_CHUNKED, FEATURE_PAIRING, FEATURE_SCRIPT_LIFECYCLE };

    protected static final HashMap<String, Bytes> sBytes = new HashMap<>();
    protected static final HashMap<String, JsonObject> sRequiredBytesCommands = new HashMap<>();

    private static final String TAG = "JsonSocket";

    public final android.os.Handler mHandler = new Handler(Looper.getMainLooper());

    // Serialize writes to prevent interleaving between threads.
    // zh-CN: 串行化写入, 避免多线程导致帧交错.
    private final Object mWriteLock = new Object();

    private final Context mContext;
    private final DevPluginService mService;

    private final ExecutorService executorService = Executors.newSingleThreadExecutor();

    // One bounded single-thread writer per connection so that a stalled peer cannot block
    // the global log fan-out or other connections.
    // zh-CN: 每个连接独立的有界单线程写入器, 使停滞的对端无法阻塞全局日志分发或其他连接.
    private final ThreadPoolExecutor mWriteExecutor = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(MAX_PENDING_WRITES));

    private final AtomicBoolean mWriteFailureReported = new AtomicBoolean(false);

    private PublishSubject<JsonElement> mJsonElementPublishSubject;
    private PublishSubject<Bytes> mBytesPublishSubject;

    private volatile int mPeerProtocolVersion = 1;
    private volatile long mLastInboundAt = System.currentTimeMillis();
    private volatile boolean mHeartbeatStarted = false;

    private final PeerLiveness mLiveness = new PeerLiveness(
            HEARTBEAT_INTERVAL, HEARTBEAT_TIMEOUT, RECEIVING_PING_INTERVAL, SystemClock::elapsedRealtime);

    // Peer metadata from its hello (extension 1.1.0+ sends name/platform) and the reason of its `bye`, if any.
    // zh-CN: 对端 hello 中的元数据 (插件 1.1.0+ 携带 name/platform) 及其 `bye` 原因 (如有).
    @Nullable
    private volatile String mPeerName;
    @Nullable
    private volatile String mPeerExtensionVersion;
    @Nullable
    private volatile String mPeerPlatform;
    // Client type, version and IDE name from the hello (`client` / `clientVersion` / `ide`, host 6.8.1+).
    // zh-CN: hello 中的客户端类型, 版本与 IDE 名称 (`client` / `clientVersion` / `ide`, 宿主 6.8.1+).
    @NonNull
    private volatile DevClientIdentity mPeerIdentity = DevClientIdentity.UNKNOWN;
    // Capabilities the peer declared in its hello (`features`). zh-CN: 对端在 hello 中声明的能力 (`features`).
    @NonNull
    private volatile Set<String> mPeerFeatures = Collections.emptySet();
    @Nullable
    private volatile String mPeerByeReason;
    private volatile long mPeerHelloAt = 0L;
    private volatile boolean mByeSent = false;

    private final Runnable mHeartbeatRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isSocketReady()) {
                return;
            }
            PeerLiveness.Check check = mLiveness.check();
            if (check.lostAfterMillis != null) {
                long idle = check.lostAfterMillis;
                Log.w(TAG, "heartbeat timed out after " + idle + " ms");
                onSocketError(new SocketTimeoutException("Heartbeat timed out after " + idle + " ms"));
                return;
            }
            if (check.ping != null) {
                writePing(check.ping);
            }
            mHandler.postDelayed(this, check.nextMillis);
        }
    };

    public JsonSocket(DevPluginService service) {
        mService = service;
        mContext = service.getContext();
    }

    private static void readFully(InputStream in, byte[] buffer, int offset, int length) throws IOException {
        int read;
        int total = 0;
        while (total < length) {
            read = in.read(buffer, offset + total, length - total);
            if (read < 0) {
                throw new IOException("Stream ended unexpectedly");
            }
            total += read;
        }
    }

    public <E> E getLast(Collection<E> c) {
        E last = null;
        for (E e : c) last = e;
        return last;
    }

    protected Context getContext() {
        return mContext;
    }

    protected DevPluginService getService() {
        return mService;
    }

    /** Protocol version announced by the peer in its hello (1 for legacy extensions). zh-CN: 对端在 hello 中声明的协议版本. */
    public int getPeerProtocolVersion() {
        return mPeerProtocolVersion;
    }

    public boolean isPeerProtocolV2() {
        return mPeerProtocolVersion >= 2;
    }

    @Nullable
    public String getPeerName() {
        return mPeerName;
    }

    @Nullable
    public String getPeerExtensionVersion() {
        return mPeerExtensionVersion;
    }

    @Nullable
    public String getPeerPlatform() {
        return mPeerPlatform;
    }

    /** Client type, versions and IDE name of the peer ([DevClientIdentity.UNKNOWN] before its hello). zh-CN: 对端的客户端类型, 版本与 IDE 名称 (收到 hello 之前为 UNKNOWN). */
    @NonNull
    public DevClientIdentity getPeerIdentity() {
        return mPeerIdentity;
    }

    /** Whether the peer declared [feature] in its hello. zh-CN: 对端是否在 hello 中声明了 [feature]. */
    public boolean hasPeerFeature(@NonNull String feature) {
        return mPeerFeatures.contains(feature);
    }

    @Override
    public boolean acceptsScriptLifecycle() {
        return hasPeerFeature(FEATURE_SCRIPT_LIFECYCLE);
    }

    /** Write a `script` lifecycle event (P7.4) while the connection is open. zh-CN: 连接打开时写入 `script` 生命周期事件 (P7.4). */
    @AnyThread
    @Override
    public void writeScriptEvent(@NonNull JsonObject data) {
        if (isSocketReady()) {
            writeData(TYPE_SCRIPT, data);
        }
    }

    /** Reason of the peer's `bye`, or null when the peer never said goodbye. zh-CN: 对端 `bye` 的原因, 未收到则为 null. */
    @Nullable
    public String getPeerByeReason() {
        return mPeerByeReason;
    }

    /** Whether the peer explicitly asked us not to reconnect. zh-CN: 对端是否明确要求不要重连. */
    public boolean isClosedByPeerUser() {
        return BYE_REASON_USER.equals(mPeerByeReason);
    }

    /** Time the peer's hello was processed (0 before the handshake). zh-CN: 处理对端 hello 的时间 (握手前为 0). */
    public long getPeerHelloAt() {
        return mPeerHelloAt;
    }

    /** Time of the last received byte. zh-CN: 最近一次收到字节的时间. */
    public long getLastInboundAt() {
        return mLastInboundAt;
    }

    /** `host:port` of the peer, or null when there is no socket. zh-CN: 对端地址, 无 socket 时为 null. */
    @Nullable
    public String getRemoteAddressText() {
        Socket socket = getSocket();
        if (socket == null || socket.getInetAddress() == null) {
            return null;
        }
        return socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
    }

    public abstract void switchOff() throws IOException;

    public abstract boolean isSocketReady();

    public abstract Socket getSocket();

    public abstract JsonSocket setSocket(Socket socket);

    public abstract JsonSocket monitorMessage();

    @SuppressWarnings("ResultOfMethodCallIgnored")
    @SuppressLint("CheckResult")
    public JsonSocket subscribeMessage() {
        mJsonElementPublishSubject = PublishSubject.create();
        mJsonElementPublishSubject
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::onSocketData, this::onSocketError);

        mBytesPublishSubject = PublishSubject.create();
        mBytesPublishSubject
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::onSocketData, this::onSocketError);

        return this;
    }

    protected abstract void onSocketError(Throwable e);

    protected abstract void onSocketData(Bytes bytes);

    protected abstract void onSocketData(JsonElement element);

    public abstract JsonSocket setStateConnected();

    public void sayHello() {
        MapBuilder<String, Object> builder = new MapBuilder<String, Object>()
                .put("device_name", Build.BRAND + " " + Build.MODEL)
                .put("app_version", BuildConfig.VERSION_NAME)
                .put("app_version_code", BuildConfig.VERSION_CODE)
                .put("device_id", new Device(mContext).getAndroidId())
                .put("protocol_version", PROTOCOL_VERSION)
                .put("features", featuresJson());
        String qrToken = getQrToken();
        if (qrToken != null && !qrToken.isEmpty()) {
            // One-time token from the connection QR code; the extension trusts this device without asking.
            // zh-CN: 来自连接二维码的一次性令牌; 插件据此直接信任本设备而不再询问.
            builder.put("qr_token", qrToken);
        }
        writeMap(TYPE_HELLO, builder.build());
    }

    public static JsonArray featuresJson() {
        JsonArray array = new JsonArray();
        for (String feature : FEATURES) {
            array.add(feature);
        }
        // DAP tunnels and debug requests when this build has remote debugging (not in packaged apps).
        // zh-CN: 本构建有远程调试时 (打包应用没有) 声明 DAP 隧道与调试请求.
        if (DevDebugConnections.isSupported()) {
            array.add(DevDebugConnections.FEATURE_DAP);
        }
        return array;
    }

    /** Token to include in the next hello, if any (client mode after a QR scan). zh-CN: 下次 hello 携带的令牌 (客户端模式扫码后). */
    @Nullable
    protected String getQrToken() {
        return null;
    }

    @SuppressWarnings("unused")
    public void sendCommand(String commandName) {
        sendCommand(commandName, null);
    }

    public void sendCommand(String commandName, @Nullable NativeObject jsObject) {
        MapBuilder<String, Object> builder = new MapBuilder<String, Object>()
                .put("\u00a0cmd\u00a0", commandName);
        if (jsObject != null) {
            for (Map.Entry<Object, Object> entry : jsObject.entrySet()) {
                builder.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        writeMap(TYPE_COMMAND, builder.build());
    }

    /** Bytes arrived; the frame they belong to may still be incomplete. zh-CN: 收到字节; 所属的帧可能还不完整. */
    private void onBytesReceived() {
        mLastInboundAt = System.currentTimeMillis();
        PeerLiveness.Ping ping = mLiveness.onReceived();
        if (ping != null) {
            writePing(ping);
        }
    }

    public void onMessage(String text) {
        mLiveness.onMessage();
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "onMessage: text = " + abbreviate(text));
        }
        dispatchJson(text);
    }

    public void onMessage(ByteString bytes) {
        mLiveness.onMessage();
        // Never stringify the payload here: a project archive can be tens of megabytes (OOM).
        // zh-CN: 切勿在此将载荷转为字符串: 项目归档可能达数十 MB (会导致 OOM).
        Log.d(TAG, "onMessage: bytes length = " + bytes.size() + ", md5 hex = " + bytes.md5().hex());

        /* private void onSocketData(Bytes bytes) */
        if (mBytesPublishSubject != null) {
            mBytesPublishSubject.onNext(new Bytes(bytes.md5().hex(), bytes));
        }
    }

    private static String abbreviate(String s) {
        return s.length() > 512 ? s.substring(0, 512) + "... (" + s.length() + " chars)" : s;
    }

    /**
     * Record the peer's protocol version from its hello and start the heartbeat when supported.
     * zh-CN: 从对端 hello 记录协议版本, 若支持则启动心跳.
     */
    protected void onPeerHello(@NonNull JsonObject message) {
        JsonElement data = message.get("data");
        if (data != null && data.isJsonObject()) {
            JsonObject obj = data.getAsJsonObject();
            JsonElement version = obj.get("protocolVersion");
            if (version != null && version.isJsonPrimitive()) {
                try {
                    mPeerProtocolVersion = version.getAsInt();
                } catch (Exception e) {
                    mPeerProtocolVersion = 1;
                }
            }
            mPeerName = optString(obj, "name");
            mPeerExtensionVersion = optString(obj, "extensionVersion");
            mPeerPlatform = optString(obj, "platform");
            mPeerIdentity = DevClientIdentity.fromHelloData(obj);
            mPeerFeatures = featuresOf(obj.get("features"));
        }
        mPeerHelloAt = System.currentTimeMillis();
        Log.i(TAG, "peer protocol version: " + mPeerProtocolVersion + ", name: " + mPeerName + ", extension: " + mPeerExtensionVersion + ", client: " + mPeerIdentity + ", features: " + mPeerFeatures);
        if (isPeerProtocolV2()) {
            startHeartbeat();
        }
    }

    /** The string items of a `features` array; anything else is ignored. zh-CN: `features` 数组中的字符串项; 其他内容忽略. */
    @NonNull
    static Set<String> featuresOf(@Nullable JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return Collections.emptySet();
        }
        Set<String> features = new HashSet<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item != null && item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
                features.add(item.getAsString());
            }
        }
        return Collections.unmodifiableSet(features);
    }

    @Nullable
    private static String optString(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement element = obj.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        try {
            String value = element.getAsString();
            return value == null || value.isEmpty() ? null : value;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Called (on the main thread) when the peer announced an intentional close with `bye`; the socket usually
     * reaches end-of-stream right after. Subclasses decide whether the close is "normal" or worth reconnecting.
     * zh-CN: 对端以 `bye` 宣告主动关闭时 (主线程) 调用, 随后通常读到流结束. 由子类决定视为正常关闭还是需要重连.
     */
    protected void onPeerBye(@NonNull String reason) {
        Log.i(TAG, "peer said bye: " + reason);
    }

    /**
     * Announce an intentional close to a v2 peer, then run `onDone` on the main thread once the frame has been
     * handed to the socket (or immediately when nothing can be sent). Callers close the socket in `onDone`.
     * zh-CN: 向 v2 对端宣告主动关闭, 帧写出后 (或无法发送时立即) 在主线程执行 `onDone`. 调用方在 `onDone` 中关闭 socket.
     */
    @AnyThread
    public void sayBye(@NonNull String reason, @Nullable Runnable onDone) {
        Runnable done = () -> {
            if (onDone != null) {
                mHandler.post(onDone);
            }
        };
        // Check the raw socket rather than isSocketReady(): the client marks itself "switched off" before
        // announcing the close, which makes isSocketReady() false while the socket can still write.
        // zh-CN: 检查底层 socket 而非 isSocketReady(): 客户端在宣告关闭前已标记为 "switched off",
        // 此时 isSocketReady() 为 false, 但 socket 仍可写出.
        Socket socket = getSocket();
        boolean canWrite = socket != null && socket.isConnected() && !socket.isClosed() && !socket.isOutputShutdown();
        if (mByeSent || !isPeerProtocolV2() || !canWrite) {
            done.run();
            return;
        }
        mByeSent = true;
        JsonObject data = new JsonObject();
        data.addProperty("reason", reason);
        JsonObject json = new JsonObject();
        json.addProperty("type", TYPE_BYE);
        json.add("data", data);
        byte[] payload = getJsonBytes(json.toString());
        try {
            mWriteExecutor.execute(() -> {
                try {
                    writeFrame(getSocket(), payload, Type.JSON);
                } catch (IOException e) {
                    Log.w(TAG, "failed to send bye: " + e.getMessage());
                }
                done.run();
            });
        } catch (RejectedExecutionException e) {
            done.run();
        }
    }

    private void startHeartbeat() {
        if (mHeartbeatStarted) {
            return;
        }
        mHeartbeatStarted = true;
        mLiveness.start();
        mHandler.removeCallbacks(mHeartbeatRunnable);
        mHandler.postDelayed(mHeartbeatRunnable, HEARTBEAT_INTERVAL);
    }

    private void stopHeartbeat() {
        mHeartbeatStarted = false;
        mHandler.removeCallbacks(mHeartbeatRunnable);
    }

    /**
     * Handle protocol-level messages shared by client and server sockets (ping, pong, request).
     * Returns true when the message was consumed.
     * zh-CN: 处理客户端与服务端共用的协议级消息 (ping, pong, request). 已消费时返回 true.
     */
    protected boolean handleProtocolMessage(@NonNull String type, @NonNull JsonObject message) {
        switch (type) {
            case TYPE_PING: {
                JsonElement data = message.get("data");
                writeData(TYPE_PONG, data != null && data.isJsonObject() ? data.getAsJsonObject() : new JsonObject());
                return true;
            }
            case TYPE_PONG:
                return true;
            case TYPE_REQUEST:
                mService.getRequestHandler().handle(this, message);
                return true;
            case TYPE_RESPONSE:
                return true;
            case TYPE_DAP:
                DevDebugConnections.onDapFrame(mContext, this, message);
                return true;
            case TYPE_BYE: {
                JsonElement data = message.get("data");
                String reason = data != null && data.isJsonObject() ? optString(data.getAsJsonObject(), "reason") : null;
                mPeerByeReason = reason == null ? "unknown" : reason;
                onPeerBye(mPeerByeReason);
                return true;
            }
            default:
                return false;
        }
    }

    /** Write a successful response to a request (protocol v2). zh-CN: 写入请求的成功响应 (协议 v2). */
    @AnyThread
    public void writeResponse(@Nullable JsonElement id, @Nullable JsonElement result) {
        JsonObject data = new JsonObject();
        data.addProperty("ok", true);
        data.add("result", result == null ? new JsonObject() : result);
        writeEnvelope(TYPE_RESPONSE, id, data);
    }

    /** Write an error response to a request (protocol v2). zh-CN: 写入请求的错误响应 (协议 v2). */
    @AnyThread
    public void writeErrorResponse(@Nullable JsonElement id, @NonNull String error) {
        JsonObject data = new JsonObject();
        data.addProperty("ok", false);
        data.addProperty("error", error);
        writeEnvelope(TYPE_RESPONSE, id, data);
    }

    @SuppressWarnings("SameParameterValue")
    private void writeMap(String type, Map<String, ?> map) {
        JsonObject data = new JsonObject();
        for (Map.Entry<String, ?> entry : map.entrySet()) {
            addProperty(entry, data);
        }
        writeData(type, data);
    }

    private void addProperty(Map.Entry<String, ?> entry, JsonObject data) {
        Object value = entry.getValue();
        String key = entry.getKey();
        if (value instanceof String) {
            data.addProperty(key, (String) value);
        } else if (value instanceof Character) {
            data.addProperty(key, (Character) value);
        } else if (value instanceof Number) {
            data.addProperty(key, (Number) value);
        } else if (value instanceof Boolean) {
            data.addProperty(key, (Boolean) value);
        } else if (value instanceof JsonElement) {
            data.add(key, (JsonElement) value);
        } else {
            throw new IllegalArgumentException(mContext.getString(R.string.error_put_value_into_json, value));
        }
    }

    @SuppressWarnings("SameParameterValue")
    @AnyThread
    public void writePair(String type, Pair<String, String> pair) {
        JsonObject data = new JsonObject();
        data.addProperty(pair.first, pair.second);
        writeData(type, data);
    }

    @AnyThread
    public void writeLog(String log) {
        if (isSocketReady()) {
            writePair("log", new Pair<>("log", log));
        }
    }

    private void writeData(String type, JsonObject data) {
        writeEnvelope(type, null, data);
    }

    private void writePing(@NonNull PeerLiveness.Ping ping) {
        JsonObject data = new JsonObject();
        data.addProperty("ts", System.currentTimeMillis());
        JsonObject json = new JsonObject();
        json.addProperty("type", TYPE_PING);
        json.add("data", data);
        writeMessage(json, true, () -> mLiveness.onWritten(ping));
    }

    /**
     * Write a `dap` tunnel frame (P2.4); debug logs carry its kind and size, never the DAP message.
     * zh-CN: 写入 `dap` 隧道帧 (P2.4); 调试日志只记录种类与大小, 不记录 DAP 消息.
     */
    @AnyThread
    @Override
    public void writeDapFrame(@NonNull DevDapFrame frame) {
        JsonObject data = new JsonObject();
        data.addProperty("kind", frame.getKind());
        if (frame.getPayload() != null) {
            data.addProperty("payload", frame.getPayload());
        }
        if (frame.getErrorCode() != null) {
            data.addProperty("errorCode", frame.getErrorCode());
        }
        if (frame.getErrorMessage() != null) {
            data.addProperty("errorMessage", frame.getErrorMessage());
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", TYPE_DAP);
        json.add("data", data);
        writeMessage(json, false, null);
    }

    @Nullable
    @Override
    public String dapPeerName() {
        return getPeerName();
    }

    /**
     * The IP address of the computer at the other end, for 3-Probe Debugger's Node.js relay (Q137 A); a loopback address
     * when the connection came over adb forward.
     * zh-CN: 对端电脑的 IP 地址, 供 3-Probe Debugger 的 Node.js 中继使用 (Q137 A); 经 adb forward 来的连接为回环地址.
     */
    @Nullable
    @Override
    public String dapPeerAddress() {
        Socket socket = getSocket();
        return socket == null ? null : DevDebugTunnels.addressText(socket.getInetAddress());
    }

    private void writeEnvelope(String type, @Nullable JsonElement id, JsonObject data) {
        JsonObject json = new JsonObject();
        if (id != null) {
            json.add("id", id);
        }
        json.addProperty("type", type);
        json.add("data", data);

        writeMessage(json);
    }

    /**
     * Enqueue a JSON frame on this connection's writer. Never blocks the caller.
     * zh-CN: 将 JSON 帧放入本连接的写入队列, 不阻塞调用方.
     */
    private void writeMessage(JsonElement element) {
        writeMessage(element, true, null);
    }

    private void writeMessage(JsonElement element, boolean logContent, @Nullable Runnable onWritten) {
        String json = element.toString();
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "writeMessage: length = " + json.length() + (logContent ? ", json = " + abbreviate(json) : ""));
        }
        byte[] payload = getJsonBytes(json);
        try {
            mWriteExecutor.execute(() -> {
                try {
                    writeFrame(getSocket(), payload, Type.JSON);
                    if (onWritten != null) {
                        onWritten.run();
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                    // Fail fast on write errors to avoid half-dead connections.
                    // zh-CN: 写入出错时快速失败, 避免连接处于"半死不活"状态.
                    reportWriteFailure(e);
                }
            });
        } catch (RejectedExecutionException e) {
            // Queue full or writer shut down: the peer stopped reading, drop the connection.
            // zh-CN: 队列已满或写入器已关闭: 对端已停止读取, 断开连接.
            if (!mWriteExecutor.isShutdown()) {
                reportWriteFailure(new IOException("Outbound queue overflow (" + MAX_PENDING_WRITES + " pending frames)"));
            }
        }
    }

    private void reportWriteFailure(IOException e) {
        if (mWriteFailureReported.compareAndSet(false, true)) {
            mHandler.post(() -> onSocketError(e));
        }
    }

    private void writeFrame(Socket socket, byte[] payload, int messageType) throws IOException {
        if (socket != null && !socket.isClosed()) {
            byte[] headerBytes = getHeaderBytes(new int[]{payload.length, messageType});

            synchronized (mWriteLock) {
                OutputStream os = new PeerLiveness.Output(socket.getOutputStream(), mLiveness::onTaken);
                BufferedOutputStream writer = new BufferedOutputStream(os);

                writer.write(headerBytes);
                writer.write(payload);
                writer.flush();
            }
        }
    }

    /**
     * Release per-connection resources (writer, heartbeat). Safe to call multiple times.
     * zh-CN: 释放连接级资源 (写入器, 心跳). 可重复调用.
     */
    protected void releaseResources() {
        stopHeartbeat();
        mWriteExecutor.shutdownNow();
        // The connection's debug tunnel and automatic start end with it (P2.4). zh-CN: 连接的调试隧道与自动开启随之结束 (P2.4).
        DevDebugConnections.onConnectionClosed(mContext, this);
        // Scripts it started are no longer reported to it (P7.4). zh-CN: 不再向它报告其启动的脚本 (P7.4).
        mService.getResponseHandler().onConnectionClosed(this);
    }

    public void monitorMessage(Socket socket, JsonSocket jsonSocket) {

        // @Caution by SuperMonster003 on May 30, 2023.
        //  ! DO NOT use BufferedReader#readLine as it doesn't distinguish U+000A (\n) and U+000D (\r),
        //  ! which makes MD5 not matching the one from Node.js .
        //  ! zh-CN:
        //  ! 不要使用 BufferedReader 的 readLine 方法,
        //  ! 因为它不能区分换行符 \n (U+000A) 和回车符 \r (U+000D),
        //  ! 这将导致产生的 MD5 散列值与在 Node.js 环境中得到的 MD5 散列值不匹配.

        try {
            // Detect dead peers at the TCP level and avoid Nagle delays for small frames.
            // zh-CN: 在 TCP 层检测失效对端, 并避免小帧的 Nagle 延迟.
            socket.setKeepAlive(true);
            socket.setTcpNoDelay(true);
            socket.setSendBufferSize(PeerLiveness.SEND_BUFFER_BYTES);
        } catch (Exception e) {
            e.printStackTrace();
        }

        executorService.execute(() -> {
            // Use byte stream to read framed binary protocol reliably.
            // zh-CN: 使用字节流读取分帧二进制协议, 提升可靠性.
            try (InputStream inputStream = socket.getInputStream();
                 BufferedInputStream bis = new BufferedInputStream(new PeerLiveness.Input(inputStream, this::onBytesReceived))
            ) {
                Log.d(TAG, "bufferedReader is reading...");

                byte[] header = new byte[HEADER_SIZE];

                while (!socket.isClosed()) {
                    readFully(bis, header, 0, HEADER_SIZE);

                    ByteBuffer hb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN);
                    int dataSize = hb.getInt();
                    int dataType = hb.getInt();

                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Data length from header: " + dataSize + ", type: " + dataType);
                    }

                    if (dataSize < 0 || dataSize > MAX_FRAME_SIZE) {
                        throw new IOException("Invalid data length: " + dataSize);
                    }
                    if (dataType != Type.JSON && dataType != Type.BYTES) {
                        throw new IOException("Unknown data type: " + dataType);
                    }

                    byte[] payload = new byte[dataSize];
                    readFully(bis, payload, 0, dataSize);

                    if (dataType == Type.JSON) {
                        onMessage(new String(payload, UTF_8));
                    } else {
                        onMessage(ByteString.of(payload));
                    }
                }
            } catch (IOException e) {
                e.printStackTrace();
                // Treat "Socket closed" as a normal shutdown path.
                // zh-CN: 将 "Socket closed" 视为正常关闭流程.
                String message = e.getMessage();
                if (message != null && message.toLowerCase(Locale.ROOT).contains("socket closed")) {
                    return;
                }

                // End-of-stream after the peer's `bye` is the announced close, not an error.
                // zh-CN: 对端发送 `bye` 后读到流结束属于已宣告的关闭, 并非错误.
                if (mPeerByeReason != null || mByeSent) {
                    return;
                }

                // Treat "Stream ended unexpectedly" as error unless user requested normal close.
                // zh-CN: 除非用户主动正常关闭, 否则将 "Stream ended unexpectedly" 视为错误.
                if (message != null && message.toLowerCase(Locale.ROOT).contains("stream ended unexpectedly")) {
                    boolean isNormallyClosed = false;
                    try {
                        if (jsonSocket instanceof JsonSocketClient) {
                            isNormallyClosed = ((JsonSocketClient) jsonSocket).isSwitchedOff();
                        }
                    } catch (Throwable ignored) {
                        /* Ignored. */
                    }
                    if (isNormallyClosed) {
                        return;
                    }
                }

                mHandler.post(() -> onSocketError(e));
            } finally {
                if (jsonSocket instanceof JsonSocketClient) {
                    // Release the socket without touching the "normally closed" flag: only an explicit user action
                    // may set it, otherwise a crashed extension would disable auto reconnect (roadmap 3.9).
                    // Posted behind the error above so that the error state is published first; a synchronous close
                    // here would publish a clean DISCONNECTED and the reconnector would stay idle.
                    // zh-CN: 仅释放 socket, 不改动 "正常关闭" 标记: 该标记只能由用户显式操作设置,
                    // 否则插件崩溃会导致自动重连被禁用 (roadmap 3.9).
                    // 排在上面的错误之后投递, 使错误状态先发布; 若在此同步关闭, 会先发布 "正常断开", 重连器便不会工作.
                    mHandler.post(() -> {
                        try {
                            jsonSocket.close();
                        } catch (IOException e) {
                            e.printStackTrace();
                        }
                    });
                }
            }
        });
    }

    protected byte[] charsToBytes(char[] chars, Charset charset) {
        CharBuffer charBuffer = CharBuffer.wrap(chars);
        ByteBuffer byteBuffer = charset.encode(charBuffer);
        byte[] bytes = Arrays.copyOfRange(byteBuffer.array(),
                byteBuffer.position(), byteBuffer.limit());
        Arrays.fill(byteBuffer.array(), (byte) 0); // clear sensitive data
        return bytes;
    }

    public void setState(Subject<DevPluginService.State> cxn, int state) {
        cxn.onNext(new DevPluginService.State(state));
    }

    public void setState(Subject<DevPluginService.State> cxn, int state, Throwable e) {
        cxn.onNext(new DevPluginService.State(state, e));
    }

    private void dispatchJson(String json) {
        try {
            JsonReader reader = new JsonReader(new StringReader(json));
            reader.setLenient(true);
            JsonElement element = JsonParser.parseReader(reader);
            if (mJsonElementPublishSubject != null) {
                mJsonElementPublishSubject.onNext(element);
            }
        } catch (JsonParseException e) {
            e.printStackTrace();
        }
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    @SuppressLint("CheckResult")
    public void handleBytes(JsonObject jsonObject, JsonSocket.Bytes bytes) {
        mService.getResponseHandler()
                .handleBytes(jsonObject, bytes)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(dir -> {
                    jsonObject
                            .get("data")
                            .getAsJsonObject()
                            .add("dir", new JsonPrimitive(dir.getPath()));
                    mService.getResponseHandler().handle(this, jsonObject);
                }, e -> {
                    e.printStackTrace();
                    Log.e(TAG, "failed to handle bytes command: " + e.getMessage());
                    // The extension sends no request id with project bytes, so report the failure as a log line
                    // instead of leaving it waiting silently.
                    // zh-CN: 扩展发来的项目字节不带请求 id, 因此用一行日志回报失败, 而不是让扩展一直无回应.
                    String reason = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                    writeLog(mContext.getString(R.string.error_failed_to_unpack_project_from_client, mPeerIdentity.getDisplayName(), reason));
                });

    }

    private byte[] getJsonBytes(@NonNull String json) {
        return json.getBytes(UTF_8);
    }

    @NonNull
    private byte[] getHeaderBytes(@NonNull int[] data) {
        // byte order is big endian
        // use Buffer#readInt32BE for a socket server in Node.js
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES * data.length);
        for (int i : data) {
            // int, 4 bytes
            buffer.putInt(i);
        }
        return buffer.array();
    }

    public static class Bytes {
        public final String md5;
        public final ByteString byteString;
        public final long timestamp;

        public Bytes(String md5, ByteString byteString) {
            this.md5 = md5;
            this.byteString = byteString;
            this.timestamp = System.currentTimeMillis();
        }
    }

    public static class Type {
        public static int JSON = 1;
        public static int BYTES = 2;
    }

}
