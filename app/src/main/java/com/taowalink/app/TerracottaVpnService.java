package com.taowalink.app;

import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;

import net.burningtnt.terracotta.TerracottaAndroidAPI;

/**
 * Fulfils the VpnService request issued by Terracotta's native EasyTier core.
 * The established TUN file descriptor is kept open for as long as the tunnel is needed.
 */
public class TerracottaVpnService extends VpnService {
    public static final int NOTIFICATION_ID = 41;
    private static final Object LOCK = new Object();
    private static volatile ParcelFileDescriptor tunnel;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable attemptRunnable = this::tryEstablish;
    private boolean foregroundStarted;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!foregroundStarted) {
            try {
                startForeground(NOTIFICATION_ID, Notifications.build(this));
                foregroundStarted = true;
            } catch (Throwable t) {
                TerracottaManager.get(this).addLog("无法显示后台通知：" + t, TerracottaManager.LEVEL_WARN);
            }
        }

        if (!TerracottaManager.get(this).isInitialized()) {
            // A restarted service has no native core behind it; nothing could ever arrive.
            stopSelf();
            return START_NOT_STICKY;
        }

        synchronized (LOCK) {
            if (tunnel != null && tunnel.getFileDescriptor().valid()) {
                return START_STICKY;
            }
        }
        // The native core may not have issued its VPN request yet. Poll until it does;
        // this lets hosting survive the user switching to Minecraft before the world is found.
        handler.removeCallbacks(attemptRunnable);
        handler.post(attemptRunnable);
        return START_STICKY;
    }

    private void tryEstablish() {
        if (!TerracottaManager.get(this).isInitialized()) {
            return;
        }
        synchronized (LOCK) {
            if (tunnel != null && tunnel.getFileDescriptor().valid()) {
                return;
            }
        }

        TerracottaAndroidAPI.VpnServiceRequest request;
        try {
            request = TerracottaAndroidAPI.getPendingVpnServiceRequest();
        } catch (IllegalStateException noRequestYet) {
            handler.postDelayed(attemptRunnable, 350);
            return;
        } catch (Throwable t) {
            handler.postDelayed(attemptRunnable, 1000);
            return;
        }

        try {
            VpnService.Builder builder = new VpnService.Builder();
            builder.setSession("陶瓦联机");

            TerracottaManager manager = TerracottaManager.get(this);
            java.util.Set<String> allowed = manager.getResolvedVpnPackages();
            int added = 0;
            for (String pkg : allowed) {
                if (pkg == null || pkg.equals(getPackageName())) {
                    continue;
                }
                try {
                    builder.addAllowedApplication(pkg);
                    added++;
                } catch (PackageManager.NameNotFoundException ignored) {
                    // App was uninstalled since the selection was made.
                }
            }
            if (added > 0) {
                manager.addLog("VPN 仅接管 " + added + " 个 Minecraft 应用，其他应用不受影响。",
                        TerracottaManager.LEVEL_SUCCESS);
            } else {
                // Fallback: legacy behavior, every app except this one goes through the VPN.
                try {
                    builder.addDisallowedApplication(getPackageName());
                } catch (PackageManager.NameNotFoundException ignored) {
                    // Cannot happen: our own package is always installed.
                }
                manager.addLog("未识别到 Minecraft 应用：VPN 会接管全部应用，其他应用可能无法联网。"
                                + "可在「玩家 → 联机应用」中指定。", TerracottaManager.LEVEL_WARN);
            }

            ParcelFileDescriptor pfd = request.startVpnService(builder);
            synchronized (LOCK) {
                tunnel = pfd;
            }
            TerracottaManager.get(this).addLog("VPN 通道已建立，正在协商大厅…", TerracottaManager.LEVEL_SUCCESS);
        } catch (Throwable t) {
            TerracottaManager.get(this).addLog("VPN 通道建立失败：" + t, TerracottaManager.LEVEL_ERROR);
            try {
                request.reject();
            } catch (Throwable ignored) {
                // Request may already be gone.
            }
            stopSelf();
        }
    }

    @Override
    public void onRevoke() {
        TerracottaManager.get(this).addLog("系统撤销了 VPN 授权，联机已断开。", TerracottaManager.LEVEL_ERROR);
        closeTunnel();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        // If the tunnel still exists here, the service is going away and the fd must not leak.
        closeTunnel();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /** Closes the TUN fd, if any. Safe to call repeatedly from any thread. */
    public static void closeTunnel() {
        synchronized (LOCK) {
            if (tunnel != null) {
                try {
                    tunnel.close();
                } catch (Throwable ignored) {
                    // Best effort.
                }
                tunnel = null;
            }
        }
    }

    public static boolean hasTunnel() {
        synchronized (LOCK) {
            return tunnel != null;
        }
    }

    /** Builds the ongoing notification for the foreground service. */
    static final class Notifications {
        private Notifications() {
        }

        static android.app.Notification build(Service service) {
            Intent open = new Intent(service, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int piFlags = PendingIntentFlags.immutable();
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(service, 0, open, piFlags);
            android.app.Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new android.app.Notification.Builder(service, TaowaApp.CHANNEL_ID);
            } else {
                b = new android.app.Notification.Builder(service);
            }
            b.setContentTitle(service.getString(R.string.vpn_notification_title))
                    .setContentText(service.getString(R.string.vpn_notification_text))
                    .setSmallIcon(R.drawable.ic_notification)
                    .setOngoing(true)
                    .setCategory(android.app.Notification.CATEGORY_SERVICE)
                    .setContentIntent(pi);
            return b.build();
        }
    }

    static final class PendingIntentFlags {
        private PendingIntentFlags() {
        }

        static int immutable() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                return android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE;
            }
            return android.app.PendingIntent.FLAG_UPDATE_CURRENT;
        }
    }
}
