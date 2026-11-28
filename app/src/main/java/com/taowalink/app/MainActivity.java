package com.taowalink.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import net.burningtnt.terracotta.TerracottaAndroidAPI;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class MainActivity extends android.app.Activity {
    private static final int REQ_VPN = 1001;
    private static final int REQ_LOCAL_NETWORK = 1003;
    private Runnable pendingLocalNetworkAction;
    private static final int REQ_NOTIFICATIONS = 1002;

    private TerracottaManager manager;

    private ScrollView mainScroll;
    private LinearLayout statusCard;
    private LinearLayout activeBox;
    private View statusDot;
    private TextView statusTitle;
    private TextView statusBadge;
    private TextView statusSub;
    private TextView statusAction;
    private TextView roomCodeText;
    private TextView roomAddrText;
    private TextView addrCopy;

    private LinearLayout joinCard;
    private EditText joinInput;
    private TextView joinBtn;
    private TextView pasteBtn;
    private TextView clearBtn;

    private LinearLayout createCard;
    private LinearLayout createBody;
    private TextView createChevron;
    private TextView createBtn;
    private TextView manualBtn;
    private TextView refreshBtn;
    private ProgressBar createSpinner;
    private TextView instanceText;

    private LinearLayout logPanel;
    private ScrollView logScroll;
    private LinearLayout logBody;
    private TextView logText;
    private TextView logToggle;

    private Runnable pendingVpnAction;
    private boolean createExpanded = true;
    private boolean logCollapsed;
    private boolean logAutoCollapsed;
    private String currentRoom;
    private String currentAddress;
    private String lastShownState = "";

    private final TerracottaManager.Listener managerListener = new TerracottaManager.Listener() {
        @Override
        public void onManagerChanged() {
            renderState();
        }

        @Override
        public void onLogAdded(TerracottaManager.LogLine line) {
            appendLog(line);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyEdgeToEdge();
        setContentView(buildUi());

        manager = TerracottaManager.get(this);
        manager.init();

        requestNotificationPermission();
    }

    @Override
    protected void onStart() {
        super.onStart();
        manager.addListener(managerListener);
        renderLogs();
        renderState();
        manager.refreshLogs();
    }

    @Override
    protected void onStop() {
        manager.removeListener(managerListener);
        super.onStop();
    }

    // ------------------------------------------------------------------- UI

    private int dp(float value) {
        return Ui.dp(this, value);
    }

    private TextView text(CharSequence value, float sizeSp, int color, boolean bold) {
        return Ui.text(this, value, sizeSp, color, bold);
    }

    private TextView mono(CharSequence value, float sizeSp, int color, boolean bold) {
        return Ui.mono(this, value, sizeSp, color, bold);
    }

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(column);

        column.addView(buildTopBar());

        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        mainScroll.setClipToPadding(false);
        mainScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mainScroll.setLayoutParams(scrollLp);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(2), dp(16), dp(12));
        mainScroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        statusCard = buildStatusCard();
        content.addView(statusCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        joinCard = buildJoinCard();
        LinearLayout.LayoutParams joinLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        joinLp.topMargin = dp(12);
        content.addView(joinCard, joinLp);

        createCard = buildCreateCard();
        LinearLayout.LayoutParams createLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        createLp.topMargin = dp(12);
        content.addView(createCard, createLp);

        TextView help = text("不会用？查看联机说明", 12.5f, Ui.ACCENT, false);
        help.setGravity(Gravity.CENTER);
        help.setPadding(dp(8), dp(14), dp(8), dp(10));
        help.setOnClickListener(v -> showHelp());
        content.addView(help, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView attribution = text(getString(R.string.attribution), 10.5f, 0xFF5F6773, false);
        attribution.setGravity(Gravity.CENTER);
        attribution.setPadding(dp(4), 0, dp(4), dp(6));
        attribution.setOnClickListener(v -> showLicense());
        content.addView(attribution, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        column.addView(mainScroll);
        column.addView(buildLogPanel());

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            int ime = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                int[] values = InsetsCompat.read(insets);
                top = values[0];
                bottom = values[1];
                ime = values[2];
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            if (ime > 0) {
                if (logBody.getVisibility() == View.VISIBLE) {
                    logBody.setVisibility(View.GONE);
                    logAutoCollapsed = true;
                }
            } else if (logAutoCollapsed && !logCollapsed) {
                logBody.setVisibility(View.VISIBLE);
                logAutoCollapsed = false;
            }
            return insets;
        });
        root.requestApplyInsets();
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        joinInput.clearFocus();
        root.post(() -> {
            joinInput.clearFocus();
            mainScroll.scrollTo(0, 0);
        });
        return root;
    }

    private View buildTopBar() {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(14), dp(10));

        TextView logo = text("陶", 20f, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFE08A62, 0xFFB85234});
        logoBg.setCornerRadius(dp(11));
        logo.setBackground(logoBg);
        top.addView(logo, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titlesLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titlesLp.leftMargin = dp(10);
        titlesLp.rightMargin = dp(8);

        TextView name = text("陶瓦联机", 19f, Ui.TEXT, true);
        name.setSingleLine(true);
        TextView tag = text("Minecraft · 房间码联机", 11f, Ui.DIM, false);
        tag.setSingleLine(true);
        tag.setPadding(0, dp(3), 0, 0);
        titles.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        titles.addView(tag, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(titles, titlesLp);

        TextView test = smallTopButton("测试");
        test.setOnClickListener(v -> showTestDialog());
        top.addView(test);

        TextView player = smallTopButton("玩家");
        LinearLayout.LayoutParams playerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        playerLp.leftMargin = dp(8);
        player.setOnClickListener(v -> showPlayerDialog());
        top.addView(player, playerLp);

        return top;
    }

    private TextView smallTopButton(String label) {
        TextView t = Ui.outlineButton(this, label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        t.setPadding(dp(12), 0, dp(12), 0);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
        return t;
    }

    private LinearLayout buildStatusCard() {
        LinearLayout card = Ui.card(this);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        statusDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(Ui.GRAY);
        statusDot.setBackground(dot);
        row.addView(statusDot, new LinearLayout.LayoutParams(dp(10), dp(10)));

        statusTitle = text("正在启动联机核心…", 17f, Ui.TEXT, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(9);
        row.addView(statusTitle, titleLp);

        statusBadge = Ui.chip(this, "初始化", Ui.AMBER);
        row.addView(statusBadge);

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        statusSub = text("", 15f, Ui.DIM, false);
        statusSub.setLineSpacing(dp(5), 1.0f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(10);
        card.addView(statusSub, subLp);

        activeBox = new LinearLayout(this);
        activeBox.setOrientation(LinearLayout.VERTICAL);
        activeBox.setPadding(dp(14), dp(13), dp(14), dp(13));
        activeBox.setBackground(Ui.roundStroke(this, Ui.INSET, 12, Ui.STROKE, 1));
        activeBox.setVisibility(View.GONE);

        TextView roomLabel = text("大厅编号", 11f, Ui.FAINT, false);
        activeBox.addView(roomLabel);

        LinearLayout codeRow = new LinearLayout(this);
        codeRow.setOrientation(LinearLayout.HORIZONTAL);
        codeRow.setGravity(Gravity.CENTER_VERTICAL);
        roomCodeText = mono("—", 17.5f, Ui.TEXT, true);
        roomCodeText.setLetterSpacing(0.05f);
        roomCodeText.setSingleLine(true);
        roomCodeText.setOnClickListener(v -> copyRoomCode());
        codeRow.addView(roomCodeText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView copyChip = text("复制", 12.5f, Ui.ACCENT, true);
        copyChip.setPadding(dp(10), dp(8), dp(10), dp(8));
        copyChip.setBackground(Ui.rippleOnly(this, 8));
        copyChip.setOnClickListener(v -> copyRoomCode());
        codeRow.addView(copyChip);
        LinearLayout.LayoutParams codeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        codeLp.topMargin = dp(4);
        activeBox.addView(codeRow, codeLp);

        LinearLayout addrRow = new LinearLayout(this);
        addrRow.setOrientation(LinearLayout.HORIZONTAL);
        addrRow.setGravity(Gravity.CENTER_VERTICAL);
        roomAddrText = mono("", 12.5f, Ui.DIM, false);
        roomAddrText.setTextIsSelectable(true);
        roomAddrText.setLineSpacing(dp(3), 1.0f);
        addrRow.addView(roomAddrText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addrCopy = text("复制地址", 12f, Ui.ACCENT, true);
        addrCopy.setPadding(dp(8), dp(8), dp(0), dp(8));
        addrCopy.setVisibility(View.GONE);
        addrCopy.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(currentAddress)) {
                copyText("游戏地址", currentAddress);
            }
        });
        addrRow.addView(addrCopy);
        LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addrLp.topMargin = dp(8);
        activeBox.addView(addrRow, addrLp);

        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.topMargin = dp(12);
        card.addView(activeBox, boxLp);

        statusAction = Ui.outlineButton(this, "退出大厅");
        statusAction.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        statusAction.setPadding(dp(12), 0, dp(12), 0);
        statusAction.setGravity(Gravity.CENTER);
        statusAction.setVisibility(View.GONE);
        statusAction.setOnClickListener(v -> onStatusAction());
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        actionLp.topMargin = dp(12);
        card.addView(statusAction, actionLp);

        return card;
    }

    private LinearLayout buildJoinCard() {
        LinearLayout card = Ui.card(this);

        TextView title = text("加入大厅", 20f, Ui.TEXT, true);
        card.addView(title);

        TextView steps = text(
                "1、在下方输入朋友发给你的大厅编号，点击【加入】。\n"
                        + "2、启动游戏，选择【多人游戏】，在局域网大厅中加入。",
                15f, 0xFFC3C9D2, false);
        steps.setLineSpacing(dp(6), 1.0f);
        LinearLayout.LayoutParams stepsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stepsLp.topMargin = dp(10);
        card.addView(steps, stepsLp);

        joinInput = new EditText(this);
        SpannableString hint = new SpannableString("编号示例：U/NNNN-AAAA-SSSS-EEEE");
        hint.setSpan(new RelativeSizeSpan(0.8f), 0, hint.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        joinInput.setHint(hint);
        joinInput.setHintTextColor(0xFF5E6672);
        joinInput.setTextColor(Ui.TEXT);
        joinInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        joinInput.setTypeface(Typeface.MONOSPACE);
        joinInput.setSingleLine(true);
        joinInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        joinInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        joinInput.setPadding(dp(14), 0, dp(14), 0);
        joinInput.setGravity(Gravity.CENTER_VERTICAL);
        joinInput.setBackground(Ui.roundStroke(this, Ui.INSET, 12, 0xFF3A404A, 1.2f));
        joinInput.setSelectAllOnFocus(false);
        joinInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                doJoin();
                return true;
            }
            return false;
        });
        joinInput.setOnFocusChangeListener((v, hasFocus) -> {
            joinInput.setBackground(Ui.roundStroke(this, Ui.INSET, 12,
                    hasFocus ? Ui.ACCENT : 0xFF3A404A, hasFocus ? 1.6f : 1.2f));
            if (hasFocus) {
                mainScroll.postDelayed(() ->
                        mainScroll.smoothScrollTo(0, joinCard.getTop()), 260);
            }
        });
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        inputLp.topMargin = dp(12);
        card.addView(joinInput, inputLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        clearBtn = Ui.outlineButton(this, "清除");
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(0, dp(46), 0.82f);
        clearBtn.setOnClickListener(v -> joinInput.setText(""));
        row.addView(clearBtn, clearLp);

        pasteBtn = Ui.outlineButton(this, "粘贴");
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(0, dp(46), 0.82f);
        pasteLp.leftMargin = dp(8);
        pasteBtn.setOnClickListener(v -> pasteRoomCode());
        row.addView(pasteBtn, pasteLp);

        joinBtn = Ui.primaryButton(this, "加入");
        joinBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        LinearLayout.LayoutParams joinLp = new LinearLayout.LayoutParams(0, dp(46), 1.3f);
        joinLp.leftMargin = dp(8);
        joinBtn.setOnClickListener(v -> doJoin());
        row.addView(joinBtn, joinLp);

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);
        card.addView(row, rowLp);

        return card;
    }

    private LinearLayout buildCreateCard() {
        LinearLayout card = Ui.card(this);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClickable(true);
        header.setFocusable(true);
        header.setOnClickListener(v -> toggleCreateBody());

        TextView title = text("创建大厅", 20f, Ui.TEXT, true);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        createChevron = text("▾", 18f, Ui.DIM, true);
        createChevron.setPadding(dp(10), dp(4), dp(2), dp(4));
        header.addView(createChevron);
        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        createBody = new LinearLayout(this);
        createBody.setOrientation(LinearLayout.VERTICAL);

        TextView steps = text(
                "1、进入世界后，在游戏菜单中选择【对局域网开放】。\n"
                        + "2、在下方选择或刷新游戏实例。\n"
                        + "3、成功创建大厅后，复制大厅编号发送给你的朋友。",
                15f, 0xFFC3C9D2, false);
        steps.setLineSpacing(dp(6), 1.0f);
        LinearLayout.LayoutParams stepsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stepsLp.topMargin = dp(12);
        createBody.addView(steps, stepsLp);

        LinearLayout instance = new LinearLayout(this);
        instance.setOrientation(LinearLayout.HORIZONTAL);
        instance.setGravity(Gravity.CENTER_VERTICAL);
        instance.setPadding(dp(13), 0, dp(13), 0);
        instance.setBackground(Ui.roundStroke(this, Ui.INSET, 12, Ui.STROKE, 1));

        instanceText = text("自动扫描 Minecraft 局域网世界", 14f, 0xFFDDE2EA, false);
        instanceText.setSingleLine(true);
        instanceText.setEllipsize(TextUtils.TruncateAt.END);
        instance.addView(instanceText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        createSpinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        createSpinner.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        createSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spinnerLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        spinnerLp.leftMargin = dp(8);
        instance.addView(createSpinner, spinnerLp);

        TextView autoBadge = Ui.chip(this, "自动", Ui.ACCENT);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(8);
        instance.addView(autoBadge, badgeLp);

        LinearLayout.LayoutParams instanceLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        instanceLp.topMargin = dp(12);
        createBody.addView(instance, instanceLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        manualBtn = Ui.outlineButton(this, "手动输入");
        manualBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        manualBtn.setOnClickListener(v -> showManualHostDialog());
        row.addView(manualBtn, new LinearLayout.LayoutParams(0, dp(46), 0.9f));

        refreshBtn = Ui.outlineButton(this, "刷新");
        refreshBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(0, dp(46), 0.72f);
        refreshLp.leftMargin = dp(8);
        refreshBtn.setOnClickListener(v -> onRefresh());
        row.addView(refreshBtn, refreshLp);

        createBtn = Ui.primaryButton(this, "创建");
        createBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        LinearLayout.LayoutParams createLp = new LinearLayout.LayoutParams(0, dp(46), 1.15f);
        createLp.leftMargin = dp(8);
        createBtn.setOnClickListener(v -> doCreate());
        row.addView(createBtn, createLp);

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);
        createBody.addView(row, rowLp);

        TextView note = text("提示：创建后请保持陶瓦在后台运行，游戏世界需已「对局域网开放」。",
                12f, Ui.FAINT, false);
        note.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(10);
        createBody.addView(note, noteLp);

        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.addView(createBody, bodyLp);

        return card;
    }

    private View buildLogPanel() {
        logPanel = new LinearLayout(this);
        logPanel.setOrientation(LinearLayout.VERTICAL);
        logPanel.setBackgroundColor(0xFF0B0C0E);
        logPanel.addView(Ui.divider(this));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(10), dp(12), dp(10));

        View live = new View(this);
        GradientDrawable liveDot = new GradientDrawable();
        liveDot.setShape(GradientDrawable.OVAL);
        liveDot.setColor(Ui.GREEN);
        live.setBackground(liveDot);
        header.addView(live, new LinearLayout.LayoutParams(dp(7), dp(7)));

        TextView logTitle = text("连接日志", 14f, Ui.TEXT, true);
        LinearLayout.LayoutParams logTitleLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        logTitleLp.leftMargin = dp(7);
        header.addView(logTitle, logTitleLp);

        TextView copy = logHeaderAction("复制");
        copy.setOnClickListener(v -> {
            CharSequence all = logText.getText();
            if (all.length() > 0) {
                copyText("连接日志", all.toString());
            }
        });
        header.addView(copy);

        TextView clear = logHeaderAction("清空");
        clear.setOnClickListener(v -> {
            manager.clearLogs();
            renderLogs();
        });
        header.addView(clear);

        logToggle = logHeaderAction("收起");
        logToggle.setOnClickListener(v -> toggleLogCollapsed());
        header.addView(logToggle);

        logPanel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        logScroll = new ScrollView(this);
        logScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        logScroll.setBackgroundColor(0xFF0B0C0E);
        logScroll.setPadding(dp(16), 0, dp(16), dp(10));
        logScroll.setClipToPadding(false);

        logText = mono("", 13f, 0xFFB6BDC7, false);
        // An editable buffer lets us append coloured spans line by line.
        logText.setText("", TextView.BufferType.EDITABLE);
        logText.setFocusable(false);
        logText.setFocusableInTouchMode(false);
        logText.setLongClickable(false);
        logText.setLineSpacing(dp(4), 1.0f);
        logScroll.addView(logText, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        logBody = new LinearLayout(this);
        logBody.setOrientation(LinearLayout.VERTICAL);
        logBody.addView(logScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
        logPanel.addView(logBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return logPanel;
    }

    private TextView logHeaderAction(String label) {
        TextView t = text(label, 13f, Ui.DIM, false);
        t.setPadding(dp(10), dp(6), dp(10), dp(6));
        t.setBackground(Ui.rippleOnly(this, 8));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    private void toggleCreateBody() {
        createExpanded = !createExpanded;
        createBody.setVisibility(createExpanded ? View.VISIBLE : View.GONE);
        createChevron.animate().rotation(createExpanded ? 0f : -90f)
                .setDuration(160).start();
    }

    private void toggleLogCollapsed() {
        logCollapsed = !logCollapsed;
        logBody.setVisibility(logCollapsed ? View.GONE : View.VISIBLE);
        logToggle.setText(logCollapsed ? "展开" : "收起");
        if (!logCollapsed) {
            scrollLogToBottom();
        }
    }

    // ------------------------------------------------------------- state UI

    private void renderState() {
        TerracottaManager.Snapshot s = manager.getSnapshot();
        String state = s == null ? "waiting" : s.state;
        boolean init = manager.isInitialized();
        String initError = manager.getInitError();

        int color;
        String title;
        String badge;
        String sub;

        if (initError != null && !init) {
            color = Ui.RED;
            title = "联机核心启动失败";
            badge = "错误";
            sub = initError + "\n请复现后把连接日志反馈给开发者。";
        } else if (!init) {
            color = Ui.AMBER;
            title = "正在启动联机核心…";
            badge = "初始化";
            sub = "首次启动需要几秒钟，请稍候。";
        } else {
            switch (state) {
                case "host-scanning":
                    color = Ui.AMBER;
                    title = "正在扫描世界";
                    badge = "扫描中";
                    sub = "请打开 Minecraft → 进入世界 → 按 ESC → 对局域网开放。\n扫描到世界后会自动创建大厅。";
                    break;
                case "host-starting":
                    color = Ui.AMBER;
                    title = "正在创建大厅";
                    badge = "创建中";
                    sub = "正在与陶瓦中继协商大厅编号，请稍候…";
                    break;
                case "host-ok":
                    color = Ui.GREEN;
                    title = "大厅已就绪";
                    badge = "可加入";
                    sub = "把下方编号发给朋友，等待他们加入。\n保持陶瓦在后台运行，不要清理后台。";
                    break;
                case "guest-connecting":
                    color = Ui.AMBER;
                    title = "正在连接大厅";
                    badge = "连接中";
                    sub = "正在连接房主，请稍候…";
                    break;
                case "guest-starting":
                    color = Ui.AMBER;
                    title = "正在建立通道";
                    badge = "连接中";
                    sub = "NAT 难度：" + TerracottaManager.difficultyText(s.difficulty)
                            + "\n正在打洞，通常需要几秒到半分钟。";
                    break;
                case "guest-ok":
                    color = Ui.GREEN;
                    title = "已加入大厅";
                    badge = "已连接";
                    sub = "打开 Minecraft → 多人游戏，即可在局域网大厅看到世界；\n也可以直接连接下方地址。";
                    break;
                case "exception":
                    color = Ui.RED;
                    title = "连接异常";
                    badge = "异常";
                    sub = TerracottaManager.exceptionText(s.exceptionType)
                            + "\n点击下方按钮重置后重试。";
                    break;
                case "waiting":
                default:
                    color = Ui.GRAY;
                    title = "待机中";
                    badge = "空闲";
                    sub = "加入朋友的大厅，或创建一个新大厅。\n双方都需安装 Minecraft Java 版。";
                    break;
            }
        }

        statusTitle.setText(title);
        statusDot.setBackground(oval(color));
        statusBadge.setText(badge);
        statusBadge.setTextColor(color);
        statusBadge.setBackground(Ui.round(this, Ui.withAlpha(color, 0x22), 999));
        statusSub.setText(sub);

        boolean active = init && ("host-ok".equals(state) || "guest-connecting".equals(state)
                || "guest-starting".equals(state) || "guest-ok".equals(state));
        activeBox.setVisibility(active ? View.VISIBLE : View.GONE);
        currentRoom = null;
        currentAddress = null;
        if (active && s != null) {
            currentRoom = s.room;
            roomCodeText.setText(TextUtils.isEmpty(s.room) ? "—" : s.room);
            if ("guest-ok".equals(state)) {
                currentAddress = s.url;
                roomAddrText.setText(TextUtils.isEmpty(s.url)
                        ? "正在获取游戏地址…" : "游戏地址 " + s.url);
                addrCopy.setVisibility(TextUtils.isEmpty(s.url) ? View.GONE : View.VISIBLE);
            } else if ("host-ok".equals(state)) {
                int members = s.profiles.size();
                roomAddrText.setText(members <= 1
                        ? "等待朋友加入…"
                        : "大厅成员：" + s.profileSummary());
                addrCopy.setVisibility(View.GONE);
            } else {
                roomAddrText.setText("正在建立通道…");
                addrCopy.setVisibility(View.GONE);
            }
        }

        boolean showAction = init && !"waiting".equals(state);
        if (initError != null && !init) {
            showAction = true;
            statusAction.setText("查看错误");
        } else if ("exception".equals(state)) {
            statusAction.setText("重置状态");
        } else if ("host-ok".equals(state)) {
            statusAction.setText("关闭大厅");
        } else if ("host-scanning".equals(state) || "host-starting".equals(state)) {
            statusAction.setText("取消");
        } else {
            statusAction.setText("退出大厅");
        }
        statusAction.setVisibility(showAction ? View.VISIBLE : View.GONE);

        boolean busy = init && s != null
                && !"waiting".equals(state) && !"exception".equals(state);
        Ui.setEnabled(joinBtn, init && !busy);
        Ui.setEnabled(createBtn, init && !busy);
        Ui.setEnabled(manualBtn, init && !busy);
        joinInput.setEnabled(init && !busy);
        joinInput.setAlpha(init && !busy ? 1f : 0.55f);
        Ui.setEnabled(pasteBtn, init && !busy);
        Ui.setEnabled(clearBtn, init && !busy);
        refreshBtn.setEnabled(init);
        refreshBtn.setAlpha(init ? 1f : 0.42f);

        if ("host-scanning".equals(state)) {
            createBtn.setText("扫描中…");
            instanceText.setText("正在扫描局域网世界…");
        } else if ("host-starting".equals(state)) {
            createBtn.setText("创建中…");
            instanceText.setText("正在创建大厅…");
        } else if ("host-ok".equals(state)) {
            createBtn.setText("创建");
            instanceText.setText("已创建 · " + (s == null ? "" : s.room));
        } else if ("guest-ok".equals(state)) {
            createBtn.setText("创建");
            instanceText.setText("已加入大厅 · 无需创建");
        } else {
            createBtn.setText("创建");
            instanceText.setText("自动扫描 Minecraft 局域网世界");
        }
        createSpinner.setVisibility(
                ("host-scanning".equals(state) || "host-starting".equals(state))
                        ? View.VISIBLE : View.GONE);
        if (!state.equals(lastShownState)) {
            lastShownState = state;
            mainScroll.post(() -> mainScroll.smoothScrollTo(0, 0));
        }
    }

    private GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    // ------------------------------------------------------------- actions

    private void doJoin() {
        String raw = joinInput.getText().toString();
        String normalized = TerracottaManager.normalizeRoomCode(raw);
        if (normalized == null) {
            toast("编号格式不正确，应为 U/XXXX-XXXX-XXXX-XXXX");
            manager.addLog("大厅编号格式不正确：" + (TextUtils.isEmpty(raw) ? "（空）" : raw),
                    TerracottaManager.LEVEL_ERROR);
            joinInput.requestFocus();
            return;
        }
        joinInput.setText(normalized);
        joinInput.setSelection(normalized.length());
        ensureVpnAndRun(() -> manager.join(normalized));
    }

    private void doCreate() {
        ensureVpnAndRun(() -> manager.startHost(null));
    }

    private void ensureVpnAndRun(Runnable action) {
        if (!manager.isInitialized()) {
            toast("联机核心尚未就绪");
            return;
        }
        if (manager.isVpnScopeFallback()) {
            showVpnScopeWarning(action);
            return;
        }
        if (Build.VERSION.SDK_INT >= 37
                && checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            pendingLocalNetworkAction = action;
            try {
                requestPermissions(new String[]{Manifest.permission.ACCESS_LOCAL_NETWORK},
                        REQ_LOCAL_NETWORK);
                manager.addLog("正在申请「本地网络」权限（Android 17 必需）…",
                        TerracottaManager.LEVEL_INFO);
            } catch (Throwable t) {
                pendingLocalNetworkAction = null;
                manager.addLog("无法申请本地网络权限：" + TerracottaManager.describe(t),
                        TerracottaManager.LEVEL_ERROR);
                toast("无法申请本地网络权限");
            }
            return;
        }
        Intent prepare;
        try {
            prepare = VpnService.prepare(this);
        } catch (Throwable t) {
            manager.addLog("无法检查 VPN 权限：" + TerracottaManager.describe(t),
                    TerracottaManager.LEVEL_ERROR);
            toast("无法申请 VPN 权限");
            return;
        }
        if (prepare != null) {
            pendingVpnAction = action;
            try {
                startActivityForResult(prepare, REQ_VPN);
            } catch (Throwable t) {
                pendingVpnAction = null;
                manager.addLog("无法打开 VPN 授权页：" + TerracottaManager.describe(t),
                        TerracottaManager.LEVEL_ERROR);
                toast("无法打开 VPN 授权页");
            }
            return;
        }
        manager.startVpnConnector();
        action.run();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN) {
            Runnable action = pendingVpnAction;
            pendingVpnAction = null;
            if (resultCode == RESULT_OK && action != null) {
                manager.startVpnConnector();
                action.run();
            } else {
                manager.addLog("未授权 VPN，无法建立联机通道。", TerracottaManager.LEVEL_WARN);
                toast("需要 VPN 权限才能联机");
            }
        }
    }

    private void onStatusAction() {
        TerracottaManager.Snapshot s = manager.getSnapshot();
        String state = s == null ? "waiting" : s.state;
        if (manager.getInitError() != null && !manager.isInitialized()) {
            showErrorDialog();
            return;
        }
        if ("exception".equals(state)) {
            manager.reset();
            return;
        }
        if ("host-scanning".equals(state) || "host-starting".equals(state)) {
            manager.reset();
            return;
        }
        String message = "host-ok".equals(state)
                ? "关闭大厅后，所有已加入的玩家都会断开。"
                : "退出大厅后，当前联机将断开，游戏内也会失去连接。";
        new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("确认退出")
                .setMessage(message)
                .setPositiveButton("退出", (d, w) -> manager.reset())
                .setNegativeButton("取消", null)
                .show();
    }

    private void onRefresh() {
        TerracottaManager.Snapshot s = manager.getSnapshot();
        String state = s == null ? "waiting" : s.state;
        boolean busy = !"waiting".equals(state) && !"exception".equals(state);
        if (busy) {
            new AlertDialog.Builder(this, R.style.TaowaDialog)
                    .setTitle("刷新")
                    .setMessage("刷新会先退出当前大厅，是否继续？")
                    .setPositiveButton("继续", (d, w) -> manager.reset())
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        manager.refreshLogs();
        toast("状态与日志已刷新");
    }

    private void pasteRoomCode() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) {
            toast("剪贴板是空的");
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            toast("剪贴板是空的");
            return;
        }
        CharSequence value = clip.getItemAt(0).coerceToText(this);
        if (value == null) {
            toast("剪贴板内容无法读取");
            return;
        }
        joinInput.setText(value.toString().trim());
        joinInput.setSelection(joinInput.getText().length());
    }

    private void copyRoomCode() {
        if (TextUtils.isEmpty(currentRoom)) {
            toast("还没有大厅编号");
            return;
        }
        copyText("大厅编号", currentRoom);
    }

    private void copyText(String label, String value) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            toast("剪贴板不可用");
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText(label, value));
        toast(label + "已复制");
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    // ----------------------------------------------------------- log render

    private void renderLogs() {
        if (logText == null) {
            return;
        }
        logText.setText("", TextView.BufferType.EDITABLE);
        List<TerracottaManager.LogLine> lines = manager.getLogs();
        int start = Math.max(0, lines.size() - 500);
        for (int i = start; i < lines.size(); i++) {
            appendLogInternal(lines.get(i));
        }
        scrollLogToBottom();
    }

    private void appendLog(TerracottaManager.LogLine line) {
        if (logText == null) {
            return;
        }
        boolean atBottom = isLogAtBottom();
        appendLogInternal(line);
        if (logText.getLineCount() > 900) {
            renderLogs();
            return;
        }
        if (atBottom) {
            scrollLogToBottom();
        }
    }

    private void appendLogInternal(TerracottaManager.LogLine line) {
        Editable editable = logText.getEditableText();
        if (editable.length() > 0) {
            editable.append('\n');
        }
        String stamp = line.stamp() + "  ";
        int stampStart = editable.length();
        editable.append(stamp);
        editable.setSpan(new ForegroundColorSpan(0xFF5B636F), stampStart, editable.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int messageStart = editable.length();
        editable.append(line.text);
        editable.setSpan(new ForegroundColorSpan(logColor(line.level)), messageStart, editable.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private int logColor(int level) {
        switch (level) {
            case TerracottaManager.LEVEL_SUCCESS:
                return 0xFF7FE0B0;
            case TerracottaManager.LEVEL_WARN:
                return 0xFFF0B45A;
            case TerracottaManager.LEVEL_ERROR:
                return 0xFFFF8A8A;
            case TerracottaManager.LEVEL_CORE:
                return 0xFF7D8694;
            case TerracottaManager.LEVEL_INFO:
            default:
                return 0xFFB6BDC7;
        }
    }

    private boolean isLogAtBottom() {
        View child = logScroll.getChildAt(0);
        if (child == null) {
            return true;
        }
        return child.getBottom() - (logScroll.getScrollY() + logScroll.getHeight()) < dp(40);
    }

    private void scrollLogToBottom() {
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    // --------------------------------------------------------------- dialogs

    private void showPlayerDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(6), dp(22), 0);

        EditText input = new EditText(this);
        input.setText(manager.getPlayerName());
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.FAINT);
        input.setHint("玩家名");
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView scopeTitle = text("联机应用（只让这些应用经过 VPN）", 13f, Ui.DIM, false);
        scopeTitle.setPadding(0, dp(18), 0, dp(6));
        box.addView(scopeTitle);

        TextView scopeValue = text(manager.vpnSummary(), 14f, Ui.ACCENT, true);
        scopeValue.setPadding(0, dp(2), 0, dp(8));
        scopeValue.setOnClickListener(v -> showAppPicker(scopeValue));
        box.addView(scopeValue);

        new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("玩家设置")
                .setMessage("这个名字会显示给大厅成员。\n陶瓦联机使用房间码，不需要登录 Natayark 账户。"
                        + "\n\n默认只让 Minecraft 走 VPN，避免手机上的其他应用断网；"
                        + "点下面的「联机应用」可以修改。")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> manager.setPlayerName(input.getText().toString()))
                .setNegativeButton("取消", null)
                .show();
    }

    private void showVpnScopeWarning(Runnable action) {
        new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("没有找到 Minecraft 启动器")
                .setMessage("默认只让 Minecraft 经过 VPN，这样手机上的其他应用不会断网。\n\n"
                        + "当前没有检测到 Minecraft。如果继续，VPN 会接管全部应用，"
                        + "部分手机上的其他应用可能无法上网。\n\n"
                        + "建议先选择要联机的 Minecraft 应用，然后再点一次加入/创建。")
                .setPositiveButton("选择应用", (d, w) -> showAppPicker(null))
                .setNeutralButton("仍然继续", (d, w) -> {
                    manager.setVpnMode("all", Collections.emptySet());
                    action.run();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showAppPicker(TextView scopeValue) {
        final List<TerracottaManager.VpnApp> apps = manager.queryLaunchableApps();
        final List<String> items = new ArrayList<>();
        items.add("自动检测 Minecraft 启动器（推荐）");
        items.add("全部应用（兼容旧行为，可能影响其他应用联网）");
        for (TerracottaManager.VpnApp appInfo : apps) {
            items.add(appInfo.label + "\n" + appInfo.packageName);
        }
        new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("选择联机应用")
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        Set<String> found = manager.detectMinecraftApps();
                        manager.setVpnMode("auto", found);
                        if (found.isEmpty()) {
                            toast("没有检测到 Minecraft 启动器，请手动选择");
                        }
                    } else if (which == 1) {
                        manager.setVpnMode("all", Collections.emptySet());
                    } else {
                        TerracottaManager.VpnApp appInfo = apps.get(which - 2);
                        manager.setVpnMode("custom",
                                Collections.singleton(appInfo.packageName));
                    }
                    if (scopeValue != null) {
                        scopeValue.setText(manager.vpnSummary());
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showManualHostDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(6), dp(22), 0);

        EditText input = new EditText(this);
        input.setHint("U/XXXX-XXXX-XXXX-XXXX");
        input.setSingleLine(true);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.FAINT);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("手动输入大厅编号")
                .setMessage("可选。留空则由陶瓦自动生成编号。")
                .setView(box)
                .setPositiveButton("创建", null)
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String raw = input.getText().toString().trim();
                    String normalized = TextUtils.isEmpty(raw)
                            ? null : TerracottaManager.normalizeRoomCode(raw);
                    if (!TextUtils.isEmpty(raw) && normalized == null) {
                        toast("编号格式不正确");
                        return;
                    }
                    dialog.dismiss();
                    ensureVpnAndRun(() -> manager.startHost(normalized));
                }));
        dialog.show();
    }

    private void showTestDialog() {
        StringBuilder sb = new StringBuilder();
        sb.append("应用版本：").append(manager.getVersionName()).append('\n');
        sb.append("Android：").append(Build.VERSION.RELEASE)
                .append("（API ").append(Build.VERSION.SDK_INT).append("）\n");
        sb.append("设备：").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("ABI：").append(TextUtils.join(", ", Build.SUPPORTED_ABIS)).append('\n');
        sb.append("核心：").append(manager.isInitialized() ? "已初始化" : "未初始化").append('\n');
        TerracottaAndroidAPI.Metadata meta = manager.getMetadata();
        if (meta != null) {
            sb.append("Terracotta：").append(meta.getTerracottaVersion()).append('\n');
            sb.append("EasyTier：").append(meta.getEasyTierVersion()).append('\n');
        }
        boolean vpnGranted;
        try {
            vpnGranted = VpnService.prepare(this) == null;
        } catch (Throwable t) {
            vpnGranted = false;
        }
        sb.append("VPN 权限：").append(vpnGranted ? "已授权" : "未授权").append('\n');
        sb.append("本地网络：").append(localNetworkPermissionText()).append('\n');
        sb.append("网络：").append(networkDescription()).append('\n');
        sb.append("后台通知：").append(notificationPermissionText()).append('\n');
        TerracottaManager.Snapshot s = manager.getSnapshot();
        if (s != null) {
            sb.append("当前状态：").append(s.state).append('\n');
            if (!TextUtils.isEmpty(s.room)) {
                sb.append("大厅编号：").append(s.room).append('\n');
            }
            if (!TextUtils.isEmpty(s.url)) {
                sb.append("游戏地址：").append(s.url).append('\n');
            }
            if (!TextUtils.isEmpty(s.difficulty)) {
                sb.append("NAT 难度：").append(s.difficulty).append('\n');
            }
            if (s.state.equals("exception")) {
                sb.append("异常：").append(TerracottaManager.exceptionText(s.exceptionType)).append('\n');
            }
        }

        TextView body = mono(sb.toString(), 12.5f, 0xFFC9CFD8, false);
        body.setTextIsSelectable(true);
        body.setLineSpacing(dp(5), 1.0f);
        body.setPadding(dp(22), dp(8), dp(22), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("点击测试 · 自检")
                .setView(scroll)
                .setPositiveButton("复制", (d, w) -> copyText("自检结果", sb.toString()))
                .setNegativeButton("关闭", null)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        manager.addLog("自检：核心" + (manager.isInitialized() ? "就绪" : "未就绪")
                + " · VPN " + (vpnGranted ? "已授权" : "未授权")
                + " · 网络 " + networkDescription(), TerracottaManager.LEVEL_INFO);
    }

    private String networkDescription() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return "未知";
        }
        Network network = cm.getActiveNetwork();
        NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
        if (caps == null) {
            return "无网络";
        }
        String transport;
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            transport = "WLAN";
        } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            transport = "移动网络";
        } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            transport = "以太网";
        } else {
            transport = "其他";
        }
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            transport += "（无互联网）";
        }
        return transport;
    }

    private String localNetworkPermissionText() {
        if (Build.VERSION.SDK_INT < 37) {
            return "系统默认允许（Android 16 及以下）";
        }
        boolean granted = checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                == PackageManager.PERMISSION_GRANTED;
        return granted ? "已允许" : "未允许";
    }

    private String notificationPermissionText() {        if (Build.VERSION.SDK_INT < 33) {
            return "系统默认开启";
        }
        boolean granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        return granted ? "已允许" : "未允许（服务仍会运行）";
    }

    private void showErrorDialog() {
        new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("联机核心启动失败")
                .setMessage(manager.getInitError())
                .setPositiveButton("复制错误", (d, w) ->
                        copyText("错误信息", String.valueOf(manager.getInitError())))
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showHelp() {
        String help = "陶瓦联机怎么用？\n\n"
                + "【房主】\n"
                + "1. 打开 Minecraft Java 版，进入一个世界。\n"
                + "2. 按 ESC → 对局域网开放。\n"
                + "3. 回到陶瓦联机，点「创建」。\n"
                + "4. 把生成的大厅编号发给朋友。\n\n"
                + "【加入者】\n"
                + "1. 输入朋友发来的大厅编号。\n"
                + "2. 点「加入」，等待状态变成「已加入」。\n"
                + "3. 打开游戏 → 多人游戏 → 局域网大厅。\n\n"
                + "【常见问题】\n"
                + "· 为什么没有 Natayark 登录？陶瓦用房间码组网，不需要账户。\n"
                + "· 联机失败？确认双方 Minecraft 版本一致、都装了陶瓦联机，并允许 VPN。\n"
                + "· 后台会断吗？创建/加入后保持通知栏的「陶瓦联机正在运行」。\n"
                + "· 刷新按钮做什么？重新读取状态与核心日志。\n\n"
                + "【开源】\n"
                + "基于 Terracotta v0.4.2（AGPL-3.0-or-later），© burningtnt。\n"
                + "本应用通过官方 JNI API 集成，未修改其二进制。";

        TextView body = text(help, 14f, 0xFFC9CFD8, false);
        body.setLineSpacing(dp(5), 1.0f);
        body.setTextIsSelectable(true);
        body.setPadding(dp(22), dp(8), dp(22), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("联机说明")
                .setView(scroll)
                .setPositiveButton("查看开源许可", (d, w) -> showLicense())
                .setNegativeButton("关闭", null)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.75f);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, height);
        }
    }

    private void showLicense() {
        String license;
        try {
            license = readAsset("LICENSE-Terracotta.txt");
        } catch (Throwable t) {
            license = "无法读取许可文件：" + TerracottaManager.describe(t);
        }
        String header = "Terracotta · AGPL-3.0-or-later\n"
                + "© 2023-2026 burningtnt and contributors\n\n"
                + "本应用通过 Terracotta 官方 Android JNI API 集成其未修改的二进制，\n"
                + "并按 AGPL-3.0 的要求公开以下许可文本。\n\n"
                + "------------------------------------------------------------\n\n";
        TextView body = mono(header + license, 10.5f, 0xFFB6BDC7, false);
        body.setTextIsSelectable(true);
        body.setPadding(dp(20), dp(10), dp(20), dp(10));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("开源许可")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.8f);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, height);
        }
    }

    private String readAsset(String name) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = getAssets().open(name);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    // -------------------------------------------------------------- window

    private void applyEdgeToEdge() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATIONS) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                manager.addLog("通知权限被拒绝：联机服务仍会运行，但状态栏可能看不到通知。",
                        TerracottaManager.LEVEL_WARN);
            }
        } else if (requestCode == REQ_LOCAL_NETWORK) {
            Runnable action = pendingLocalNetworkAction;
            pendingLocalNetworkAction = null;
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted && action != null) {
                manager.addLog("本地网络权限已授权。", TerracottaManager.LEVEL_SUCCESS);
                ensureVpnAndRun(action);
            } else {
                manager.addLog("未授权「本地网络」权限，Android 17 无法搜索或连接局域网大厅。",
                        TerracottaManager.LEVEL_ERROR);
                toast("需要「本地网络」权限才能联机");
            }
        }
    }

    @Override
    public void onBackPressed() {
        TerracottaManager.Snapshot s = manager.getSnapshot();
        String state = s == null ? "waiting" : s.state;
        boolean active = "host-ok".equals(state) || "guest-connecting".equals(state)
                || "guest-starting".equals(state) || "guest-ok".equals(state)
                || "host-scanning".equals(state) || "host-starting".equals(state);
        if (!active) {
            super.onBackPressed();
            return;
        }
        new AlertDialog.Builder(this, R.style.TaowaDialog)
                .setTitle("联机仍在进行")
                .setMessage("可以回到桌面让联机在后台继续，也可以关闭联机后退出。")
                .setPositiveButton("后台运行", (d, w) -> finish())
                .setNeutralButton("关闭联机并退出", (d, w) -> {
                    manager.reset();
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** Isolates API-30 inset types so older runtimes never load them. */
    private static final class InsetsCompat {
        private InsetsCompat() {
        }

        static int[] read(WindowInsets insets) {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
            return new int[]{bars.top, Math.max(bars.bottom, ime.bottom), ime.bottom};
        }
    }
}
