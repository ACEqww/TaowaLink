package com.taowalink.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import net.burningtnt.terracotta.TerracottaAndroidAPI;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.Reader;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns the Terracotta native core: initialization, state polling, log collection,
 * host/guest transitions, and the player identity.
 */
public final class TerracottaManager {
    private static final String TAG = "TaowaLink";
    private static final String PREFS = "taowa";
    private static final String KEY_NAME = "player_name";
    private static final String KEY_VPN_MODE = "vpn_mode";
    private static final String KEY_VPN_PACKAGES = "vpn_packages";
    private static final String DEFAULT_NAME = "陶瓦玩家";
    private static final int MAX_LOGS = 800;

    /** Known Minecraft Java launchers (package names). */
    private static final String[] KNOWN_MINECRAFT_LAUNCHERS = {
            "com.tungsten.fcl",
            "net.kdt.pojavlaunch",
            "org.zelith.launcher",
            "com.movtery.zalithlauncher",
            "com.movtery.zalithlauncher2",
            "git.artdeell.mojo",
            "com.aof.mcinabox",
            "com.ashmeet.pojavlaunch",
            "com.oracle.zenith",
            "com.mio.launcher"
    };

    public static final int LEVEL_INFO = 0;
    public static final int LEVEL_SUCCESS = 1;
    public static final int LEVEL_WARN = 2;
    public static final int LEVEL_ERROR = 3;
    public static final int LEVEL_CORE = 4;

    public static final class LogLine {
        public final long time;
        public final String text;
        public final int level;

        LogLine(long time, String text, int level) {
            this.time = time;
            this.text = text;
            this.level = level;
        }

        public String stamp() {
            return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(time));
        }
    }

    public static final class Profile {
        public String machineId = "";
        public String name = "";
        public String vendor = "";
        public String kind = "";
    }

    public static final class Snapshot {
        public String state = "waiting";
        public long index;
        public String room;
        public String url;
        public String difficulty;
        public int exceptionType = -1;
        public final List<Profile> profiles = new ArrayList<>();

        static Snapshot parse(String json) {
            Snapshot s = new Snapshot();
            try {
                JSONObject o = new JSONObject(json);
                s.state = optString(o, "state");
                if (s.state == null) {
                    s.state = "waiting";
                }
                s.index = o.optLong("index", 0L);
                s.room = optString(o, "room");
                s.url = optString(o, "url");
                s.difficulty = optString(o, "difficulty");
                Object ex = o.opt("exception");
                if (ex instanceof Number) {
                    s.exceptionType = ((Number) ex).intValue();
                } else if (ex instanceof JSONObject) {
                    s.exceptionType = ((JSONObject) ex).optInt("type", 0);
                } else if (ex instanceof String) {
                    try {
                        s.exceptionType = Integer.parseInt((String) ex);
                    } catch (NumberFormatException ignored) {
                        s.exceptionType = 0;
                    }
                }
                JSONArray arr = o.optJSONArray("profiles");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject po = arr.optJSONObject(i);
                        if (po == null) {
                            continue;
                        }
                        Profile p = new Profile();
                        p.machineId = str(po.optString("machine_id", ""));
                        p.name = str(po.optString("name", ""));
                        p.vendor = str(po.optString("vendor", ""));
                        p.kind = str(po.optString("kind", ""));
                        s.profiles.add(p);
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Cannot parse state: " + json, t);
            }
            return s;
        }

        private static String str(String s) {
            return s == null ? "" : s;
        }

        private static String optString(JSONObject o, String key) {
            Object v = o.opt(key);
            if (v == null || v == JSONObject.NULL) {
                return null;
            }
            String s = String.valueOf(v);
            return s.isEmpty() ? null : s;
        }

        public String profileSummary() {
            if (profiles.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            for (Profile p : profiles) {
                if (sb.length() > 0) {
                    sb.append("、");
                }
                String name = p.name.isEmpty() ? p.machineId : p.name;
                sb.append(name);
            }
            return sb.toString();
        }

        public String signature() {
            return state + "#" + index + "#" + room + "#" + url + "#" + difficulty + "#"
                    + exceptionType + "#" + profileSummary();
        }
    }

    public interface Listener {
        void onManagerChanged();

        void onLogAdded(LogLine line);
    }

    private static volatile TerracottaManager instance;

    public static TerracottaManager get(Context context) {
        TerracottaManager local = instance;
        if (local == null) {
            synchronized (TerracottaManager.class) {
                local = instance;
                if (local == null) {
                    local = new TerracottaManager(context.getApplicationContext());
                    instance = local;
                }
            }
        }
        return local;
    }

    private final Context app;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService actionExec = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService stateExec = Executors.newSingleThreadScheduledExecutor();
    private final ScheduledExecutorService logExec = Executors.newSingleThreadScheduledExecutor();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ArrayDeque<LogLine> logs = new ArrayDeque<>();
    private final AtomicBoolean initStarted = new AtomicBoolean(false);

    private volatile boolean initialized;
    private volatile String initError;
    private volatile TerracottaAndroidAPI.Metadata metadata;
    private volatile Snapshot snapshot;
    private volatile String playerName;

    private volatile String lastState;
    private volatile boolean everHadState;
    private volatile int nativeLineCount = -1;
    private volatile String lastStateError;
    private ScheduledFuture<?> pollFuture;

    private TerracottaManager(Context app) {
        this.app = app;
        this.prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_NAME, DEFAULT_NAME);
        this.playerName = (saved == null || saved.trim().isEmpty()) ? DEFAULT_NAME : saved.trim();
        logExec.scheduleWithFixedDelay(() -> {
            if (initialized && !listeners.isEmpty()) {
                readNativeLogs();
            }
        }, 3, 4, TimeUnit.SECONDS);
    }

    // ------------------------------------------------------------------ init

    public void init() {
        if (!initStarted.compareAndSet(false, true)) {
            return;
        }
        log("陶瓦联机 " + getVersionName() + " · Android " + Build.VERSION.RELEASE + " · "
                + (Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?"), LEVEL_INFO);
        log("正在启动陶瓦联机核心…", LEVEL_INFO);
        notifyChanged();
        actionExec.execute(() -> {
            try {
                TerracottaAndroidAPI.Metadata meta = TerracottaAndroidAPI.initialize(app, this::onVpnRequested);
                metadata = meta;
                initialized = true;
                initError = null;
                log("联机核心就绪 · Terracotta " + meta.getTerracottaVersion(), LEVEL_SUCCESS);
                log("EasyTier " + meta.getEasyTierVersion() + " · 无需 Natayark 账户", LEVEL_INFO);
                notifyChanged();
                scheduleStatePoll(150);
                refreshLogs();
            } catch (Throwable t) {
                initError = describe(t);
                Log.e(TAG, "Terracotta initialization failed", t);
                log("联机核心启动失败：" + initError, LEVEL_ERROR);
                notifyChanged();
            }
        });
    }

    public boolean isInitialized() {
        return initialized;
    }

    public String getInitError() {
        return initError;
    }

    public TerracottaAndroidAPI.Metadata getMetadata() {
        return metadata;
    }

    // ------------------------------------------------------------ VPN bridge

    private void onVpnRequested() {
        log("收到联机通道请求，正在建立 VPN…", LEVEL_INFO);
        main.post(() -> {
            try {
                Intent intent = new Intent(app, TerracottaVpnService.class);
                app.startService(intent);
            } catch (Throwable t) {
                // The connector service was already started before the action and keeps
                // polling for the request, so a failed restart here is not fatal.
                log("联机服务重启失败，等待后台轮询：" + describe(t), LEVEL_WARN);
            }
        });
    }

    private void rejectVpn() {
        actionExec.execute(() -> {
            try {
                TerracottaAndroidAPI.getPendingVpnServiceRequest().reject();
            } catch (Throwable ignored) {
                // No pending request.
            }
        });
    }

    /** Starts the foreground connector proactively (call while the activity is visible). */
    public void startVpnConnector() {
        try {
            Intent intent = new Intent(app, TerracottaVpnService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startForegroundService(intent);
            } else {
                app.startService(intent);
            }
        } catch (Throwable t) {
            log("无法启动后台联机服务：" + describe(t), LEVEL_ERROR);
        }
    }

    // ------------------------------------------------------------- actions

    public void startHost(String roomCode) {
        if (!initialized) {
            log("联机核心尚未就绪，请稍候。", LEVEL_WARN);
            return;
        }
        log(roomCode == null ? "开始扫描本机局域网世界…" : "使用大厅编号 " + roomCode + " 创建大厅…", LEVEL_INFO);
        final String room = roomCode;
        actionExec.execute(() -> {
            try {
                TerracottaAndroidAPI.setScanning(room, playerName);
                scheduleStatePoll(80);
            } catch (Throwable t) {
                log("创建大厅失败：" + describe(t), LEVEL_ERROR);
            }
        });
    }

    public boolean join(String roomCode) {
        if (!initialized) {
            log("联机核心尚未就绪，请稍候。", LEVEL_WARN);
            return false;
        }
        final String normalized = normalizeRoomCode(roomCode);
        if (normalized == null) {
            log("大厅编号格式不正确。正确格式：U/XXXX-XXXX-XXXX-XXXX", LEVEL_ERROR);
            return false;
        }
        log("正在加入大厅 " + normalized + "…", LEVEL_INFO);
        actionExec.execute(() -> {
            try {
                boolean ok = TerracottaAndroidAPI.setGuesting(normalized, playerName);
                if (!ok) {
                    log("陶瓦拒绝了该大厅编号，请确认编号完整且未过期。", LEVEL_ERROR);
                }
                scheduleStatePoll(80);
            } catch (Throwable t) {
                log("加入大厅失败：" + describe(t), LEVEL_ERROR);
            }
        });
        return true;
    }

    public void reset() {
        if (!initialized) {
            return;
        }
        log("正在退出当前大厅…", LEVEL_WARN);
        actionExec.execute(() -> {
            try {
                TerracottaAndroidAPI.setWaiting();
            } catch (Throwable t) {
                log("重置状态失败：" + describe(t), LEVEL_ERROR);
            }
            main.post(() -> {
                TerracottaVpnService.closeTunnel();
                try {
                    app.stopService(new Intent(app, TerracottaVpnService.class));
                } catch (Throwable ignored) {
                    // Service already stopped.
                }
            });
            scheduleStatePoll(120);
        });
    }

    public void setPlayerName(String name) {
        String cleaned = name == null ? "" : name.trim().replace('\n', ' ').replace('\r', ' ');
        if (cleaned.length() > 20) {
            cleaned = cleaned.substring(0, 20);
        }
        if (cleaned.isEmpty()) {
            cleaned = DEFAULT_NAME;
        }
        playerName = cleaned;
        prefs.edit().putString(KEY_NAME, cleaned).apply();
        log("玩家名已更新为「" + cleaned + "」。", LEVEL_SUCCESS);
    }

    public String getPlayerName() {
        return playerName;
    }

    /** Installed version name, for logs and the self-test dialog. */
    public String getVersionName() {
        try {
            return app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
            return "1.0";
        }
    }

    // --------------------------------------------------------- VPN app scope

    /** A launchable app that can be routed through the VPN. */
    public static final class VpnApp {
        public final String packageName;
        public final String label;

        VpnApp(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }
    }

    public String getVpnMode() {
        String mode = prefs.getString(KEY_VPN_MODE, "auto");
        return mode == null ? "auto" : mode;
    }

    public void setVpnMode(String mode, Set<String> packages) {
        prefs.edit()
                .putString(KEY_VPN_MODE, mode)
                .putStringSet(KEY_VPN_PACKAGES, new LinkedHashSet<>(packages))
                .apply();
        log("VPN 分流已更新：" + vpnSummary(), LEVEL_INFO);
    }

    /** Packages that should be inside the VPN. Empty means "all apps" (legacy behavior). */
    public synchronized Set<String> getResolvedVpnPackages() {
        String mode = getVpnMode();
        if ("all".equals(mode)) {
            return Collections.emptySet();
        }
        Set<String> saved = prefs.getStringSet(KEY_VPN_PACKAGES, null);
        if (saved != null && !saved.isEmpty()) {
            return new LinkedHashSet<>(saved);
        }
        if ("auto".equals(mode)) {
            Set<String> detected = detectMinecraftApps();
            if (!detected.isEmpty()) {
                prefs.edit().putStringSet(KEY_VPN_PACKAGES, new LinkedHashSet<>(detected)).apply();
            }
            return detected;
        }
        return Collections.emptySet();
    }

    /** True when the user did not explicitly choose "all apps", but no app was detected/selected. */
    public boolean isVpnScopeFallback() {
        return !"all".equals(getVpnMode()) && getResolvedVpnPackages().isEmpty();
    }

    public String vpnSummary() {        if ("all".equals(getVpnMode())) {
            return "全部应用（可能影响其他应用联网）";
        }
        Set<String> packages = getResolvedVpnPackages();
        if (packages.isEmpty()) {
            return "自动检测：未找到 Minecraft，暂为全部应用";
        }
        List<String> labels = new ArrayList<>();
        for (String pkg : packages) {
            labels.add(labelFor(pkg));
        }
        return TextUtils.join("、", labels);
    }

    public List<VpnApp> queryLaunchableApps() {
        List<VpnApp> result = new ArrayList<>();
        try {
            PackageManager pm = app.getPackageManager();
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> infos = pm.queryIntentActivities(intent, 0);
            Set<String> seen = new LinkedHashSet<>();
            for (ResolveInfo info : infos) {
                if (info.activityInfo == null) {
                    continue;
                }
                String pkg = info.activityInfo.packageName;
                if (pkg == null || pkg.equals(app.getPackageName()) || !seen.add(pkg)) {
                    continue;
                }
                CharSequence label = info.loadLabel(pm);
                result.add(new VpnApp(pkg, label == null ? pkg : label.toString()));
            }
        } catch (Throwable t) {
            Log.w(TAG, "queryLaunchableApps failed", t);
        }
        Collections.sort(result, new Comparator<VpnApp>() {
            @Override
            public int compare(VpnApp a, VpnApp b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return result;
    }

    public Set<String> detectMinecraftApps() {
        Set<String> found = new LinkedHashSet<>();
        try {
            PackageManager pm = app.getPackageManager();
            for (String pkg : KNOWN_MINECRAFT_LAUNCHERS) {
                try {
                    pm.getPackageInfo(pkg, 0);
                    found.add(pkg);
                } catch (PackageManager.NameNotFoundException ignored) {
                    // Not installed.
                }
            }
            for (VpnApp appInfo : queryLaunchableApps()) {
                String text = (appInfo.label + " " + appInfo.packageName).toLowerCase(Locale.ROOT);
                if (text.contains("minecraft") || text.contains("我的世界")
                        || text.contains("pojav") || text.contains("zalith")
                        || text.contains("fcl") || text.contains("mc启动器")
                        || text.contains("mc launcher")) {
                    found.add(appInfo.packageName);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "detectMinecraftApps failed", t);
        }
        return found;
    }

    private String labelFor(String packageName) {
        try {
            PackageManager pm = app.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (Throwable ignored) {
            return packageName;
        }
    }

    // -------------------------------------------------------------- polling

    private synchronized void scheduleStatePoll(long delayMs) {
        if (!initialized) {
            return;
        }
        if (pollFuture != null) {
            pollFuture.cancel(false);
        }
        try {
            pollFuture = stateExec.schedule(this::pollState, delayMs, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            // Never shut down in practice.
        }
    }

    private void pollState() {
        if (!initialized) {
            return;
        }
        try {
            String json = TerracottaAndroidAPI.getState();
            Snapshot fresh = Snapshot.parse(json);
            Snapshot old = snapshot;
            snapshot = fresh;
            lastStateError = null;
            if (old == null || fresh.index != old.index || !fresh.signature().equals(old.signature())) {
                onStateChanged(fresh, old == null);
                notifyChanged();
            }
        } catch (Throwable t) {
            String message = describe(t);
            if (!message.equals(lastStateError)) {
                lastStateError = message;
                log("读取联机状态失败：" + message, LEVEL_WARN);
            }
        } finally {
            scheduleStatePoll(listeners.isEmpty() ? 2500 : 600);
        }
    }

    private void onStateChanged(Snapshot s, boolean first) {
        if (!everHadState) {
            everHadState = true;
            lastState = s.state;
            log("已进入待机状态，等待操作。", LEVEL_SUCCESS);
            return;
        }
        if (s.state.equals(lastState)) {
            return;
        }
        lastState = s.state;
        switch (s.state) {
            case "waiting":
                log("已回到待机状态。", LEVEL_INFO);
                break;
            case "host-scanning":
                log("正在扫描局域网世界…请在 Minecraft 中「对局域网开放」。", LEVEL_INFO);
                break;
            case "host-starting":
                log("正在创建大厅，正在与中继协商…", LEVEL_INFO);
                break;
            case "host-ok":
                log("大厅已创建：" + safe(s.room) + "，把编号发给朋友吧。", LEVEL_SUCCESS);
                break;
            case "guest-connecting":
                log("正在连接房主…", LEVEL_INFO);
                break;
            case "guest-starting":
                log("正在打洞建立通道（NAT 难度：" + difficultyText(s.difficulty) + "）…", LEVEL_INFO);
                break;
            case "guest-ok":
                log("已加入大厅！游戏内直连地址：" + safe(s.url), LEVEL_SUCCESS);
                break;
            case "exception":
                log("连接异常：" + exceptionText(s.exceptionType), LEVEL_ERROR);
                break;
            default:
                log("状态更新：" + s.state, LEVEL_INFO);
                break;
        }
    }

    public Snapshot getSnapshot() {
        return snapshot;
    }

    public List<Profile> getProfiles() {
        Snapshot s = snapshot;
        return s == null ? new ArrayList<>() : new ArrayList<>(s.profiles);
    }

    // ----------------------------------------------------------------- logs

    public void addLog(String message, int level) {
        log(message, level);
    }

    private void log(String message, int level) {
        LogLine line = new LogLine(System.currentTimeMillis(), message == null ? "" : message, level);
        synchronized (logs) {
            logs.addLast(line);
            while (logs.size() > MAX_LOGS) {
                logs.removeFirst();
            }
        }
        // Capture the listeners that exist *now*: a line logged before the UI
        // attached must not be replayed later (it is already in getLogs()).
        final List<Listener> targets = new ArrayList<>(listeners);
        if (targets.isEmpty()) {
            return;
        }
        main.post(() -> {
            for (Listener l : targets) {
                l.onLogAdded(line);
            }
        });
    }

    public List<LogLine> getLogs() {
        synchronized (logs) {
            return new ArrayList<>(logs);
        }
    }

    public void clearLogs() {
        synchronized (logs) {
            logs.clear();
        }
        log("日志已清空。", LEVEL_INFO);
        notifyChanged();
    }

    public void refreshLogs() {
        if (!initialized) {
            return;
        }
        try {
            logExec.execute(this::readNativeLogs);
        } catch (RejectedExecutionException ignored) {
            // Ignore.
        }
    }

    private void readNativeLogs() {
        if (!initialized) {
            return;
        }
        String text;
        try (Reader reader = TerracottaAndroidAPI.collectLogs()) {
            StringBuilder sb = new StringBuilder();
            char[] buffer = new char[8192];
            int n;
            while ((n = reader.read(buffer)) > 0) {
                sb.append(buffer, 0, n);
            }
            text = sb.toString();
        } catch (Throwable t) {
            String message = describe(t);
            if (!message.equals(lastStateError)) {
                lastStateError = message;
                log("读取核心日志失败：" + message, LEVEL_WARN);
            }
            return;
        }
        String[] lines = text.split("\\r?\\n", -1);
        if (nativeLineCount < 0) {
            nativeLineCount = lines.length;
            if (lines.length > 1) {
                log("核心日志已接入（跳过 " + (lines.length - 1) + " 行历史）。", LEVEL_CORE);
            }
            return;
        }
        if (lines.length < nativeLineCount) {
            nativeLineCount = 0;
            log("核心日志已滚动重置。", LEVEL_CORE);
        }
        int from = nativeLineCount;
        if (lines.length - from > 30) {
            from = lines.length - 30;
        }
        for (int i = from; i < lines.length; i++) {
            String line = lines[i] == null ? "" : lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.length() > 500) {
                line = line.substring(0, 500) + "…";
            }
            log(line, LEVEL_CORE);
        }
        nativeLineCount = lines.length;
    }

    // ------------------------------------------------------------- listeners

    public void addListener(Listener listener) {
        if (listener == null) {
            return;
        }
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
        main.post(listener::onManagerChanged);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged() {
        main.post(() -> {
            for (Listener l : listeners) {
                l.onManagerChanged();
            }
        });
    }

    // ---------------------------------------------------------------- helpers

    public static String normalizeRoomCode(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim().toUpperCase(Locale.US).replace(" ", "");
        if (s.isEmpty()) {
            return null;
        }
        if (!s.startsWith("U/")) {
            String hex = s.replace("-", "");
            if (hex.matches("[0-9A-Z]{16}")) {
                s = "U/" + hex.substring(0, 4) + "-" + hex.substring(4, 8) + "-"
                        + hex.substring(8, 12) + "-" + hex.substring(12, 16);
            } else {
                return null;
            }
        }
        if (!s.matches("U/[0-9A-Z]{4}(-[0-9A-Z]{4}){3}")) {
            return null;
        }
        return s;
    }

    public static String exceptionText(int type) {
        switch (type) {
            case 0:
                return "无法连接大厅主机，编号可能已失效。";
            case 1:
                return "连接已中断，请重试。";
            case 2:
                return "加入方的 EasyTier 崩溃了，请重试。";
            case 3:
                return "房主的 EasyTier 崩溃了，请让房主重新创建大厅。";
            case 4:
                return "房主的 Minecraft 世界已关闭。";
            case 5:
                return "大厅协议错误，请确认双方陶瓦版本一致。";
            default:
                return "发生未知异常。";
        }
    }

    public static String difficultyText(String difficulty) {
        if (difficulty == null) {
            return "未知";
        }
        switch (difficulty.toUpperCase(Locale.US)) {
            case "EASIEST":
                return "EASIEST · 非常容易";
            case "SIMPLE":
                return "SIMPLE · 容易";
            case "MEDIUM":
                return "MEDIUM · 中等";
            case "TOUGH":
                return "TOUGH · 困难";
            default:
                return difficulty;
        }
    }

    private static String safe(String s) {
        return TextUtils.isEmpty(s) ? "（未知）" : s;
    }

    public static String describe(Throwable t) {
        if (t == null) {
            return "未知错误";
        }
        String msg = t.getMessage();
        if (msg == null || msg.trim().isEmpty()) {
            msg = t.getClass().getSimpleName();
        }
        return msg;
    }
}
