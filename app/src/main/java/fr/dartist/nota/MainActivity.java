package fr.dartist.nota;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.Layout;
import android.text.TextPaint;
import android.text.style.AlignmentSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.UnderlineSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import fr.dartist.nota.Core.Data;
import fr.dartist.nota.Core.Label;
import fr.dartist.nota.Core.Note;
import fr.dartist.nota.Core.Sort;
import fr.dartist.nota.Core.Span;

/** Nota — notes locales, sans compte ni publicité. Interface en français. */
public class MainActivity extends Activity {
    static final String VERSION = "0.3.0";
    static final int VERSION_CODE = 5;
    static final int REQ_EXPORT_JSON = 11, REQ_EXPORT_MD = 12, REQ_IMPORT = 13;
    static final int RENDER_STEP = 200;

    static final int[] ACCENTS = {0xFF7C5CFF, 0xFF00A8C8, 0xFFE5488C, 0xFFF08A1D, 0xFF2FA84F, 0xFF3D7BFF};
    static final String[] ACCENT_NAMES = {"Violet", "Cyan", "Rose", "Orange", "Vert", "Bleu"};
    // teintes de notes : [clair, sombre], index 0 = aucune (16 fonds)
    static final int[][] NOTE_COLORS = {
        {0, 0}, {0xFFE9E2FF, 0xFF2E2450}, {0xFFD8F3FA, 0xFF173F4A},
        {0xFFFFE0EC, 0xFF4A2136}, {0xFFFFEBCB, 0xFF4A3418},
        {0xFFDFF3DF, 0xFF1E4028}, {0xFFFFF3B8, 0xFF47401A},
        {0xFFE3E8FF, 0xFF26305A}, {0xFFFFE3D3, 0xFF4A2C1A},
        {0xFFD9F2E4, 0xFF17402E}, {0xFFF3E2FF, 0xFF3A2150},
        {0xFFE8E8EC, 0xFF2C2C33}, {0xFFFFD6D6, 0xFF4A1F24},
        {0xFFD6F0FF, 0xFF1A3550}, {0xFFF7E8C9, 0xFF453A1C},
        {0xFFE2F5D8, 0xFF27401A},
    };
    static final String[] NOTE_COLOR_NAMES = {"Aucune", "Violet", "Cyan", "Rose",
            "Orange", "Vert", "Jaune", "Bleu", "Pêche", "Menthe", "Lilas",
            "Gris", "Rouge doux", "Ciel", "Sable", "Pomme"};
    // dégradés de fond : [début, fin] par thème, index 0 = aucun
    static final int[][][] NOTE_GRADIENTS = {
        {{0, 0}, {0, 0}},
        {{0xFFE9E2FF, 0xFFD8F3FA}, {0xFF2E2450, 0xFF173F4A}},
        {{0xFFFFE0EC, 0xFFFFEBCB}, {0xFF4A2136, 0xFF4A3418}},
        {{0xFFDFF3DF, 0xFFD8F3FA}, {0xFF1E4028, 0xFF173F4A}},
        {{0xFFFFF3B8, 0xFFFFE0EC}, {0xFF47401A, 0xFF4A2136}},
        {{0xFFE3E8FF, 0xFFF3E2FF}, {0xFF26305A, 0xFF3A2150}},
        {{0xFFFFE3D3, 0xFFFFF3B8}, {0xFF4A2C1A, 0xFF47401A}},
    };
    static final String[] GRADIENT_NAMES = {"Aucun", "Violet-cyan", "Rose-orange",
            "Vert-cyan", "Jaune-rose", "Bleu-lilas", "Pêche-jaune"};
    static final String[] PATTERN_NAMES = {"Aucun motif", "Points", "Grille", "Lignes"};
    static final String[] FONT_NAMES = {"Sans", "Serif", "Mono", "Manuscrite", "Condensée"};
    static final int[] TEXT_COLORS = {0xFF7C5CFF, 0xFF00A8C8, 0xFFE5488C, 0xFFF08A1D,
            0xFF2FA84F, 0xFF3D7BFF, 0xFFD6455B, 0xFF8A6D3B};
    static final String[] TEXT_COLOR_NAMES = {"Violet", "Cyan", "Rose", "Orange",
            "Vert", "Bleu", "Rouge", "Brun"};
    static final int[] HIGHLIGHT_COLORS = {0xFFFFE082, 0xFFA5D6A7, 0xFF90CAF9,
            0xFFF48FB1, 0xFFCE93D8, 0xFFFFCC80};
    static final String[] HIGHLIGHT_NAMES = {"Jaune", "Vert", "Bleu", "Rose", "Violet", "Orange"};

    Core.Data data = new Data();
    SharedPreferences prefs;
    Handler handler = new Handler(Looper.getMainLooper());

    // état d'écran
    String screen = "home"; // home, editor, settings, labels
    Core.View filterView = Core.View.HOME;
    String filterLabelId = null;
    String filterTag = null;
    String query = "";
    Sort sort = Sort.MODIFIED;
    boolean grid = true;
    int renderLimit = RENDER_STEP;
    Set<String> selection = new HashSet<>();
    String editingId = null;
    boolean editingIsNew = false;
    int homeScrollY = 0;
    ScrollView homeScroll;

    // palette courante
    boolean dark;
    int accent, bg, surface, surface2, ink, muted, border;

    FrameLayout root;
    LinearLayout undoBar;
    Runnable undoAction;
    Runnable hideUndo;

    // mise à jour directe
    boolean updateCheckedThisSession = false;
    boolean updateCheckRunning = false;
    File pendingInstallFile = null;

    // éditeur
    EditText titleEdit, bodyEdit;
    TextView savedLabel, statsLabel;
    FrameLayout editorFrame;
    ScrollView editorScroll;
    LinearLayout infoBox, suggestBar;
    String lastKnownTitle = "";
    /** Styles en attente de frappe (curseur sans sélection) : type -> valeur. */
    final Map<String, Integer> pendingRich = new LinkedHashMap<>();
    String toolbarPanel = "texte"; // texte, liste, fond, "" = fermé
    LinearLayout toolbarBox;
    boolean transformingText = false; // garde anti-récursion (retour ligne, raccourcis)
    // annuler/refaire de l'éditeur : instantanés [titre, corps, spans, curseur]
    final java.util.ArrayDeque<Object[]> undoStack = new java.util.ArrayDeque<>();
    final java.util.ArrayDeque<Object[]> redoStack = new java.util.ArrayDeque<>();
    long lastUndoPush = 0;
    boolean restoringUndo = false;
    boolean applyingSpan = false;
    Runnable autosave;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("nota", MODE_PRIVATE);
        sort = Sort.values()[clamp(prefs.getInt("sort", 0), 0, 2)];
        grid = prefs.getBoolean("grid", true);
        loadData();
        int purged = data.purgeTrash(System.currentTimeMillis(), trashDays());
        if (purged > 0) saveData();
        computePalette();
        root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        // Bord à bord (targetSdk 35) : sans ces marges, la barre du haut de
        // l'appli se superpose à l'heure et aux icônes système, et la barre
        // du bas à la barre de gestes / au clavier.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars()
                                | WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                top = bars.top; left = bars.left; right = bars.right;
                bottom = Math.max(bars.bottom, ime.bottom);
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(left, top, right, bottom);
            return insets;
        });
        setContentView(root);
        Intent intent = getIntent();
        if (saved == null && Intent.ACTION_SEND.equals(intent.getAction())
                && intent.getType() != null && intent.getType().startsWith("text/")) {
            handleShareIn(intent);
        } else {
            showHome(false);
        }
        // Vérification discrète à l'ouverture, sans jamais bloquer l'appli.
        handler.postDelayed(this::checkForUpdateOnOpen, 800);
    }

    @Override protected void onResume() {
        super.onResume();
        // Retour de l'écran d'autorisation d'installation : on enchaîne.
        if (pendingInstallFile != null && canInstallPackages()) {
            File apk = pendingInstallFile;
            pendingInstallFile = null;
            launchInstaller(apk);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (Intent.ACTION_SEND.equals(intent.getAction())) handleShareIn(intent);
    }

    @Override protected void onPause() {
        super.onPause();
        if ("editor".equals(screen)) saveEditor(false);
    }

    @Override public void onBackPressed() {
        if (!selection.isEmpty()) { selection.clear(); showHome(true); return; }
        if ("editor".equals(screen)) { closeEditor(); return; }
        if ("settings".equals(screen) || "labels".equals(screen)
                || "tags".equals(screen) || "graph".equals(screen)) { showHome(true); return; }
        if (filterView != Core.View.HOME || filterLabelId != null || filterTag != null) {
            filterView = Core.View.HOME; filterLabelId = null; filterTag = null; showHome(false); return;
        }
        super.onBackPressed();
    }

    // ------------------------------------------------------------- données

    File dataFile() { return new File(getFilesDir(), "nota.json"); }

    void loadData() {
        File f = dataFile();
        if (!f.exists()) { data = new Data(); return; }
        try {
            byte[] bytes = readAll(new FileInputStream(f));
            data = Core.fromJson(new String(bytes, StandardCharsets.UTF_8));
            return;
        } catch (Exception e) {
            // jamais de perte silencieuse : copie du fichier illisible conservée
            try {
                File backup = new File(getFilesDir(), "nota-illisible-" + System.currentTimeMillis() + ".json");
                copyFile(f, backup);
            } catch (Exception ignored) {}
        }
        // repli sur la dernière sauvegarde saine (.bak) avant de repartir à vide
        File bak = new File(getFilesDir(), "nota.json.bak");
        if (bak.exists()) {
            try {
                data = Core.fromJson(new String(readAll(new FileInputStream(bak)), StandardCharsets.UTF_8));
                handler.post(() -> showMessage("Fichier de notes illisible : dernière sauvegarde saine restaurée."));
                return;
            } catch (Exception ignored) {}
        }
        data = new Data();
        handler.post(() -> showMessage("Fichier de notes illisible : copie de secours conservée, Nota repart à vide."));
    }

    void saveData() {
        try {
            byte[] bytes = Core.toJson(data).getBytes(StandardCharsets.UTF_8);
            File tmp = new File(getFilesDir(), "nota.json.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
                out.getFD().sync(); // sur le disque avant le renommage
            }
            File target = dataFile();
            File bak = new File(getFilesDir(), "nota.json.bak");
            if (target.exists()) copyFile(target, bak); // dernière version saine
            if (!tmp.renameTo(target)) {
                // renommage impossible : écriture directe, le .bak reste le filet
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(bytes);
                    out.getFD().sync();
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Exception e) {
            showMessage("Échec d'enregistrement local : " + e.getMessage());
        }
    }

    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int r;
        try (InputStream i = in) { while ((r = i.read(buf)) != -1) bos.write(buf, 0, r); }
        return bos.toByteArray();
    }
    static void copyFile(File a, File b) throws Exception {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[8192]; int r;
            while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
        }
    }

    int trashDays() { return prefs.getInt("trashDays", 30); }

    void computePalette() {
        String theme = prefs.getString("theme", "system");
        boolean systemDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = "dark".equals(theme) || ("system".equals(theme) && systemDark);
        accent = ACCENTS[clamp(prefs.getInt("accent", 0), 0, ACCENTS.length - 1)];
        if (dark) {
            bg = 0xFF0E1018; surface = 0xFF1A1D2A; surface2 = 0xFF242839;
            ink = 0xFFF2F3FA; muted = 0xFF9AA0B5; border = 0xFF2E3348;
        } else {
            bg = 0xFFF6F6FB; surface = 0xFFFFFFFF; surface2 = 0xFFECECF4;
            ink = 0xFF191B26; muted = 0xFF6B7086; border = 0xFFE0E1EC;
        }
        Window w = getWindow();
        w.setStatusBarColor(bg); w.setNavigationBarColor(bg);
        w.getDecorView().setSystemUiVisibility(dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    static int clamp(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ------------------------------------------------------------- fabrique UI

    GradientDrawable rounded(int fill, float radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sizeSp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    int onAccent() {
        double lum = (0.299 * Color.red(accent) + 0.587 * Color.green(accent)
                + 0.114 * Color.blue(accent)) / 255.0;
        return lum > 0.62 ? 0xFF191B26 : Color.WHITE;
    }

    TextView chip(String label, boolean active) {
        TextView t = text(label, 13.5f, active ? onAccent() : ink, active);
        t.setPadding(dp(14), dp(11), dp(14), dp(11));
        t.setBackground(rounded(active ? accent : surface, 999, border, active ? 0 : 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    TextView iconBtn(String glyph, String desc) {
        TextView t = text(glyph, 19, ink, false);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(desc);
        t.setBackground(rounded(surface, 999, border, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(46), dp(46));
        lp.leftMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    /** Icône dessinée maison (pas d'émoji) : pin, palette, tag, menu, retour, graphe, calendrier, palette d'actions, plus. */
    final class IconView extends View {
        final String kind; boolean active;
        IconView(String kind, boolean active) { super(MainActivity.this); this.kind = kind; this.active = active; }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, u = Math.min(w, h) / 24f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.9f * u);
            p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(active ? accent : ink);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setStyle(Paint.Style.FILL); fill.setColor(active ? accent : ink);
            switch (kind) {
                case "pin": {
                    Path path = new Path();
                    path.moveTo(cx - 5 * u, cy - 8 * u); path.lineTo(cx + 5 * u, cy - 8 * u);
                    path.lineTo(cx + 3 * u, cy - 1 * u); path.lineTo(cx + 7 * u, cy + 3 * u);
                    path.lineTo(cx + 1.5f * u, cy + 3 * u); path.lineTo(cx, cy + 9 * u);
                    path.lineTo(cx - 1.5f * u, cy + 3 * u); path.lineTo(cx - 7 * u, cy + 3 * u);
                    path.lineTo(cx - 3 * u, cy - 1 * u); path.close();
                    if (active) cv.drawPath(path, fill); else cv.drawPath(path, p);
                    break; }
                case "palette":
                    cv.drawCircle(cx, cy, 8 * u, p);
                    cv.drawCircle(cx - 3.5f * u, cy - 3 * u, 1.6f * u, fill);
                    cv.drawCircle(cx + 3.5f * u, cy - 3 * u, 1.6f * u, fill);
                    cv.drawCircle(cx, cy + 3.5f * u, 1.6f * u, fill);
                    break;
                case "tag": {
                    Path path = new Path();
                    path.moveTo(cx - 8 * u, cy - 3 * u); path.lineTo(cx - 3 * u, cy - 8 * u);
                    path.lineTo(cx + 8 * u, cy - 8 * u); path.lineTo(cx + 8 * u, cy + 3 * u);
                    path.lineTo(cx - 3 * u, cy + 8 * u); path.close();
                    cv.drawPath(path, p);
                    cv.drawCircle(cx + 4.5f * u, cy - 4.5f * u, 1.7f * u, fill);
                    break; }
                case "menu":
                    for (int i = -1; i <= 1; i++) cv.drawCircle(cx, cy + i * 5.5f * u, 1.8f * u, fill);
                    break;
                case "back":
                    cv.drawLine(cx + 5 * u, cy - 7 * u, cx - 5 * u, cy, p);
                    cv.drawLine(cx - 5 * u, cy, cx + 5 * u, cy + 7 * u, p);
                    break;
                case "graph": {
                    float[][] pts = {{-6,-5},{5,-7},{7,4},{-4,7},{0,0}};
                    int[][] edges = {{0,4},{1,4},{2,4},{3,4},{0,1},{2,3}};
                    for (int[] e : edges) cv.drawLine(cx + pts[e[0]][0] * u, cy + pts[e[0]][1] * u,
                            cx + pts[e[1]][0] * u, cy + pts[e[1]][1] * u, p);
                    for (float[] pt : pts) cv.drawCircle(cx + pt[0] * u, cy + pt[1] * u, 2.4f * u, fill);
                    break; }
                case "calendar":
                    cv.drawRoundRect(new RectF(cx - 8 * u, cy - 7 * u, cx + 8 * u, cy + 8 * u), 2.5f * u, 2.5f * u, p);
                    cv.drawLine(cx - 8 * u, cy - 2 * u, cx + 8 * u, cy - 2 * u, p);
                    cv.drawLine(cx - 4 * u, cy - 10 * u, cx - 4 * u, cy - 5 * u, p);
                    cv.drawLine(cx + 4 * u, cy - 10 * u, cx + 4 * u, cy - 5 * u, p);
                    cv.drawCircle(cx, cy + 3.5f * u, 1.8f * u, fill);
                    break;
                case "command":
                    cv.drawRoundRect(new RectF(cx - 8 * u, cy - 8 * u, cx + 8 * u, cy + 8 * u), 4 * u, 4 * u, p);
                    cv.drawLine(cx - 4 * u, cy - 2.5f * u, cx - 1 * u, cy, p);
                    cv.drawLine(cx - 1 * u, cy, cx - 4 * u, cy + 2.5f * u, p);
                    cv.drawLine(cx + 1.5f * u, cy + 3 * u, cx + 4.5f * u, cy + 3 * u, p);
                    break;
                default:
                    cv.drawLine(cx, cy - 7 * u, cx, cy + 7 * u, p);
                    cv.drawLine(cx - 7 * u, cy, cx + 7 * u, cy, p);
            }
        }
    }

    View iconBtnDrawn(String kind, String desc, boolean active) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setContentDescription(desc);
        wrap.setBackground(rounded(surface, 999, active ? accent : border, active ? 2 : 1));
        IconView icon = new IconView(kind, active);
        icon.setLayoutParams(new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        wrap.addView(icon);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(46), dp(46));
        lp.leftMargin = dp(8);
        wrap.setLayoutParams(lp);
        wrap.setClickable(true); wrap.setFocusable(true);
        return wrap;
    }

    LinearLayout column(int pad) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        return l;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    View spacer(int hDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(hDp)));
        return v;
    }

    void setScreen(View content, boolean animate) {
        root.removeAllViews();
        root.setBackgroundColor(bg);
        content.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content);
        undoBar = null;
        if (animate) {
            content.setAlpha(0f); content.setTranslationY(dp(14));
            content.animate().alpha(1f).translationY(0).setDuration(220).start();
        }
    }

    /** Barre de message dans l'écran (pas de toast système), avec annulation optionnelle. */
    void showUndo(String message, Runnable undo) {
        if (undoBar != null) root.removeView(undoBar);
        if (hideUndo != null) handler.removeCallbacks(hideUndo);
        undoAction = undo;
        undoBar = row();
        undoBar.setPadding(dp(16), dp(12), dp(10), dp(12));
        undoBar.setBackground(rounded(dark ? 0xFF2A2F45 : 0xFF23263A, 18, 0, 0));
        undoBar.setElevation(dp(6));
        TextView msg = text(message, 14, Color.WHITE, false);
        msg.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        undoBar.addView(msg);
        if (undo != null) {
            TextView btn = text("Annuler", 14.5f, 0xFFB9A8FF, true);
            btn.setPadding(dp(12), dp(6), dp(12), dp(6));
            btn.setOnClickListener(v -> {
                if (undoAction != null) undoAction.run();
                dismissUndo();
            });
            undoBar.addView(btn);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.leftMargin = dp(14); lp.rightMargin = dp(14); lp.bottomMargin = dp(92);
        undoBar.setLayoutParams(lp);
        undoBar.setAlpha(0f); undoBar.setTranslationY(dp(10));
        root.addView(undoBar);
        undoBar.animate().alpha(1f).translationY(0).setDuration(200).start();
        hideUndo = this::dismissUndo;
        handler.postDelayed(hideUndo, 6000);
    }
    void showMessage(String message) { showUndo(message, null); }
    void dismissUndo() {
        if (undoBar != null) { root.removeView(undoBar); undoBar = null; }
        undoAction = null;
    }

    // ------------------------------------------------------------- dialogues maison

    Dialog makeDialog(String title) {
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(rounded(surface, 24, border, 1));
        }
        LinearLayout box = column(20);
        box.setMinimumWidth(dp(300));
        if (title != null) {
            box.addView(text(title, 18, ink, true));
            box.addView(spacer(12));
        }
        dlg.setContentView(box);
        dialogBoxes.put(dlg, box);
        return dlg;
    }
    final Map<Dialog, LinearLayout> dialogBoxes = new java.util.WeakHashMap<>();
    LinearLayout dialogBox(Dialog dlg) { return dialogBoxes.get(dlg); }

    void dialogOption(LinearLayout box, Dialog dlg, String label, Runnable action) {
        TextView t = text(label, 16, ink, false);
        t.setPadding(dp(6), dp(14), dp(6), dp(14));
        t.setMinHeight(dp(48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setOnClickListener(v -> { dlg.dismiss(); action.run(); });
        box.addView(t);
    }

    void confirmDialog(String title, String message, String confirmLabel, Runnable action) {
        Dialog dlg = makeDialog(title);
        LinearLayout box = dialogBox(dlg);
        box.addView(text(message, 15, muted, false));
        box.addView(spacer(18));
        LinearLayout r = row(); r.setGravity(Gravity.END);
        TextView cancel = text("Annuler", 15.5f, muted, true);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        cancel.setOnClickListener(v -> dlg.dismiss());
        TextView ok = text(confirmLabel, 15.5f, Color.WHITE, true);
        ok.setPadding(dp(18), dp(10), dp(18), dp(10));
        ok.setBackground(rounded(0xFFD6455B, 999, 0, 0));
        ok.setOnClickListener(v -> { dlg.dismiss(); action.run(); });
        r.addView(cancel); r.addView(ok);
        box.addView(r);
        dlg.show();
    }

    /** Encadré maison : message + bouton principal (accent) + bouton secondaire optionnel. */
    void messageDialog(String title, String message, String okLabel,
                       String cancelLabel, Runnable action) {
        messageDialog(title, message, okLabel, cancelLabel, action, null);
    }

    void messageDialog(String title, String message, String okLabel,
                       String cancelLabel, Runnable action, Runnable cancelAction) {
        Dialog dlg = makeDialog(title);
        LinearLayout box = dialogBox(dlg);
        TextView msg = text(message, 15, muted, false);
        msg.setLineSpacing(0, 1.25f);
        box.addView(msg);
        box.addView(spacer(18));
        LinearLayout r = row(); r.setGravity(Gravity.END);
        if (cancelLabel != null) {
            TextView cancel = text(cancelLabel, 15.5f, muted, true);
            cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
            cancel.setOnClickListener(v -> {
                dlg.dismiss();
                if (cancelAction != null) cancelAction.run();
            });
            r.addView(cancel);
        }
        TextView ok = text(okLabel, 15.5f, Color.WHITE, true);
        ok.setPadding(dp(18), dp(10), dp(18), dp(10));
        ok.setBackground(rounded(accent, 999, 0, 0));
        ok.setOnClickListener(v -> { dlg.dismiss(); if (action != null) action.run(); });
        r.addView(ok);
        box.addView(r);
        dlg.show();
    }

    interface InputCallback { void onInput(String value); }
    void inputDialog(String title, String initial, String hint, InputCallback cb) {
        Dialog dlg = makeDialog(title);
        LinearLayout box = dialogBox(dlg);
        EditText input = new EditText(this);
        input.setText(initial); input.setHint(hint);
        input.setTextColor(ink); input.setHintTextColor(muted);
        input.setSingleLine(true);
        input.setBackground(rounded(surface2, 14, border, 1));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.addView(input);
        box.addView(spacer(16));
        LinearLayout r = row(); r.setGravity(Gravity.END);
        TextView cancel = text("Annuler", 15.5f, muted, true);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        cancel.setOnClickListener(v -> dlg.dismiss());
        TextView ok = text("Valider", 15.5f, Color.WHITE, true);
        ok.setPadding(dp(18), dp(10), dp(18), dp(10));
        ok.setBackground(rounded(accent, 999, 0, 0));
        ok.setOnClickListener(v -> { dlg.dismiss(); cb.onInput(input.getText().toString().trim()); });
        r.addView(cancel); r.addView(ok);
        box.addView(r);
        dlg.show();
        input.requestFocus();
        input.setSelection(input.getText().length());
    }

    void colorDialog(int current, java.util.function.IntConsumer pick) {
        Dialog dlg = makeDialog("Couleur de la note");
        LinearLayout box = dialogBox(dlg);
        LinearLayout gridRow = row();
        for (int i = 0; i < NOTE_COLORS.length; i++) {
            final int idx = i;
            TextView c = text(i == current ? "✓" : "", 16, ink, true);
            c.setGravity(Gravity.CENTER);
            int fill = i == 0 ? surface2 : NOTE_COLORS[i][dark ? 1 : 0];
            c.setBackground(rounded(fill, 999, i == current ? accent : border, i == current ? 2 : 1));
            c.setContentDescription(NOTE_COLOR_NAMES[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
            lp.rightMargin = dp(6);
            c.setLayoutParams(lp);
            c.setOnClickListener(v -> { dlg.dismiss(); pick.accept(idx); });
            gridRow.addView(c);
            if (i % 8 == 7 && i < NOTE_COLORS.length - 1) { box.addView(gridRow); box.addView(spacer(10)); gridRow = row(); }
        }
        box.addView(gridRow);
        dlg.show();
    }

    // ------------------------------------------------------------- accueil

    String homeTitle() {
        if (filterTag != null) return "#" + filterTag;
        if (filterLabelId != null) {
            Label l = data.labelById(filterLabelId);
            return l == null ? "Nota" : l.name;
        }
        switch (filterView) {
            case PINNED: return "Épinglées";
            case LISTS: return "Listes";
            case ARCHIVE: return "Archive";
            case TRASH: return "Corbeille";
            default: return "Nota";
        }
    }

    void showHome(boolean keepScroll) {
        screen = "home"; editingId = null;
        if (!keepScroll) { homeScrollY = 0; renderLimit = RENDER_STEP; }
        FrameLayout frame = new FrameLayout(this);
        LinearLayout page = column(0);
        page.setPadding(dp(16), dp(14), dp(16), 0);

        // en-tête / barre de sélection
        if (!selection.isEmpty()) {
            page.addView(selectionBar());
        } else {
            LinearLayout head = row();
            TextView title = text(homeTitle(), 25, ink, true);
            title.setMaxLines(1);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            head.addView(title);
            View daily = iconBtnDrawn("calendar", "Note du jour", false);
            daily.setOnClickListener(v -> openDailyNote());
            head.addView(daily);
            View graph = iconBtnDrawn("graph", "Graphe des notes", false);
            graph.setOnClickListener(v -> showGraph());
            head.addView(graph);
            View palette = iconBtnDrawn("command", "Palette d'actions", false);
            palette.setOnClickListener(v -> commandPalette());
            head.addView(palette);
            View menu = iconBtnDrawn("menu", "Menu", false);
            menu.setOnClickListener(v -> homeMenu());
            head.addView(menu);
            page.addView(head);
            page.addView(spacer(12));
            // recherche
            EditText search = new EditText(this);
            search.setHint("Rechercher… (tag:, libellé:, épinglée, liste)");
            search.setContentDescription("Rechercher une note");
            search.setText(query);
            search.setTextColor(ink); search.setHintTextColor(muted);
            search.setSingleLine(true);
            search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            search.setBackground(rounded(surface, 999, border, 1));
            search.setPadding(dp(18), dp(11), dp(18), dp(11));
            search.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(Editable s) {
                    String q = s.toString();
                    if (q.equals(query)) return;
                    query = q; renderLimit = RENDER_STEP;
                    handler.post(() -> refreshCardsOnly(search));
                }
            });
            page.addView(search);
            page.addView(spacer(12));
            // filtres
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = row();
            chips.addView(filterChip("Tout", filterView == Core.View.HOME && filterLabelId == null,
                    () -> { filterView = Core.View.HOME; filterLabelId = null; filterTag = null; showHome(false); }));
            chips.addView(filterChip("Épinglées", filterView == Core.View.PINNED,
                    () -> { filterView = Core.View.PINNED; filterLabelId = null; filterTag = null; showHome(false); }));
            chips.addView(filterChip("Listes", filterView == Core.View.LISTS,
                    () -> { filterView = Core.View.LISTS; filterLabelId = null; filterTag = null; showHome(false); }));
            for (Label l : data.labels) {
                final Label lab = l;
                chips.addView(filterChip(l.name, l.id.equals(filterLabelId) && filterTag == null,
                        () -> { filterView = Core.View.HOME; filterLabelId = lab.id; filterTag = null; showHome(false); }));
            }
            java.util.List<String[]> tags = Core.tagCounts(data);
            for (int i = 0; i < Math.min(tags.size(), 12); i++) {
                final String tag = tags.get(i)[0];
                chips.addView(filterChip("#" + tag, tag.equals(filterTag),
                        () -> { filterView = Core.View.HOME; filterLabelId = null; filterTag = tag; showHome(false); }));
            }
            hsv.addView(chips);
            page.addView(hsv);
            page.addView(spacer(6));
        }

        homeScroll = new ScrollView(this);
        homeScroll.setVerticalScrollBarEnabled(false);
        LinearLayout cardsBox = column(0);
        cardsBox.setTag("cards");
        cardsBox.setPadding(0, dp(6), 0, dp(110));
        homeScroll.addView(cardsBox);
        homeScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(homeScroll);
        frame.addView(page);

        // bouton +
        if (filterView != Core.View.TRASH && selection.isEmpty()) {
            TextView fab = text("+", 30, Color.WHITE, false);
            fab.setGravity(Gravity.CENTER);
            fab.setContentDescription("Nouvelle note");
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR, new int[]{accent, 0xFF00B8D9});
            g.setCornerRadius(dp(20));
            fab.setBackground(g);
            fab.setElevation(dp(8));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(62), dp(62));
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            lp.rightMargin = dp(20); lp.bottomMargin = dp(24);
            fab.setLayoutParams(lp);
            fab.setOnClickListener(v -> newNote());
            fab.setOnLongClickListener(v -> { commandPalette(); return true; });
            frame.addView(fab);
        }
        setScreen(frame, !keepScroll);
        fillCards(cardsBox);
        if (keepScroll && homeScrollY > 0)
            homeScroll.post(() -> homeScroll.scrollTo(0, homeScrollY));
    }

    TextView filterChip(String label, boolean active, Runnable action) {
        TextView c = chip(label, active);
        c.setOnClickListener(v -> action.run());
        return c;
    }

    /** Recherche : on ne reconstruit que les cartes, le champ garde le focus. */
    void refreshCardsOnly(EditText search) {
        if (!"home".equals(screen) || homeScroll == null) return;
        LinearLayout cardsBox = (LinearLayout) homeScroll.getChildAt(0);
        fillCards(cardsBox);
        homeScroll.scrollTo(0, 0);
    }

    void fillCards(LinearLayout box) {
        box.removeAllViews();
        List<Note> notes = Core.filter(data, filterView, filterLabelId, query, sort);
        if (filterTag != null) {
            String want = Core.normalize(filterTag);
            notes.removeIf(n -> Core.extractTags(n.body).stream()
                    .noneMatch(t -> Core.normalize(t).equals(want)));
        }
        if (notes.isEmpty()) {
            TextView empty = text(emptyMessage(), 16, muted, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(70), dp(24), dp(24));
            box.addView(empty);
            return;
        }
        int shown = Math.min(notes.size(), renderLimit);
        if (grid) {
            LinearLayout cols = row();
            cols.setGravity(Gravity.TOP);
            LinearLayout left = column(0), right = column(0);
            left.setPadding(0, 0, dp(5), 0); right.setPadding(dp(5), 0, 0, 0);
            left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            long leftH = 0, rightH = 0;
            for (int i = 0; i < shown; i++) {
                Note n = notes.get(i);
                long est = 60 + Math.min(400, n.body.length() / 2) + n.title.length();
                if (leftH <= rightH) { left.addView(noteCard(n)); leftH += est; }
                else { right.addView(noteCard(n)); rightH += est; }
            }
            cols.addView(left); cols.addView(right);
            box.addView(cols);
        } else {
            for (int i = 0; i < shown; i++) box.addView(noteCard(notes.get(i)));
        }
        if (notes.size() > shown) {
            TextView more = text("Afficher plus (" + (notes.size() - shown) + " restantes)", 15, accent, true);
            more.setGravity(Gravity.CENTER);
            more.setPadding(dp(12), dp(16), dp(12), dp(16));
            more.setOnClickListener(v -> {
                homeScrollY = homeScroll.getScrollY();
                renderLimit += RENDER_STEP;
                fillCards(box);
                homeScroll.post(() -> homeScroll.scrollTo(0, homeScrollY));
            });
            box.addView(more);
        }
    }

    String emptyMessage() {
        if (!query.trim().isEmpty()) return "Aucune note ne correspond à « " + query.trim() + " ».";
        switch (filterView) {
            case PINNED: return "Aucune note épinglée.\nÉpingle une note pour la garder sous la main.";
            case LISTS: return "Aucune liste à cocher pour l'instant.";
            case ARCHIVE: return "L'archive est vide.";
            case TRASH: return "La corbeille est vide.";
            default:
                if (filterTag != null) return "Aucune note avec le tag #" + filterTag + ".";
                return filterLabelId != null ? "Aucune note avec ce libellé."
                        : "Aucune note pour l'instant.\nTouche + pour écrire la première.";
        }
    }

    int noteFill(Note n) {
        if (n.bgCustom != 0) return n.bgCustom;
        if (n.bgGradient > 0 && n.bgGradient < NOTE_GRADIENTS.length)
            return NOTE_GRADIENTS[n.bgGradient][dark ? 1 : 0][0];
        if (n.color > 0 && n.color < NOTE_COLORS.length) return NOTE_COLORS[n.color][dark ? 1 : 0];
        return surface;
    }

    /** Luminance relative 0..1 d'une couleur ARGB. */
    static double luminance(int color) {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color)) / 255.0;
    }

    /** Couleur de texte lisible sur le fond de la note (contraste automatique). */
    int noteInk(Note n) {
        if (n.bgCustom == 0 && n.bgGradient == 0 && n.color == 0) return ink;
        return luminance(noteFill(n)) > 0.55 ? 0xFF191B26 : 0xFFF2F3FA;
    }
    int noteMuted(Note n) {
        if (n.bgCustom == 0 && n.bgGradient == 0 && n.color == 0) return muted;
        return luminance(noteFill(n)) > 0.55 ? 0xFF5A5E73 : 0xFFB9BED6;
    }

    Typeface noteTypeface(Note n, boolean bold) {
        Typeface base;
        switch (n.font) {
            case 1: base = Typeface.SERIF; break;
            case 2: base = Typeface.MONOSPACE; break;
            case 3: base = Typeface.create("cursive", Typeface.NORMAL); break;
            case 4: base = Typeface.create("sans-serif-condensed", Typeface.NORMAL); break;
            default: base = Typeface.DEFAULT;
        }
        return bold ? Typeface.create(base, Typeface.BOLD) : base;
    }

    float editorTextSize() {
        int idx = clamp(prefs.getInt("defaultTextSize", 1), 0, 2);
        return new float[]{14.5f, 16.5f, 19f}[idx];
    }

    /**
     * Fond de note dessiné maison : couleur unie ou dégradé, motif discret
     * (points, grille, lignes de cahier), coins arrondis optionnels.
     */
    final class NoteBackground extends android.graphics.drawable.Drawable {
        final Note note; final float radiusDp; final boolean selected;
        NoteBackground(Note n, float radiusDp, boolean selected) {
            this.note = n; this.radiusDp = radiusDp; this.selected = selected;
        }
        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            RectF rect = new RectF(b);
            float r = dp(radiusDp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (note.bgCustom == 0 && note.bgGradient > 0
                    && note.bgGradient < NOTE_GRADIENTS.length) {
                int[] pair = NOTE_GRADIENTS[note.bgGradient][dark ? 1 : 0];
                p.setShader(new android.graphics.LinearGradient(b.left, b.top, b.right, b.bottom,
                        pair[0], pair[1], android.graphics.Shader.TileMode.CLAMP));
            } else {
                p.setColor(noteFill(note));
            }
            cv.drawRoundRect(rect, r, r, p);
            if (note.bgPattern != 0) {
                cv.save();
                Path clip = new Path();
                clip.addRoundRect(rect, r, r, Path.Direction.CW);
                cv.clipPath(clip);
                Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
                int base = noteInk(note);
                mp.setColor(Color.argb(28, Color.red(base), Color.green(base), Color.blue(base)));
                mp.setStrokeWidth(Math.max(1f, dp(1) * 0.7f));
                float step = dp(26);
                if (note.bgPattern == 1) { // points
                    mp.setStyle(Paint.Style.FILL);
                    for (float y = b.top + step; y < b.bottom; y += step)
                        for (float x = b.left + step; x < b.right; x += step)
                            cv.drawCircle(x, y, dp(1.6f), mp);
                } else if (note.bgPattern == 2) { // grille
                    for (float x = b.left + step; x < b.right; x += step)
                        cv.drawLine(x, b.top, x, b.bottom, mp);
                    for (float y = b.top + step; y < b.bottom; y += step)
                        cv.drawLine(b.left, y, b.right, y, mp);
                } else { // lignes façon cahier
                    float lineStep = dp(30);
                    for (float y = b.top + lineStep; y < b.bottom; y += lineStep)
                        cv.drawLine(b.left, y, b.right, y, mp);
                }
                cv.restore();
            }
            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(selected ? 2 : 1));
            stroke.setColor(selected ? accent : border);
            RectF inset = new RectF(b.left + stroke.getStrokeWidth() / 2f,
                    b.top + stroke.getStrokeWidth() / 2f,
                    b.right - stroke.getStrokeWidth() / 2f,
                    b.bottom - stroke.getStrokeWidth() / 2f);
            cv.drawRoundRect(inset, r, r, stroke);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    void applyNoteBackground(View v, Note n, float radiusDp, boolean selected) {
        v.setBackground(new NoteBackground(n, radiusDp, selected));
    }

    View noteCard(Note n) {
        boolean selected = selection.contains(n.id);
        LinearLayout card = column(14);
        applyNoteBackground(card, n, 20, selected);
        card.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);

        LinearLayout head = row();
        if (!n.title.trim().isEmpty()) {
            TextView t = text(n.title.trim(), 16.5f, noteInk(n), true);
            t.setTypeface(noteTypeface(n, true));
            t.setMaxLines(2);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            head.addView(t);
        } else {
            View sp = new View(this);
            sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
            head.addView(sp);
        }
        if (selected) head.addView(text("✓", 17, accent, true));
        else if (n.pinned) {
            IconView pinIcon = new IconView("pin", true);
            pinIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(17), dp(17)));
            pinIcon.setContentDescription("Épinglée");
            head.addView(pinIcon);
        }
        if (head.getChildCount() > 1 || !n.title.trim().isEmpty()) {
            card.addView(head);
            card.addView(spacer(5));
        }
        addBodyPreview(card, n);
        if (!query.trim().isEmpty() && filterView != Core.View.TRASH) {
            String ex = Core.excerpt(n, query, 55);
            if (!ex.trim().isEmpty()) {
                card.addView(spacer(7));
                TextView exView = new TextView(this);
                exView.setText(highlightExcerpt(ex, query));
                exView.setTextSize(13); exView.setTextColor(noteMuted(n));
                exView.setMaxLines(2);
                exView.setBackground(rounded(surface2, 12, 0, 0));
                exView.setPadding(dp(10), dp(7), dp(10), dp(7));
                card.addView(exView);
            }
        }
        // tags
        java.util.List<String> noteTags = Core.extractTags(n.body);
        if (!noteTags.isEmpty()) {
            card.addView(spacer(8));
            HorizontalScrollView thsv = new HorizontalScrollView(this);
            thsv.setHorizontalScrollBarEnabled(false);
            LinearLayout tchips = row();
            for (String tag : noteTags) {
                TextView c = text("#" + tag, 11.5f, accent, true);
                c.setPadding(dp(9), dp(5), dp(9), dp(5));
                c.setBackground(rounded(surface2, 999, 0, 0));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(6);
                c.setLayoutParams(clp);
                c.setContentDescription("Filtrer par le tag " + tag);
                c.setOnClickListener(v -> {
                    if (!selection.isEmpty()) { card.performClick(); return; }
                    filterView = Core.View.HOME; filterLabelId = null; filterTag = tag;
                    showHome(false);
                });
                tchips.addView(c);
            }
            thsv.addView(tchips);
            card.addView(thsv);
        }
        // libellés
        if (!n.labelIds.isEmpty()) {
            card.addView(spacer(8));
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = row();
            for (String lid : n.labelIds) {
                Label l = data.labelById(lid);
                if (l == null) continue;
                TextView c = text(l.name, 11.5f, muted, false);
                c.setPadding(dp(9), dp(4), dp(9), dp(4));
                c.setBackground(rounded(surface2, 999, 0, 0));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(6);
                c.setLayoutParams(clp);
                chips.addView(c);
            }
            hsv.addView(chips);
            card.addView(hsv);
        }
        card.setOnClickListener(v -> {
            if (!selection.isEmpty()) {
                if (selected) selection.remove(n.id); else selection.add(n.id);
                homeScrollY = homeScroll.getScrollY();
                showHome(true);
            } else if (filterView == Core.View.TRASH) {
                trashNoteMenu(n);
            } else {
                homeScrollY = homeScroll.getScrollY();
                openEditor(n.id, false);
            }
        });
        card.setOnLongClickListener(v -> {
            if (selection.isEmpty()) {
                selection.add(n.id);
                homeScrollY = homeScroll.getScrollY();
                showHome(true);
                return true;
            }
            return false;
        });
        return card;
    }

    /** Aperçu rendu (styles, listes indentées), cases grandes et cliquables directement. */
    void addBodyPreview(LinearLayout card, Note n) {
        if (n.body.trim().isEmpty()) {
            if (n.title.trim().isEmpty()) card.addView(text("Note vide", 14.5f, noteMuted(n), false));
            return;
        }
        String[] lines = n.body.split("\n", -1);
        int offset = 0, shownLines = 0;
        StringBuilder block = new StringBuilder();
        int blockStart = 0;
        for (int i = 0; i < lines.length && shownLines < 9; i++) {
            String line = lines[i];
            int lineStart = offset; offset += line.length() + 1;
            Core.ListLine ll = Core.parseListLine(line);
            if (ll != null) {
                flushBlock(card, n, block, blockStart);
                block.setLength(0); blockStart = lineStart;
                final int lineIndex = i;
                boolean check = ll.kind == Core.ListLine.CHECK;
                boolean done = check && ll.checked;
                LinearLayout r = row();
                r.setGravity(Gravity.TOP);
                r.setPadding(dp(4 + ll.indent * 18), 0, 0, 0);
                r.setMinimumHeight(dp(check ? 48 : 30));
                String glyph = check ? (done ? "☑" : "☐")
                        : ll.kind == Core.ListLine.NUMBER ? ll.number + "." : "•";
                TextView marker = text(glyph, check ? 23 : 15,
                        done ? accent : noteMuted(n), ll.kind == Core.ListLine.NUMBER);
                marker.setGravity(Gravity.CENTER);
                marker.setLayoutParams(new LinearLayout.LayoutParams(
                        dp(check ? 40 : 26), ViewGroup.LayoutParams.WRAP_CONTENT));
                if (check) marker.setContentDescription(done ? "Case cochée, toucher pour décocher"
                        : "Case à cocher, toucher pour cocher");
                r.addView(marker);
                TextView content = new TextView(this);
                content.setText(styledRange(n, lineStart + ll.contentStart,
                        lineStart + line.length(), done));
                content.setTextSize(14.5f);
                content.setTextColor(done ? noteMuted(n) : noteInk(n));
                content.setTypeface(noteTypeface(n, false));
                content.setLineSpacing(0, n.lineSpacing / 100f);
                content.setPadding(0, dp(check ? 11 : 4), 0, dp(check ? 11 : 4));
                content.setMaxLines(2);
                content.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                r.addView(content);
                if (check) {
                    r.setOnClickListener(v -> {
                        if (selection.isEmpty() && filterView != Core.View.TRASH) {
                            if (Core.toggleChecklistLine(n, lineIndex)) {
                                n.modifiedAt = System.currentTimeMillis();
                                saveData();
                                homeScrollY = homeScroll.getScrollY();
                                showHome(true);
                            }
                        } else {
                            card.performClick();
                        }
                    });
                }
                card.addView(r);
                shownLines++;
            } else {
                if (block.length() == 0) blockStart = lineStart;
                block.setLength(0);
                block.append(n.body, blockStart, lineStart + line.length());
                shownLines++;
            }
        }
        flushBlock(card, n, block, blockStart);
        if (lines.length > 9) card.addView(text("…", 14.5f, noteMuted(n), false));
    }

    void flushBlock(LinearLayout card, Note n, StringBuilder block, int blockStart) {
        if (block.length() == 0 || block.toString().trim().isEmpty()) return;
        TextView t = new TextView(this);
        t.setText(styledRange(n, blockStart, blockStart + block.length(), false));
        t.setTextSize(14.5f); t.setTextColor(noteInk(n));
        t.setTypeface(noteTypeface(n, false));
        t.setLineSpacing(0, n.lineSpacing / 100f);
        card.addView(t);
    }

    /** Applique les spans persistés sur une plage du corps. */
    CharSequence styledRange(Note n, int from, int to, boolean strike) {
        from = clamp(from, 0, n.body.length());
        to = clamp(to, from, n.body.length());
        SpannableString ss = new SpannableString(n.body.substring(from, to));
        for (Span sp : n.spans) {
            int a = Math.max(sp.start, from), b = Math.min(sp.end, to);
            if (a >= b) continue;
            Object span = makeSpan(sp.type, sp.value);
            if (span != null)
                ss.setSpan(span, a - from, b - from, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        String slice = n.body.substring(from, to);
        for (Core.Link l : Core.extractLinks(slice)) {
            ss.setSpan(new ForegroundColorSpan(accent), l.start, l.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new UnderlineSpan(), l.start, l.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        java.util.regex.Matcher tm = Core.TAG_PATTERN.matcher(slice);
        while (tm.find())
            ss.setSpan(new ForegroundColorSpan(accent), tm.start(), tm.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (strike && ss.length() > 0)
            ss.setSpan(new StrikethroughSpan(), 0, ss.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ss;
    }

    // ------------------------------------------------------------- sélection / menus

    View selectionBar() {
        LinearLayout bar = row();
        bar.setPadding(dp(6), dp(8), dp(6), dp(8));
        bar.setBackground(rounded(surface, 20, border, 1));
        TextView close = text("✕", 18, ink, false);
        close.setPadding(dp(10), dp(6), dp(10), dp(6));
        close.setOnClickListener(v -> { selection.clear(); showHome(true); });
        bar.addView(close);
        TextView count = text(selection.size() + (selection.size() > 1 ? " notes" : " note"), 16, ink, true);
        count.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(count);
        if (filterView == Core.View.TRASH) {
            bar.addView(selAction("Restaurer", () -> bulkRestore()));
            bar.addView(selAction("Supprimer", () -> bulkDeleteForever()));
        } else {
            bar.addView(selAction("Épingler", () -> bulkTogglePin()));
            bar.addView(selAction("Archiver", () -> bulkArchive()));
            bar.addView(selAction("Corbeille", () -> bulkTrash()));
        }
        LinearLayout wrap = column(0);
        wrap.addView(bar);
        wrap.addView(spacer(10));
        return wrap;
    }
    TextView selAction(String label, Runnable action) {
        TextView t = text(label, 14.5f, accent, true);
        t.setPadding(dp(10), dp(13), dp(10), dp(13));
        t.setContentDescription(label);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    List<Note> selectedNotes() {
        List<Note> out = new ArrayList<>();
        for (String id : selection) { Note n = data.byId(id); if (n != null) out.add(n); }
        return out;
    }
    Map<String, long[]> snapshot(List<Note> notes) {
        Map<String, long[]> snap = new LinkedHashMap<>();
        for (Note n : notes)
            snap.put(n.id, new long[]{n.pinned ? 1 : 0, n.archived ? 1 : 0, n.trashedAt});
        return snap;
    }
    Runnable restoreSnapshot(Map<String, long[]> snap) {
        return () -> {
            for (Map.Entry<String, long[]> e : snap.entrySet()) {
                Note n = data.byId(e.getKey());
                if (n == null) continue;
                n.pinned = e.getValue()[0] == 1;
                n.archived = e.getValue()[1] == 1;
                n.trashedAt = e.getValue()[2];
            }
            saveData(); showHome(true);
        };
    }
    void afterBulk(String message, Map<String, long[]> snap) {
        selection.clear();
        saveData(); showHome(true);
        showUndo(message, restoreSnapshot(snap));
    }
    void bulkTogglePin() {
        List<Note> notes = selectedNotes();
        Map<String, long[]> snap = snapshot(notes);
        boolean target = !notes.stream().allMatch(n -> n.pinned);
        for (Note n : notes) n.pinned = target;
        afterBulk(target ? "Notes épinglées" : "Notes désépinglées", snap);
    }
    void bulkArchive() {
        List<Note> notes = selectedNotes();
        Map<String, long[]> snap = snapshot(notes);
        boolean target = filterView != Core.View.ARCHIVE;
        for (Note n : notes) { n.archived = target; if (target) n.pinned = false; }
        afterBulk(target ? "Notes archivées" : "Notes désarchivées", snap);
    }
    void bulkTrash() {
        List<Note> notes = selectedNotes();
        Map<String, long[]> snap = snapshot(notes);
        long now = System.currentTimeMillis();
        for (Note n : notes) { n.trashedAt = now; n.pinned = false; }
        afterBulk(notes.size() > 1 ? "Notes mises à la corbeille" : "Note mise à la corbeille", snap);
    }
    void bulkRestore() {
        List<Note> notes = selectedNotes();
        Map<String, long[]> snap = snapshot(notes);
        for (Note n : notes) n.trashedAt = 0;
        afterBulk("Notes restaurées", snap);
    }
    void bulkDeleteForever() {
        List<Note> notes = selectedNotes();
        confirmDialog("Supprimer définitivement ?",
                notes.size() + " note(s) seront supprimées pour toujours. Cette action est irréversible.",
                "Supprimer", () -> {
                    for (Note n : notes) data.notes.remove(n);
                    selection.clear(); saveData(); showHome(true);
                    showMessage("Suppression définitive effectuée.");
                });
    }

    void trashNoteMenu(Note n) {
        Dialog dlg = makeDialog(n.title.trim().isEmpty() ? "Note en corbeille" : n.title.trim());
        LinearLayout box = dialogBox(dlg);
        dialogOption(box, dlg, "Restaurer", () -> {
            Map<String, long[]> snap = snapshot(java.util.Collections.singletonList(n));
            n.trashedAt = 0; saveData(); showHome(true);
            showUndo("Note restaurée", restoreSnapshot(snap));
        });
        dialogOption(box, dlg, "Supprimer définitivement", () ->
            confirmDialog("Supprimer définitivement ?",
                    "Cette note sera supprimée pour toujours.", "Supprimer", () -> {
                        data.notes.remove(n); saveData(); showHome(true);
                    }));
        dlg.show();
    }

    void homeMenu() {
        Dialog dlg = makeDialog(null);
        LinearLayout box = dialogBox(dlg);
        dialogOption(box, dlg, "Note du jour", this::openDailyNote);
        dialogOption(box, dlg, "Nouvelle note depuis un modèle", this::templatesDialog);
        dialogOption(box, dlg, "Graphe des notes", this::showGraph);
        dialogOption(box, dlg, "Palette d'actions", this::commandPalette);
        dialogOption(box, dlg, "Tags", this::showTags);
        dialogOption(box, dlg, "Archive", () -> { filterView = Core.View.ARCHIVE; filterLabelId = null; filterTag = null; showHome(false); });
        dialogOption(box, dlg, "Corbeille", () -> { filterView = Core.View.TRASH; filterLabelId = null; filterTag = null; showHome(false); });
        dialogOption(box, dlg, "Libellés", this::showLabels);
        dialogOption(box, dlg, "Tri : " + sortName(sort), this::sortDialog);
        dialogOption(box, dlg, grid ? "Affichage : grille" : "Affichage : liste", () -> {
            grid = !grid;
            prefs.edit().putBoolean("grid", grid).apply();
            showHome(true);
        });
        dialogOption(box, dlg, "Réglages", this::showSettings);
        dlg.show();
    }
    String sortName(Sort s) {
        switch (s) {
            case CREATED: return "date de création";
            case TITLE: return "titre";
            default: return "modification récente";
        }
    }
    void sortDialog() {
        Dialog dlg = makeDialog("Trier par");
        LinearLayout box = dialogBox(dlg);
        for (Sort s : Sort.values()) {
            dialogOption(box, dlg, (s == sort ? "✓ " : "    ") + sortName(s), () -> {
                sort = s;
                prefs.edit().putInt("sort", s.ordinal()).apply();
                showHome(false);
            });
        }
        dlg.show();
    }

    // ------------------------------------------------------------- éditeur

    // ---- spans riches persistés (classes distinctes pour l'extraction,
    //      les spans dynamiques liens/tags/cases ne sont jamais persistés)
    static final class HeadingSpan extends RelativeSizeSpan {
        final int level; // 1, 2, 3
        HeadingSpan(int level) {
            super(level == 1 ? 1.55f : level == 3 ? 1.15f : 1.35f);
            this.level = level;
        }
        @Override public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            ds.setTypeface(Typeface.DEFAULT_BOLD);
        }
        @Override public void updateMeasureState(TextPaint ds) {
            super.updateMeasureState(ds);
            ds.setTypeface(Typeface.DEFAULT_BOLD);
        }
    }
    static final class RichUnderline extends UnderlineSpan {}
    static final class RichStrike extends StrikethroughSpan {}
    static final class RichHighlight extends BackgroundColorSpan {
        final int value;
        RichHighlight(int color) { super(color); value = color; }
    }
    static final class RichFg extends ForegroundColorSpan {
        final int value;
        RichFg(int color) { super(color); value = color; }
    }
    static final class RichSize extends RelativeSizeSpan {
        final int percent;
        RichSize(int percent) { super(percent / 100f); this.percent = percent; }
    }
    static final class RichAlign extends AlignmentSpan.Standard {
        final int value; // 0 gauche, 1 centre, 2 droite
        RichAlign(int value) {
            super(value == 1 ? Layout.Alignment.ALIGN_CENTER
                    : value == 2 ? Layout.Alignment.ALIGN_OPPOSITE
                    : Layout.Alignment.ALIGN_NORMAL);
            this.value = value;
        }
    }
    static final class CodeSpan extends MetricAffectingSpan {
        @Override public void updateDrawState(TextPaint ds) {
            ds.setTypeface(Typeface.MONOSPACE);
            ds.bgColor = 0x33808080;
        }
        @Override public void updateMeasureState(TextPaint ds) {
            ds.setTypeface(Typeface.MONOSPACE);
        }
    }
    final class QuoteSpan extends LeadingMarginSpan.Standard {
        QuoteSpan() { super(dp(14), dp(10)); }
        @Override public void drawLeadingMargin(Canvas c, Paint p, int x, int dir,
                int top, int baseline, int bottom, CharSequence text,
                int start, int end, boolean first, Layout layout) {
            Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
            bar.setColor(accent);
            float bx = dir > 0 ? x + dp(2) : x - dp(5);
            c.drawRoundRect(new RectF(bx, top + dp(2), bx + dp(3), bottom - dp(2)),
                    dp(2), dp(2), bar);
        }
    }
    /** Case cochée : texte barré + atténué (dynamique, jamais persisté). */
    final class CheckedSpan extends StrikethroughSpan {
        @Override public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            Note n = editingId == null ? null : data.byId(editingId);
            ds.setColor(n == null ? muted : noteMuted(n));
        }
    }
    /** Glyphe de case/puce agrandi (dynamique, jamais persisté). */
    static final class MarkerSpan extends RelativeSizeSpan {
        final int color;
        MarkerSpan(float scale, int color) { super(scale); this.color = color; }
        @Override public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            if (color != 0) ds.setColor(color);
        }
        @Override public void updateMeasureState(TextPaint ds) {
            super.updateMeasureState(ds);
        }
    }

    /** Apparence par défaut des nouvelles notes (Réglages). */
    void applyDefaultLook(Note n) {
        n.font = clamp(prefs.getInt("defaultFont", 0), 0, FONT_NAMES.length - 1);
        n.color = clamp(prefs.getInt("defaultColor", 0), 0, NOTE_COLORS.length - 1);
    }

    void newNote() {
        Note n = new Note();
        applyDefaultLook(n);
        long now = System.currentTimeMillis();
        n.createdAt = now; n.modifiedAt = now;
        if (filterLabelId != null) n.labelIds.add(filterLabelId);
        if (filterView == Core.View.PINNED) n.pinned = true;
        data.notes.add(n);
        saveData();
        openEditor(n.id, true);
    }

    void openEditor(String id, boolean isNew) {
        Note n = data.byId(id);
        if (n == null) { showHome(true); return; }
        screen = "editor"; editingId = id; editingIsNew = isNew;
        pendingRich.clear();
        undoStack.clear(); redoStack.clear(); lastUndoPush = 0;
        lastKnownTitle = n.title;
        FrameLayout frame = new FrameLayout(this);
        editorFrame = frame;
        applyNoteBackground(frame, n, 0, false);
        LinearLayout page = column(0);
        page.setPadding(dp(16), dp(12), dp(16), dp(10));

        LinearLayout head = row();
        View back = iconBtnDrawn("back", "Retour", false);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        back.setOnClickListener(v -> closeEditor());
        head.addView(back);
        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
        head.addView(sp);
        View pin = iconBtnDrawn("pin", n.pinned ? "Désépingler" : "Épingler", n.pinned);
        pin.setOnClickListener(v -> {
            n.pinned = !n.pinned; saveData();
            openEditorKeepCursor(id);
        });
        head.addView(pin);
        View color = iconBtnDrawn("palette", "Fond et personnalisation", false);
        color.setOnClickListener(v -> {
            toolbarPanel = "fond";
            rebuildToolbar();
            bodyEdit.requestFocus();
        });
        head.addView(color);
        View labels = iconBtnDrawn("tag", "Libellés", false);
        labels.setOnClickListener(v -> labelPicker(n));
        head.addView(labels);
        View menu = iconBtnDrawn("menu", "Plus d'actions", false);
        menu.setOnClickListener(v -> editorMenu(n));
        head.addView(menu);
        page.addView(head);
        page.addView(spacer(10));

        titleEdit = new EditText(this);
        titleEdit.setHint("Titre");
        titleEdit.setText(n.title);
        titleEdit.setTextSize(23);
        titleEdit.setTypeface(noteTypeface(n, true));
        titleEdit.setTextColor(noteInk(n)); titleEdit.setHintTextColor(noteMuted(n));
        titleEdit.setBackground(null);
        titleEdit.setSingleLine(false);
        titleEdit.setMaxLines(3);
        page.addView(titleEdit);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        bodyEdit = new EditText(this) {
            @Override protected void onSelectionChanged(int a, int b) {
                super.onSelectionChanged(a, b);
                updateToolbarState();
            }
        };
        bodyEdit.setHint("Écris ta note…");
        bodyEdit.setTextColor(noteInk(n)); bodyEdit.setHintTextColor(noteMuted(n));
        bodyEdit.setTextSize(editorTextSize());
        bodyEdit.setTypeface(noteTypeface(n, false));
        bodyEdit.setLineSpacing(0, n.lineSpacing / 100f);
        bodyEdit.setBackground(null);
        bodyEdit.setGravity(Gravity.TOP);
        bodyEdit.setMinHeight(dp(320));
        Editable ed = Editable.Factory.getInstance().newEditable(n.body);
        applySpans(ed, n.spans);
        bodyEdit.setText(ed);
        bodyEdit.setOnTouchListener((v, ev) -> {
            // Zone tactile des cases élargie (~48dp autour du glyphe, indentation comprise)
            if (ev.getAction() == MotionEvent.ACTION_UP && bodyEdit.getLayout() != null) {
                Editable e = bodyEdit.getText();
                int offset = bodyEdit.getOffsetForPosition(ev.getX(), ev.getY());
                int lineStart = e.toString().lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
                int lineEnd = e.toString().indexOf('\n', lineStart);
                if (lineEnd < 0) lineEnd = e.length();
                Core.ListLine ll = Core.parseListLine(e.subSequence(lineStart, lineEnd).toString());
                if (ll != null && ll.kind == Core.ListLine.CHECK) {
                    int layoutLine = bodyEdit.getLayout().getLineForOffset(
                            Math.min(lineStart + ll.markerStart, e.length()));
                    float markerX = bodyEdit.getLayout()
                            .getPrimaryHorizontal(lineStart + ll.markerStart)
                            + bodyEdit.getTotalPaddingLeft();
                    int top = bodyEdit.getLayout().getLineTop(layoutLine)
                            + bodyEdit.getTotalPaddingTop();
                    int bottom = bodyEdit.getLayout().getLineBottom(layoutLine)
                            + bodyEdit.getTotalPaddingTop();
                    if (ev.getX() >= markerX - dp(10) && ev.getX() <= markerX + dp(46)
                            && ev.getY() >= top - dp(8) && ev.getY() <= bottom + dp(8)) {
                        int at = lineStart + ll.markerStart;
                        transformingText = true;
                        e.replace(at, at + 1, ll.checked ? "☐" : "☑");
                        transformingText = false;
                        bodyEdit.setSelection(Math.min(at + 2, e.length()));
                        refreshDynamicSpans();
                        pushUndo();
                        scheduleAutosave();
                        return true;
                    }
                }
            }
            return false;
        });
        bodyEdit.setMovementMethod(LinkMovementMethod.getInstance());
        LinearLayout scrollContent = column(0);
        scrollContent.addView(bodyEdit);
        infoBox = column(0);
        scrollContent.addView(infoBox);
        editorScroll = scroll;
        scroll.addView(scrollContent);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(scroll);

        suggestBar = row();
        suggestBar.setVisibility(View.GONE);
        page.addView(suggestBar);
        LinearLayout meta = row();
        savedLabel = text(savedText(n), 12, noteMuted(n), false);
        savedLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        meta.addView(savedLabel);
        statsLabel = text(statsText(n.body), 12, noteMuted(n), false);
        meta.addView(statsLabel);
        page.addView(meta);
        page.addView(spacer(6));
        page.addView(toolbar(n));
        frame.addView(page);
        setScreen(frame, true);
        root.setBackgroundColor(noteFill(n));
        pushUndo(); // état initial pour annuler

        refreshDynamicSpans();
        refreshEditorInfo(n);
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (s != bodyEdit.getText() || transformingText || restoringUndo) return;
                // styles en attente appliqués à la frappe
                if (c > 0 && !pendingRich.isEmpty() && !applyingSpan) {
                    Editable e = bodyEdit.getText();
                    applyingSpan = true;
                    for (Map.Entry<String, Integer> en : pendingRich.entrySet()) {
                        Object span = makeSpan(en.getKey(), en.getValue());
                        if (span != null)
                            e.setSpan(span, a, a + c, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    applyingSpan = false;
                }
                // retour à la ligne dans une liste + raccourcis Markdown :
                // on laisse l'édition se terminer puis on transforme proprement
                if (c == 1 && a < s.length()) {
                    char typed = s.charAt(a);
                    if (typed == '\n') handler.post(() -> handleEnter(a));
                    else if (typed == ' ') handler.post(() -> handleShortcut(a + 1));
                }
            }
            public void afterTextChanged(Editable s) {
                scheduleAutosave();
                if (s == bodyEdit.getText()) {
                    if (statsLabel != null) statsLabel.setText(statsText(s.toString()));
                    if (!transformingText && !restoringUndo) maybePushUndo();
                    handler.post(() -> { refreshDynamicSpans(); updateLinkSuggestions(); });
                }
            }
        };
        titleEdit.addTextChangedListener(watcher);
        bodyEdit.addTextChangedListener(watcher);
        if (isNew) {
            bodyEdit.requestFocus();
            handler.postDelayed(() -> {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(bodyEdit, 0);
            }, 250);
        }
    }

    String savedText(Note n) {
        SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", Locale.FRENCH);
        return "Enregistré · modifié le " + f.format(new Date(n.modifiedAt));
    }

    Object makeSpan(String type, int value) {
        switch (type) {
            case "B": return new StyleSpan(Typeface.BOLD);
            case "I": return new StyleSpan(Typeface.ITALIC);
            case "H": case "H2": return new HeadingSpan(2);
            case "H1": return new HeadingSpan(1);
            case "H3": return new HeadingSpan(3);
            case "U": return new RichUnderline();
            case "S": return new RichStrike();
            case "CODE": return new CodeSpan();
            case "Q": return new QuoteSpan();
            case "HL": return new RichHighlight(value != 0 ? value : HIGHLIGHT_COLORS[0]);
            case "FG": return new RichFg(value != 0 ? value : TEXT_COLORS[0]);
            case "SZ": return new RichSize(value >= 50 && value <= 300 ? value : 100);
            case "AL": return new RichAlign(clamp(value, 0, 2));
            default: return null;
        }
    }
    void applySpans(Editable ed, List<Span> spans) {
        for (Span sp : spans) {
            int a = clamp(sp.start, 0, ed.length()), b = clamp(sp.end, a, ed.length());
            if (a >= b) continue;
            Object span = makeSpan(sp.type, sp.value);
            if (span != null) ed.setSpan(span, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    /** Extrait les spans persistables ; les adjacents de même type/valeur sont fusionnés. */
    List<Span> extractSpans(Editable ed) {
        List<Span> out = new ArrayList<>();
        for (HeadingSpan h : ed.getSpans(0, ed.length(), HeadingSpan.class))
            addSpan(out, ed, h, "H" + h.level, 0);
        for (StyleSpan st : ed.getSpans(0, ed.length(), StyleSpan.class)) {
            if (st.getStyle() == Typeface.BOLD) addSpan(out, ed, st, "B", 0);
            else if (st.getStyle() == Typeface.ITALIC) addSpan(out, ed, st, "I", 0);
        }
        for (RichUnderline u : ed.getSpans(0, ed.length(), RichUnderline.class))
            addSpan(out, ed, u, "U", 0);
        for (RichStrike st : ed.getSpans(0, ed.length(), RichStrike.class))
            addSpan(out, ed, st, "S", 0);
        for (CodeSpan c : ed.getSpans(0, ed.length(), CodeSpan.class))
            addSpan(out, ed, c, "CODE", 0);
        for (QuoteSpan q : ed.getSpans(0, ed.length(), QuoteSpan.class))
            addSpan(out, ed, q, "Q", 0);
        for (RichHighlight h : ed.getSpans(0, ed.length(), RichHighlight.class))
            addSpan(out, ed, h, "HL", h.value);
        for (RichFg f : ed.getSpans(0, ed.length(), RichFg.class))
            addSpan(out, ed, f, "FG", f.value);
        for (RichSize z : ed.getSpans(0, ed.length(), RichSize.class))
            addSpan(out, ed, z, "SZ", z.percent);
        for (RichAlign a : ed.getSpans(0, ed.length(), RichAlign.class))
            addSpan(out, ed, a, "AL", a.value);
        out.sort((x, y) -> x.start != y.start ? Integer.compare(x.start, y.start)
                : Integer.compare(x.end, y.end));
        List<Span> merged = new ArrayList<>();
        for (Span sp : out) {
            Span last = null;
            for (Span m : merged)
                if (m.type.equals(sp.type) && m.value == sp.value && sp.start <= m.end) last = m;
            if (last != null) last.end = Math.max(last.end, sp.end);
            else merged.add(sp);
        }
        return merged;
    }
    void addSpan(List<Span> out, Editable ed, Object span, String type, int value) {
        int a = ed.getSpanStart(span), b = ed.getSpanEnd(span);
        if (a >= 0 && b > a) out.add(new Span(a, b, type, value));
    }

    // ------------------------------------------------- barre d'outils en panneaux

    LinearLayout toolbar(Note n) {
        toolbarBox = column(0);
        rebuildToolbar();
        return toolbarBox;
    }

    void rebuildToolbar() {
        if (toolbarBox == null || editingId == null) return;
        Note n = data.byId(editingId);
        if (n == null) return;
        toolbarBox.removeAllViews();
        toolButtons.clear();
        if (!toolbarPanel.isEmpty()) {
            LinearLayout panel = column(0);
            panel.setPadding(dp(10), dp(10), dp(10), dp(4));
            panel.setBackground(rounded(surface, 22, border, 1));
            if (toolbarPanel.equals("texte")) buildTextPanel(panel, n);
            else if (toolbarPanel.equals("liste")) buildListPanel(panel, n);
            else buildBackgroundPanel(panel, n);
            toolbarBox.addView(panel);
            toolbarBox.addView(spacer(7));
        }
        LinearLayout tabs = row();
        tabs.setPadding(dp(6), dp(6), dp(6), dp(6));
        tabs.setBackground(rounded(surface, 999, border, 1));
        tabs.addView(tabBtn("Texte", "texte"));
        tabs.addView(tabBtn("Liste", "liste"));
        tabs.addView(tabBtn("Fond", "fond"));
        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
        tabs.addView(sp);
        TextView undo = toolBtn("↩", "Annuler", "UNDO");
        undo.setOnClickListener(v -> undoEdit());
        tabs.addView(undo);
        TextView redo = toolBtn("↪", "Refaire", "REDO");
        redo.setOnClickListener(v -> redoEdit());
        tabs.addView(redo);
        toolbarBox.addView(tabs);
        updateToolbarState();
    }

    TextView tabBtn(String label, String panel) {
        boolean active = panel.equals(toolbarPanel);
        TextView t = text(label, 15, active ? Color.WHITE : ink, active);
        t.setContentDescription("Panneau " + label);
        t.setPadding(dp(17), dp(10), dp(17), dp(10));
        t.setBackground(rounded(active ? accent : surface2, 999, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(7);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> {
            toolbarPanel = active ? "" : panel;
            rebuildToolbar();
            if (bodyEdit != null) bodyEdit.requestFocus();
        });
        return t;
    }

    final Map<String, TextView> toolButtons = new LinkedHashMap<>();
    TextView toolBtn(String label, String desc, String key) {
        TextView t = text(label, 15, ink, false);
        t.setContentDescription(desc);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(46));
        t.setPadding(dp(13), dp(10), dp(13), dp(10));
        t.setBackground(rounded(surface2, 999, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(7);
        t.setLayoutParams(lp);
        if (key != null) toolButtons.put(key, t);
        return t;
    }

    LinearLayout panelRow(LinearLayout panel, String label) {
        if (label != null) {
            TextView l = text(label, 12.5f, muted, true);
            l.setPadding(dp(4), dp(2), 0, dp(5));
            panel.addView(l);
        }
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(0, 0, 0, dp(7));
        hsv.addView(r);
        panel.addView(hsv);
        return r;
    }

    View swatch(int color, String desc, boolean selected, Runnable action) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setContentDescription(desc);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView dot = text(selected ? "✓" : "", 15,
                luminance(color) > 0.55 ? 0xFF191B26 : Color.WHITE, true);
        dot.setGravity(Gravity.CENTER);
        dot.setBackground(rounded(color, 999, selected ? accent : border, selected ? 3 : 1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER);
        dot.setLayoutParams(lp);
        wrap.addView(dot);
        wrap.setOnClickListener(v -> action.run());
        return wrap;
    }

    void buildTextPanel(LinearLayout panel, Note n) {
        LinearLayout r1 = panelRow(panel, null);
        addStyleBtn(r1, "B", "Gras", "B", 0, true, false);
        addStyleBtn(r1, "I", "Italique", "I", 0, false, true);
        addStyleBtn(r1, "U", "Souligné", "U", 0, false, false);
        addStyleBtn(r1, "S", "Barré", "S", 0, false, false);
        addStyleBtn(r1, "</>", "Code", "CODE", 0, false, false);
        addLineBtn(r1, "H1", "Titre 1", "H1");
        addLineBtn(r1, "H2", "Titre 2", "H2");
        addLineBtn(r1, "H3", "Titre 3", "H3");
        addLineBtn(r1, "❝ Citation", "Citation", "Q");
        LinearLayout r2 = panelRow(panel, "Alignement et taille");
        addAlignBtn(r2, "⇤ Gauche", 0);
        addAlignBtn(r2, "↔ Centre", 1);
        addAlignBtn(r2, "⇥ Droite", 2);
        addStyleBtn(r2, "A−", "Texte plus petit", "SZ", 80, false, false);
        addStyleBtn(r2, "A", "Taille normale", "SZ", 100, false, false);
        addStyleBtn(r2, "A+", "Texte plus grand", "SZ", 125, false, false);
        addStyleBtn(r2, "A++", "Texte très grand", "SZ", 150, false, false);
        TextView clear = toolBtn("Effacer le style", "Effacer la mise en forme", null);
        clear.setOnClickListener(v -> clearFormatting());
        r2.addView(clear);
        int cursor = bodyEdit == null ? 0 : Math.max(0, bodyEdit.getSelectionStart());
        List<Span> currentSpans = bodyEdit == null ? new ArrayList<>()
                : extractSpans(bodyEdit.getText());
        LinearLayout r3 = panelRow(panel, "Couleur du texte");
        for (int i = 0; i < TEXT_COLORS.length; i++) {
            final int color = TEXT_COLORS[i];
            boolean active = hasRich(currentSpans, cursor, "FG", color)
                    || Integer.valueOf(color).equals(pendingRich.get("FG"));
            r3.addView(swatch(color, "Texte " + TEXT_COLOR_NAMES[i], active,
                    () -> { toggleRich("FG", color); rebuildToolbar(); }));
        }
        LinearLayout r4 = panelRow(panel, "Surlignage");
        for (int i = 0; i < HIGHLIGHT_COLORS.length; i++) {
            final int color = HIGHLIGHT_COLORS[i];
            boolean active = hasRich(currentSpans, cursor, "HL", color)
                    || Integer.valueOf(color).equals(pendingRich.get("HL"));
            r4.addView(swatch(color, "Surligner en " + HIGHLIGHT_NAMES[i], active,
                    () -> { toggleRich("HL", color); rebuildToolbar(); }));
        }
    }

    void addStyleBtn(LinearLayout r, String label, String desc, String type, int value,
                     boolean bold, boolean italic) {
        TextView t = toolBtn(label, desc, type + "=" + value);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        if (italic) t.setTypeface(Typeface.defaultFromStyle(Typeface.ITALIC));
        if (type.equals("U")) t.setPaintFlags(t.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        if (type.equals("S")) t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        t.setOnClickListener(v -> toggleRich(type, value));
        r.addView(t);
    }
    void addLineBtn(LinearLayout r, String label, String desc, String type) {
        TextView t = toolBtn(label, desc, type + "=0");
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setOnClickListener(v -> toggleLineSpan(type));
        r.addView(t);
    }
    void addAlignBtn(LinearLayout r, String label, int value) {
        TextView t = toolBtn(label, "Alignement " + label, "AL=" + value);
        t.setOnClickListener(v -> setAlignment(value));
        r.addView(t);
    }

    void buildListPanel(LinearLayout panel, Note n) {
        LinearLayout r1 = panelRow(panel, null);
        TextView check = toolBtn("☐ Case", "Liste à cocher", "LIST=" + Core.ListLine.CHECK);
        check.setTextSize(16.5f);
        check.setOnClickListener(v -> setLineKind(Core.ListLine.CHECK));
        r1.addView(check);
        TextView bullet = toolBtn("• Puce", "Liste à puces", "LIST=" + Core.ListLine.BULLET_K);
        bullet.setOnClickListener(v -> setLineKind(Core.ListLine.BULLET_K));
        r1.addView(bullet);
        TextView num = toolBtn("1. Numéro", "Liste numérotée", "LIST=" + Core.ListLine.NUMBER);
        num.setOnClickListener(v -> setLineKind(Core.ListLine.NUMBER));
        r1.addView(num);
        TextView out = toolBtn("←", "Désindenter", null);
        out.setOnClickListener(v -> indentCurrentLine(-1));
        r1.addView(out);
        TextView in = toolBtn("→", "Indenter (sous-liste)", null);
        in.setOnClickListener(v -> indentCurrentLine(1));
        r1.addView(in);
        LinearLayout r2 = panelRow(panel, "Cases et écriture");
        TextView toggle = toolBtn("Cocher / décocher", "Cocher ou décocher la ligne", null);
        toggle.setOnClickListener(v -> toggleCurrentCheck());
        r2.addView(toggle);
        TextView all = toolBtn("Tout cocher", "Cocher toutes les cases", null);
        all.setOnClickListener(v -> setAllChecks(true));
        r2.addView(all);
        TextView none = toolBtn("Tout décocher", "Décocher toutes les cases", null);
        none.setOnClickListener(v -> setAllChecks(false));
        r2.addView(none);
        TextView link = toolBtn("[[ Lien ]]", "Lier une note", null);
        link.setOnClickListener(v -> insertAtCursor("[[", "]]"));
        r2.addView(link);
        TextView tag = toolBtn("# Tag", "Ajouter un tag", null);
        tag.setOnClickListener(v -> insertAtCursor("#", ""));
        r2.addView(tag);
        TextView search = toolBtn("Rechercher", "Rechercher dans la note", null);
        search.setOnClickListener(v -> searchInNoteDialog());
        r2.addView(search);
        TextView outline = toolBtn("Sommaire", "Sommaire de la note", null);
        outline.setOnClickListener(v -> outlineDialog());
        r2.addView(outline);
        TextView hint = text("Astuce : retour à la ligne continue la liste, "
                + "sur une case vide il en sort. Taper « - », « [] », « # » puis espace crée puce, case ou titre.",
                12.5f, muted, false);
        hint.setPadding(dp(4), dp(2), dp(4), dp(6));
        panel.addView(hint);
    }

    void buildBackgroundPanel(LinearLayout panel, Note n) {
        LinearLayout r1 = panelRow(panel, "Couleur de fond");
        for (int i = 0; i < NOTE_COLORS.length; i++) {
            final int idx = i;
            int fill = i == 0 ? surface2 : NOTE_COLORS[i][dark ? 1 : 0];
            r1.addView(swatch(fill, "Fond " + NOTE_COLOR_NAMES[i],
                    n.color == idx && n.bgCustom == 0 && n.bgGradient == 0, () -> {
                        n.color = idx; n.bgCustom = 0; n.bgGradient = 0;
                        refreshEditorLook(n);
                    }));
        }
        LinearLayout r2 = panelRow(panel, "Dégradé");
        for (int i = 1; i < NOTE_GRADIENTS.length; i++) {
            final int idx = i;
            FrameLayout wrap = new FrameLayout(this);
            wrap.setContentDescription("Dégradé " + GRADIENT_NAMES[i]);
            wrap.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(48)));
            View dot = new View(this);
            int[] pair = NOTE_GRADIENTS[i][dark ? 1 : 0];
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR, pair);
            g.setCornerRadius(dp(999));
            g.setStroke(dp(n.bgGradient == idx ? 3 : 1),
                    n.bgGradient == idx ? accent : border);
            dot.setBackground(g);
            dot.setLayoutParams(new FrameLayout.LayoutParams(dp(46), dp(38), Gravity.CENTER));
            wrap.addView(dot);
            wrap.setOnClickListener(v -> {
                n.bgGradient = n.bgGradient == idx ? 0 : idx;
                if (n.bgGradient != 0) n.bgCustom = 0;
                refreshEditorLook(n);
            });
            r2.addView(wrap);
        }
        TextView custom = toolBtn("Couleur libre…", "Choisir une couleur de fond personnalisée", null);
        custom.setOnClickListener(v -> customColorDialog(n));
        r2.addView(custom);
        LinearLayout r3 = panelRow(panel, "Motif");
        for (int i = 0; i < PATTERN_NAMES.length; i++) {
            final int idx = i;
            TextView t = toolBtn(PATTERN_NAMES[i], "Motif " + PATTERN_NAMES[i], null);
            if (n.bgPattern == idx) {
                t.setBackground(rounded(accent, 999, 0, 0));
                t.setTextColor(Color.WHITE);
            }
            t.setOnClickListener(v -> { n.bgPattern = idx; refreshEditorLook(n); });
            r3.addView(t);
        }
        LinearLayout r4 = panelRow(panel, "Police de la note");
        for (int i = 0; i < FONT_NAMES.length; i++) {
            final int idx = i;
            TextView t = toolBtn(FONT_NAMES[i], "Police " + FONT_NAMES[i], null);
            Note tmp = n.copy(); tmp.font = idx;
            t.setTypeface(noteTypeface(tmp, false));
            if (n.font == idx) {
                t.setBackground(rounded(accent, 999, 0, 0));
                t.setTextColor(Color.WHITE);
            }
            t.setOnClickListener(v -> { n.font = idx; refreshEditorLook(n); });
            r4.addView(t);
        }
        LinearLayout r5 = panelRow(panel, "Interligne");
        int[] spacings = {100, 118, 135, 155};
        String[] spacingNames = {"Serré", "Normal", "Aéré", "Très aéré"};
        for (int i = 0; i < spacings.length; i++) {
            final int value = spacings[i];
            TextView t = toolBtn(spacingNames[i], "Interligne " + spacingNames[i], null);
            if (n.lineSpacing == value) {
                t.setBackground(rounded(accent, 999, 0, 0));
                t.setTextColor(Color.WHITE);
            }
            t.setOnClickListener(v -> { n.lineSpacing = value; refreshEditorLook(n); });
            r5.addView(t);
        }
    }

    /** Applique fond/police/interligne sans réouvrir l'éditeur (curseur conservé). */
    void refreshEditorLook(Note n) {
        saveEditor(false);
        saveData();
        if (editorFrame != null) applyNoteBackground(editorFrame, n, 0, false);
        root.setBackgroundColor(noteFill(n));
        if (titleEdit != null) {
            titleEdit.setTypeface(noteTypeface(n, true));
            titleEdit.setTextColor(noteInk(n));
            titleEdit.setHintTextColor(noteMuted(n));
        }
        if (bodyEdit != null) {
            bodyEdit.setTypeface(noteTypeface(n, false));
            bodyEdit.setTextColor(noteInk(n));
            bodyEdit.setHintTextColor(noteMuted(n));
            bodyEdit.setLineSpacing(0, n.lineSpacing / 100f);
        }
        if (savedLabel != null) savedLabel.setTextColor(noteMuted(n));
        if (statsLabel != null) statsLabel.setTextColor(noteMuted(n));
        refreshDynamicSpans();
        rebuildToolbar();
        if (bodyEdit != null) bodyEdit.requestFocus();
    }

    void customColorDialog(Note n) {
        Dialog dlg = makeDialog("Couleur de fond libre");
        LinearLayout box = dialogBox(dlg);
        int initial = n.bgCustom != 0 ? n.bgCustom : noteFill(n);
        int[] rgb = {Color.red(initial), Color.green(initial), Color.blue(initial)};
        View preview = new View(this);
        preview.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        box.addView(preview);
        box.addView(spacer(10));
        String[] names = {"Rouge", "Vert", "Bleu"};
        Runnable refreshPreview = () -> {
            int c = Color.rgb(rgb[0], rgb[1], rgb[2]);
            preview.setBackground(rounded(c, 16, border, 1));
        };
        refreshPreview.run();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            box.addView(text(names[i], 13.5f, muted, true));
            SeekBar bar = new SeekBar(this);
            bar.setMax(255);
            bar.setProgress(rgb[i]);
            bar.setContentDescription(names[i]);
            int tint = idx == 0 ? 0xFFD6455B : idx == 1 ? 0xFF2FA84F : 0xFF3D7BFF;
            bar.setProgressTintList(ColorStateList.valueOf(tint));
            bar.setThumbTintList(ColorStateList.valueOf(tint));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    rgb[idx] = progress;
                    refreshPreview.run();
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            box.addView(bar);
        }
        box.addView(spacer(12));
        LinearLayout r = row(); r.setGravity(Gravity.END);
        if (n.bgCustom != 0) {
            TextView remove = text("Retirer", 15.5f, 0xFFD6455B, true);
            remove.setPadding(dp(14), dp(10), dp(14), dp(10));
            remove.setOnClickListener(v -> {
                dlg.dismiss();
                n.bgCustom = 0;
                refreshEditorLook(n);
            });
            r.addView(remove);
        }
        TextView cancel = text("Annuler", 15.5f, muted, true);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        cancel.setOnClickListener(v -> dlg.dismiss());
        TextView ok = text("Appliquer", 15.5f, Color.WHITE, true);
        ok.setPadding(dp(18), dp(10), dp(18), dp(10));
        ok.setBackground(rounded(accent, 999, 0, 0));
        ok.setOnClickListener(v -> {
            dlg.dismiss();
            n.bgCustom = Color.rgb(rgb[0], rgb[1], rgb[2]);
            n.bgGradient = 0;
            refreshEditorLook(n);
        });
        r.addView(cancel); r.addView(ok);
        box.addView(r);
        dlg.show();
    }

    void updateToolbarState() {
        if (bodyEdit == null || !"editor".equals(screen)) return;
        int a = bodyEdit.getSelectionStart(), b = bodyEdit.getSelectionEnd();
        if (a < 0) return;
        int pos = Math.min(a, Math.max(a, b - 1));
        List<Span> spans = extractSpans(bodyEdit.getText());
        String body = bodyEdit.getText().toString();
        int lineStart = body.lastIndexOf('\n', Math.max(0, pos - 1)) + 1;
        int lineEnd = body.indexOf('\n', pos);
        if (lineEnd < 0) lineEnd = body.length();
        Core.ListLine ll = Core.parseListLine(body.substring(lineStart, lineEnd));
        for (Map.Entry<String, TextView> e : toolButtons.entrySet()) {
            String key = e.getKey();
            boolean active = false;
            if (key.equals("UNDO")) active = undoStack.size() > 1;
            else if (key.equals("REDO")) active = !redoStack.isEmpty();
            else if (key.startsWith("LIST="))
                active = ll != null && ll.kind == Integer.parseInt(key.substring(5));
            else {
                int eq = key.indexOf('=');
                if (eq > 0) {
                    String type = key.substring(0, eq);
                    int value = Integer.parseInt(key.substring(eq + 1));
                    Integer pending = pendingRich.get(type);
                    active = (pending != null && pending == value)
                            || hasRich(spans, pos, type, value);
                }
            }
            e.getValue().setBackground(rounded(active ? accent : surface2, 999, 0, 0));
            e.getValue().setTextColor(active ? Color.WHITE : ink);
        }
    }

    boolean hasRich(List<Span> spans, int pos, String type, int value) {
        for (Span sp : spans) {
            boolean typeOk = sp.type.equals(type)
                    || (type.equals("H2") && sp.type.equals("H"));
            if (typeOk && sp.value == value && sp.start <= pos && pos < sp.end) return true;
        }
        return false;
    }

    /** Retire tous les objets spans riches (pas les dynamiques liens/tags/cases). */
    void removeRichObjects(Editable ed) {
        Class<?>[] classes = {HeadingSpan.class, StyleSpan.class, RichUnderline.class,
                RichStrike.class, CodeSpan.class, QuoteSpan.class, RichHighlight.class,
                RichFg.class, RichSize.class, RichAlign.class};
        applyingSpan = true;
        for (Class<?> c : classes)
            for (Object sp : ed.getSpans(0, ed.length(), c)) ed.removeSpan(sp);
        applyingSpan = false;
    }

    void setRichSpans(Editable ed, List<Span> spans) {
        removeRichObjects(ed);
        applyingSpan = true;
        applySpans(ed, spans);
        applyingSpan = false;
    }

    /** Bascule un style sur la sélection, ou en attente de frappe sans sélection. */
    void toggleRich(String type, int value) {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        int a = bodyEdit.getSelectionStart(), b = bodyEdit.getSelectionEnd();
        if (a < 0) return;
        if (a == b) {
            Integer current = pendingRich.get(type);
            if (current != null && current == value) pendingRich.remove(type);
            else pendingRich.put(type, value);
            updateToolbarState();
            bodyEdit.requestFocus();
            return;
        }
        int start = Math.min(a, b), end = Math.max(a, b);
        List<Span> spans = extractSpans(ed);
        boolean all = true;
        for (int i = start; i < end; i++)
            if (!hasRich(spans, i, type, value)) { all = false; break; }
        List<Span> out = new ArrayList<>();
        for (Span sp : spans) {
            boolean sameFamily = sp.type.equals(type)
                    || (type.equals("H2") && sp.type.equals("H"));
            if (!sameFamily || sp.end <= start || sp.start >= end) { out.add(sp); continue; }
            // même famille sur la plage : on découpe (une seule couleur/taille à la fois)
            if (sp.start < start) out.add(new Span(sp.start, start, sp.type, sp.value));
            if (sp.end > end) out.add(new Span(end, sp.end, sp.type, sp.value));
        }
        if (!all) out.add(new Span(start, end, type, value));
        setRichSpans(ed, out);
        pushUndo();
        scheduleAutosave();
        updateToolbarState();
        bodyEdit.requestFocus();
    }

    /** Titre/citation : bascule sur la ou les lignes de la sélection. */
    void toggleLineSpan(String type) {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        String body = ed.toString();
        int a = Math.max(0, bodyEdit.getSelectionStart());
        int b = Math.max(a, bodyEdit.getSelectionEnd());
        int lineStart = body.lastIndexOf('\n', Math.max(0, a - 1)) + 1;
        int lineEnd = body.indexOf('\n', Math.max(a, b - 1));
        if (lineEnd < 0) lineEnd = body.length();
        if (lineStart >= lineEnd) {
            // ligne vide : style en attente, appliqué à la frappe
            Integer current = pendingRich.get(type);
            if (current != null) pendingRich.remove(type);
            else pendingRich.put(type, 0);
            updateToolbarState();
            bodyEdit.requestFocus();
            return;
        }
        List<Span> spans = extractSpans(ed);
        boolean has = false;
        for (Span sp : spans)
            if ((sp.type.equals(type) || (type.equals("H2") && sp.type.equals("H")))
                    && sp.start <= lineStart && sp.end >= lineEnd) has = true;
        List<Span> out = new ArrayList<>();
        for (Span sp : spans) {
            boolean headingFamily = type.startsWith("H") && sp.type.startsWith("H");
            boolean same = headingFamily || sp.type.equals(type);
            if (same && sp.end > lineStart && sp.start < lineEnd) continue; // remplacé
            out.add(sp);
        }
        if (!has) out.add(new Span(lineStart, lineEnd, type, 0));
        setRichSpans(ed, out);
        pushUndo();
        scheduleAutosave();
        updateToolbarState();
        bodyEdit.requestFocus();
    }

    void setAlignment(int value) {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        String body = ed.toString();
        int a = Math.max(0, bodyEdit.getSelectionStart());
        int b = Math.max(a, bodyEdit.getSelectionEnd());
        int lineStart = body.lastIndexOf('\n', Math.max(0, a - 1)) + 1;
        int lineEnd = body.indexOf('\n', Math.max(a, b - 1));
        if (lineEnd < 0) lineEnd = body.length();
        if (lineStart >= lineEnd) { bodyEdit.requestFocus(); return; }
        List<Span> out = new ArrayList<>();
        for (Span sp : extractSpans(ed)) {
            if (sp.type.equals("AL") && sp.end > lineStart && sp.start < lineEnd) continue;
            out.add(sp);
        }
        if (value != 0) out.add(new Span(lineStart, lineEnd, "AL", value));
        setRichSpans(ed, out);
        pushUndo();
        scheduleAutosave();
        updateToolbarState();
        bodyEdit.requestFocus();
    }

    void clearFormatting() {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        int a = bodyEdit.getSelectionStart(), b = bodyEdit.getSelectionEnd();
        if (a < 0) return;
        String body = ed.toString();
        int start, end;
        if (a != b) { start = Math.min(a, b); end = Math.max(a, b); }
        else {
            start = body.lastIndexOf('\n', Math.max(0, a - 1)) + 1;
            end = body.indexOf('\n', a);
            if (end < 0) end = body.length();
        }
        pendingRich.clear();
        List<Span> out = new ArrayList<>();
        for (Span sp : extractSpans(ed)) {
            if (sp.end <= start || sp.start >= end) { out.add(sp); continue; }
            if (sp.start < start) out.add(new Span(sp.start, start, sp.type, sp.value));
            if (sp.end > end) out.add(new Span(end, sp.end, sp.type, sp.value));
        }
        setRichSpans(ed, out);
        pushUndo();
        scheduleAutosave();
        updateToolbarState();
        bodyEdit.requestFocus();
    }

    /** Transforme la ligne courante en case/puce/numéro, ou retire le marqueur. */
    void setLineKind(int kind) {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        String body = ed.toString();
        int pos = Math.max(0, bodyEdit.getSelectionStart());
        int lineStart = body.lastIndexOf('\n', Math.max(0, pos - 1)) + 1;
        int lineEnd = body.indexOf('\n', pos);
        if (lineEnd < 0) lineEnd = body.length();
        String line = body.substring(lineStart, lineEnd);
        Core.ListLine ll = Core.parseListLine(line);
        String indent = ll == null ? "" : ll.indentText();
        String content = ll == null ? line : line.substring(ll.contentStart);
        String newLine;
        if (ll != null && ll.kind == kind) {
            newLine = indent + content; // même type : on retire le marqueur
        } else {
            String marker = kind == Core.ListLine.CHECK ? Core.CHECK_OFF
                    : kind == Core.ListLine.NUMBER ? "1. " : Core.BULLET;
            newLine = indent + marker + content;
        }
        transformingText = true;
        ed.replace(lineStart, lineEnd, newLine);
        transformingText = false;
        if (kind == Core.ListLine.NUMBER) renumberEditor();
        int cursor = lineStart + newLine.length() - content.length()
                + Math.max(0, pos - lineStart - (ll == null ? 0 : ll.contentStart));
        bodyEdit.setSelection(clamp(cursor, 0, ed.length()));
        pushUndo();
        refreshDynamicSpans();
        scheduleAutosave();
        updateToolbarState();
        bodyEdit.requestFocus();
    }

    void indentCurrentLine(int delta) {
        if (bodyEdit == null) return;
        int pos = Math.max(0, bodyEdit.getSelectionStart());
        Core.EditResult r = Core.indentLine(bodyEdit.getText().toString(), pos, delta);
        if (r == null) { bodyEdit.requestFocus(); return; }
        applyEditResult(r);
        renumberEditor();
        pushUndo();
        bodyEdit.requestFocus();
    }

    void renumberEditor() {
        Editable ed = bodyEdit.getText();
        String before = ed.toString();
        String after = Core.renumber(before);
        if (before.equals(after)) return;
        int sel = bodyEdit.getSelectionStart();
        transformingText = true;
        // remplacement ligne par ligne pour préserver les spans au maximum
        String[] aLines = before.split("\n", -1), bLines = after.split("\n", -1);
        int offset = 0;
        for (int i = 0; i < aLines.length; i++) {
            if (!aLines[i].equals(bLines[i])) {
                ed.replace(offset, offset + aLines[i].length(), bLines[i]);
                offset += bLines[i].length() + 1;
            } else offset += aLines[i].length() + 1;
        }
        transformingText = false;
        bodyEdit.setSelection(clamp(sel, 0, ed.length()));
    }

    void toggleCurrentCheck() {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        String body = ed.toString();
        int pos = Math.max(0, bodyEdit.getSelectionStart());
        int lineStart = body.lastIndexOf('\n', Math.max(0, pos - 1)) + 1;
        int lineEnd = body.indexOf('\n', pos);
        if (lineEnd < 0) lineEnd = body.length();
        Core.ListLine ll = Core.parseListLine(body.substring(lineStart, lineEnd));
        if (ll == null || ll.kind != Core.ListLine.CHECK) {
            showMessage("Place le curseur sur une ligne à cocher.");
            return;
        }
        int at = lineStart + ll.markerStart;
        transformingText = true;
        ed.replace(at, at + 1, ll.checked ? "☐" : "☑");
        transformingText = false;
        pushUndo();
        refreshDynamicSpans();
        scheduleAutosave();
        bodyEdit.requestFocus();
    }

    void setAllChecks(boolean checked) {
        if (bodyEdit == null) return;
        saveEditor(false);
        Note n = data.byId(editingId);
        if (n == null) return;
        int changed = Core.setAllChecked(n, checked);
        if (changed == 0) {
            showMessage(checked ? "Aucune case à cocher." : "Aucune case cochée.");
            return;
        }
        n.modifiedAt = System.currentTimeMillis();
        saveData();
        openEditorKeepCursor(n.id);
    }

    /** Applique un résultat d'édition pure en ne remplaçant que la zone changée. */
    void applyEditResult(Core.EditResult r) {
        Editable ed = bodyEdit.getText();
        String current = ed.toString();
        if (current.equals(r.text)) {
            bodyEdit.setSelection(clamp(r.cursor, 0, ed.length()));
            return;
        }
        int prefix = 0;
        while (prefix < current.length() && prefix < r.text.length()
                && current.charAt(prefix) == r.text.charAt(prefix)) prefix++;
        int suffix = 0;
        while (suffix < current.length() - prefix && suffix < r.text.length() - prefix
                && current.charAt(current.length() - 1 - suffix)
                        == r.text.charAt(r.text.length() - 1 - suffix)) suffix++;
        transformingText = true;
        ed.replace(prefix, current.length() - suffix,
                r.text.substring(prefix, r.text.length() - suffix));
        transformingText = false;
        bodyEdit.setSelection(clamp(r.cursor, 0, ed.length()));
        refreshDynamicSpans();
        scheduleAutosave();
        updateToolbarState();
    }

    void handleEnter(int insertedAt) {
        if (bodyEdit == null || !"editor".equals(screen)) return;
        String current = bodyEdit.getText().toString();
        if (insertedAt < 0 || insertedAt >= current.length()
                || current.charAt(insertedAt) != '\n') return;
        String before = current.substring(0, insertedAt) + current.substring(insertedAt + 1);
        // un titre/une citation en attente ne continue pas à la ligne suivante
        pendingRich.remove("H1"); pendingRich.remove("H2");
        pendingRich.remove("H3"); pendingRich.remove("Q");
        Core.EditResult r = Core.enterKey(before, insertedAt);
        if (r == null) { pushUndo(); updateToolbarState(); return; } // retour à la ligne normal
        applyEditResult(r);
        pushUndo();
    }

    void handleShortcut(int cursorAfterSpace) {
        if (bodyEdit == null || !"editor".equals(screen)) return;
        String current = bodyEdit.getText().toString();
        Core.EditResult r = Core.markdownShortcut(current, cursorAfterSpace);
        if (r == null) return;
        applyEditResult(r);
        if (r.pendingHeading != null) {
            pendingRich.put(r.pendingHeading, 0);
            updateToolbarState();
        }
        pushUndo();
    }

    // ------------------------------------------------- annuler / refaire

    Object[] editorSnapshot() {
        List<Span> spans = new ArrayList<>();
        for (Span sp : extractSpans(bodyEdit.getText())) spans.add(sp.copy());
        return new Object[]{titleEdit.getText().toString(),
                bodyEdit.getText().toString(), spans,
                Math.max(0, bodyEdit.getSelectionStart())};
    }

    void pushUndo() {
        if (bodyEdit == null || titleEdit == null || restoringUndo) return;
        Object[] snap = editorSnapshot();
        Object[] top = undoStack.peek();
        if (top != null && top[0].equals(snap[0]) && top[1].equals(snap[1])
                && spansKey((List<Span>) top[2]).equals(spansKey((List<Span>) snap[2]))) return;
        undoStack.push(snap);
        while (undoStack.size() > 60) undoStack.removeLast();
        redoStack.clear();
        lastUndoPush = System.currentTimeMillis();
        updateToolbarState();
    }

    void maybePushUndo() {
        if (System.currentTimeMillis() - lastUndoPush > 800) pushUndo();
    }

    @SuppressWarnings("unchecked")
    void restoreSnapshot(Object[] snap) {
        restoringUndo = true;
        titleEdit.setText((String) snap[0]);
        Editable ed = Editable.Factory.getInstance().newEditable((String) snap[1]);
        applySpans(ed, (List<Span>) snap[2]);
        bodyEdit.setText(ed);
        bodyEdit.setSelection(clamp((Integer) snap[3], 0, ed.length()));
        restoringUndo = false;
        refreshDynamicSpans();
        scheduleAutosave();
        updateToolbarState();
        bodyEdit.requestFocus();
    }

    void undoEdit() {
        if (undoStack.size() < 2) return;
        redoStack.push(undoStack.pop());
        restoreSnapshot(undoStack.peek());
    }

    void redoEdit() {
        if (redoStack.isEmpty()) return;
        Object[] snap = redoStack.pop();
        undoStack.push(snap);
        restoreSnapshot(snap);
    }

    void searchInNoteDialog() {
        if (bodyEdit == null) return;
        Dialog dlg = makeDialog("Rechercher dans la note");
        LinearLayout box = dialogBox(dlg);
        EditText input = new EditText(this);
        input.setHint("Mot ou phrase…");
        input.setTextColor(ink); input.setHintTextColor(muted);
        input.setSingleLine(true);
        input.setBackground(rounded(surface2, 14, border, 1));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.addView(input);
        TextView count = text("", 13.5f, muted, false);
        box.addView(spacer(8));
        box.addView(count);
        box.addView(spacer(10));
        LinearLayout r = row(); r.setGravity(Gravity.END);
        TextView close = text("Fermer", 15.5f, muted, true);
        close.setPadding(dp(14), dp(10), dp(14), dp(10));
        close.setOnClickListener(v -> dlg.dismiss());
        TextView prev = text("Précédent", 15.5f, accent, true);
        prev.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView next = text("Suivant", 15.5f, Color.WHITE, true);
        next.setPadding(dp(18), dp(10), dp(18), dp(10));
        next.setBackground(rounded(accent, 999, 0, 0));
        java.util.function.IntConsumer go = dir -> {
            String q = input.getText().toString();
            if (q.isEmpty()) { count.setText("Tape un mot à chercher."); return; }
            String hay = Core.normalize(bodyEdit.getText().toString());
            String needle = Core.normalize(q);
            int total = 0, at = -1;
            while ((at = hay.indexOf(needle, at + 1)) >= 0) total++;
            if (total == 0) { count.setText("Aucun résultat."); return; }
            int from = dir > 0 ? Math.max(bodyEdit.getSelectionEnd(), 0)
                    : Math.max(bodyEdit.getSelectionStart() - 1, 0);
            int found = dir > 0 ? hay.indexOf(needle, from)
                    : hay.lastIndexOf(needle, from);
            if (found < 0) found = dir > 0 ? hay.indexOf(needle)
                    : hay.lastIndexOf(needle);
            count.setText(total + " résultat" + (total > 1 ? "s" : ""));
            bodyEdit.requestFocus();
            bodyEdit.setSelection(found, found + q.length());
            if (bodyEdit.getLayout() != null && editorScroll != null) {
                int line = bodyEdit.getLayout().getLineForOffset(found);
                int y = bodyEdit.getLayout().getLineTop(line);
                editorScroll.post(() -> editorScroll.smoothScrollTo(0, Math.max(0, y - dp(30))));
            }
        };
        prev.setOnClickListener(v -> go.accept(-1));
        next.setOnClickListener(v -> go.accept(1));
        r.addView(close); r.addView(prev); r.addView(next);
        box.addView(r);
        dlg.show();
        input.requestFocus();
    }

    void scheduleAutosave() {
        if (autosave != null) handler.removeCallbacks(autosave);
        autosave = () -> saveEditor(true);
        handler.postDelayed(autosave, 700);
    }

    void saveEditor(boolean updateLabel) {
        if (editingId == null || titleEdit == null || bodyEdit == null) return;
        Note n = data.byId(editingId);
        if (n == null) return;
        String title = titleEdit.getText().toString();
        String body = bodyEdit.getText().toString();
        List<Span> spans = extractSpans(bodyEdit.getText());
        boolean changed = !title.equals(n.title) || !body.equals(n.body)
                || !spansKey(spans).equals(spansKey(n.spans));
        n.title = title; n.body = body; n.spans = spans;
        if (changed) {
            n.modifiedAt = System.currentTimeMillis();
            // renommage : les [[liens]] qui visaient l'ancien titre suivent
            if (!title.trim().isEmpty() && !lastKnownTitle.trim().isEmpty()
                    && !Core.normalize(lastKnownTitle.trim()).equals(Core.normalize(title.trim()))) {
                Core.renameLinks(data, lastKnownTitle, title, n.id);
            }
            if (!title.trim().isEmpty()) lastKnownTitle = title;
            saveData();
        }
        if (updateLabel && savedLabel != null) savedLabel.setText(savedText(n));
    }

    String spansKey(List<Span> spans) {
        StringBuilder sb = new StringBuilder();
        for (Span s : spans) sb.append(s.start).append('-').append(s.end).append(s.type)
                .append('=').append(s.value).append(';');
        return sb.toString();
    }

    void closeEditor() {
        if (autosave != null) handler.removeCallbacks(autosave);
        saveEditor(false);
        Note n = editingId == null ? null : data.byId(editingId);
        boolean defaultLook = n != null && n.bgGradient == 0 && n.bgPattern == 0
                && n.bgCustom == 0
                && n.color == clamp(prefs.getInt("defaultColor", 0), 0, NOTE_COLORS.length - 1)
                && n.font == clamp(prefs.getInt("defaultFont", 0), 0, FONT_NAMES.length - 1);
        if (n != null && editingIsNew && n.isEmpty() && !n.pinned
                && n.labelIds.isEmpty() && defaultLook
                && (n.dailyDate == null || n.dailyDate.isEmpty())) {
            data.notes.remove(n);
            saveData();
        }
        editingId = null;
        showHome(true);
    }

    void editorMenu(Note n) {
        Dialog dlg = makeDialog(null);
        LinearLayout box = dialogBox(dlg);
        dialogOption(box, dlg, "Sommaire de la note", this::outlineDialog);
        dialogOption(box, dlg, "Rechercher dans la note", this::searchInNoteDialog);
        dialogOption(box, dlg, "Fond et personnalisation", () -> {
            toolbarPanel = "fond";
            rebuildToolbar();
        });
        dialogOption(box, dlg, "Voir dans le graphe", this::showGraph);
        dialogOption(box, dlg, "Dupliquer la note", () -> {
            saveEditor(false);
            Note copy = n.copy();
            copy.id = Core.newId();
            copy.title = n.title.trim().isEmpty() ? "" : n.title.trim() + " (copie)";
            copy.dailyDate = "";
            long now = System.currentTimeMillis();
            copy.createdAt = now; copy.modifiedAt = now; copy.trashedAt = 0;
            data.notes.add(copy); saveData();
            openEditor(copy.id, false);
        });
        dialogOption(box, dlg, "Partager la note", () -> shareNote(n));
        dialogOption(box, dlg, "Libellés", () -> labelPicker(n));
        dialogOption(box, dlg, n.archived ? "Désarchiver" : "Archiver", () -> {
            saveEditor(false);
            Map<String, long[]> snap = snapshot(java.util.Collections.singletonList(n));
            n.archived = !n.archived;
            if (n.archived) n.pinned = false;
            saveData(); editingId = null; showHome(true);
            showUndo(n.archived ? "Note archivée" : "Note désarchivée", restoreSnapshot(snap));
        });
        dialogOption(box, dlg, "Mettre à la corbeille", () -> {
            saveEditor(false);
            Map<String, long[]> snap = snapshot(java.util.Collections.singletonList(n));
            n.trashedAt = System.currentTimeMillis(); n.pinned = false;
            saveData(); editingId = null; showHome(true);
            showUndo("Note mise à la corbeille", restoreSnapshot(snap));
        });
        dlg.show();
    }

    void shareNote(Note n) {
        saveEditor(false);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        if (!n.title.trim().isEmpty()) send.putExtra(Intent.EXTRA_SUBJECT, n.title.trim());
        send.putExtra(Intent.EXTRA_TEXT, Core.noteToMarkdown(n, data));
        startActivity(Intent.createChooser(send, "Partager la note"));
    }

    void handleShareIn(Intent intent) {
        String textIn = intent.getStringExtra(Intent.EXTRA_TEXT);
        String subj0 = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        if ((textIn == null || textIn.trim().isEmpty())
                && (subj0 == null || subj0.trim().isEmpty())) { showHome(true); return; }
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        Note n = new Note();
        applyDefaultLook(n);
        long now = System.currentTimeMillis();
        n.createdAt = now; n.modifiedAt = now;
        n.title = subject == null ? "" : subject;
        n.body = textIn == null ? "" : textIn;
        data.notes.add(n);
        saveData();
        intent.removeExtra(Intent.EXTRA_TEXT);
        intent.setAction(Intent.ACTION_MAIN);
        openEditor(n.id, false);
        showMessage("Note créée depuis le partage.");
    }

    void labelPicker(Note n) {
        Dialog dlg = makeDialog("Libellés");
        LinearLayout box = dialogBox(dlg);
        if (data.labels.isEmpty())
            box.addView(text("Aucun libellé pour l'instant. Crée le premier ci-dessous.", 14.5f, muted, false));
        for (Label l : new ArrayList<>(data.labels)) {
            final Label lab = l;
            boolean on = n.labelIds.contains(lab.id);
            TextView row = text((on ? "☑  " : "☐  ") + lab.name, 16, ink, false);
            row.setPadding(dp(6), dp(12), dp(6), dp(12));
            row.setOnClickListener(v -> {
                if (n.labelIds.contains(lab.id)) n.labelIds.remove(lab.id);
                else n.labelIds.add(lab.id);
                saveData();
                row.setText((n.labelIds.contains(lab.id) ? "☑  " : "☐  ") + lab.name);
            });
            box.addView(row);
        }
        box.addView(spacer(8));
        TextView create = text("+ Nouveau libellé", 15.5f, accent, true);
        create.setPadding(dp(6), dp(12), dp(6), dp(12));
        create.setOnClickListener(v -> {
            dlg.dismiss();
            inputDialog("Nouveau libellé", "", "Nom du libellé", name -> {
                if (name.isEmpty()) return;
                Label l = findOrCreateLabel(name);
                if (!n.labelIds.contains(l.id)) n.labelIds.add(l.id);
                saveData();
                labelPicker(n);
            });
        });
        box.addView(create);
        dlg.show();
    }

    Label findOrCreateLabel(String name) {
        for (Label l : data.labels)
            if (Core.normalize(l.name).equals(Core.normalize(name))) return l;
        Label l = new Label();
        l.name = name;
        data.labels.add(l);
        return l;
    }

    // ------------------------------------------------------------- libellés

    void showLabels() {
        screen = "labels";
        LinearLayout page = column(16);
        LinearLayout head = row();
        View back = iconBtnDrawn("back", "Retour", false);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        back.setOnClickListener(v -> showHome(true));
        head.addView(back);
        TextView title = text("  Libellés", 24, ink, true);
        head.addView(title);
        page.addView(head);
        page.addView(spacer(16));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = column(0);
        if (data.labels.isEmpty())
            list.addView(text("Aucun libellé. Crée-en un pour organiser tes notes.", 15, muted, false));
        for (Label l : new ArrayList<>(data.labels)) {
            final Label lab = l;
            LinearLayout card = row();
            card.setPadding(dp(16), dp(14), dp(10), dp(14));
            card.setBackground(rounded(surface, 18, border, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);
            LinearLayout texts = column(0);
            texts.addView(text(lab.name, 16.5f, ink, true));
            int count = data.labelCount(lab.id);
            texts.addView(text(count + (count > 1 ? " notes" : " note"), 13, muted, false));
            texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            card.addView(texts);
            TextView rename = text("Renommer", 14, accent, true);
            rename.setPadding(dp(10), dp(8), dp(10), dp(8));
            rename.setOnClickListener(v -> inputDialog("Renommer le libellé", lab.name, "Nom", name -> {
                if (!name.isEmpty()) { lab.name = name; saveData(); showLabels(); }
            }));
            card.addView(rename);
            TextView del = text("Supprimer", 14, 0xFFD6455B, true);
            del.setPadding(dp(10), dp(8), dp(10), dp(8));
            del.setOnClickListener(v -> confirmDialog("Supprimer ce libellé ?",
                    "« " + lab.name + " » sera retiré des notes, mais les notes resteront.",
                    "Supprimer", () -> {
                        if (lab.id.equals(filterLabelId)) filterLabelId = null;
                        data.deleteLabel(lab.id); saveData(); showLabels();
                    }));
            card.addView(del);
            card.setOnClickListener(v -> {
                filterView = Core.View.HOME; filterLabelId = lab.id; showHome(false);
            });
            list.addView(card);
        }
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(scroll);
        TextView create = text("+  Nouveau libellé", 16, Color.WHITE, true);
        create.setGravity(Gravity.CENTER);
        create.setPadding(dp(16), dp(15), dp(16), dp(15));
        create.setBackground(rounded(accent, 18, 0, 0));
        create.setOnClickListener(v -> inputDialog("Nouveau libellé", "", "Nom du libellé", name -> {
            if (!name.isEmpty()) { findOrCreateLabel(name); saveData(); showLabels(); }
        }));
        page.addView(create);
        setScreen(page, true);
    }

    // ------------------------------------------------------------- réglages

    void showSettings() {
        screen = "settings";
        LinearLayout page = column(16);
        LinearLayout head = row();
        View back = iconBtnDrawn("back", "Retour", false);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        back.setOnClickListener(v -> showHome(true));
        head.addView(back);
        head.addView(text("  Réglages", 24, ink, true));
        page.addView(head);
        page.addView(spacer(16));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = column(0);

        String theme = prefs.getString("theme", "system");
        list.addView(settingRow("Thème",
                theme.equals("dark") ? "Sombre" : theme.equals("light") ? "Clair" : "Système",
                () -> choiceDialog("Thème", new String[]{"Système", "Clair", "Sombre"},
                        theme.equals("dark") ? 2 : theme.equals("light") ? 1 : 0, idx -> {
                            prefs.edit().putString("theme",
                                    idx == 2 ? "dark" : idx == 1 ? "light" : "system").apply();
                            computePalette(); showSettings();
                        })));
        list.addView(settingRow("Couleur d'accent",
                ACCENT_NAMES[clamp(prefs.getInt("accent", 0), 0, ACCENT_NAMES.length - 1)],
                () -> choiceDialog("Couleur d'accent", ACCENT_NAMES,
                        clamp(prefs.getInt("accent", 0), 0, ACCENT_NAMES.length - 1), idx -> {
                            prefs.edit().putInt("accent", idx).apply();
                            computePalette(); showSettings();
                        })));
        list.addView(spacer(14));
        list.addView(text("Écriture", 15, muted, true));
        list.addView(spacer(8));
        String[] sizeNames = {"Petite", "Normale", "Grande"};
        int sizeIdx = clamp(prefs.getInt("defaultTextSize", 1), 0, 2);
        list.addView(settingRow("Taille du texte", sizeNames[sizeIdx],
                () -> choiceDialog("Taille du texte", sizeNames, sizeIdx, idx -> {
                    prefs.edit().putInt("defaultTextSize", idx).apply();
                    showSettings();
                })));
        int fontIdx = clamp(prefs.getInt("defaultFont", 0), 0, FONT_NAMES.length - 1);
        list.addView(settingRow("Police des nouvelles notes", FONT_NAMES[fontIdx],
                () -> choiceDialog("Police des nouvelles notes", FONT_NAMES, fontIdx, idx -> {
                    prefs.edit().putInt("defaultFont", idx).apply();
                    showSettings();
                })));
        int colorIdx = clamp(prefs.getInt("defaultColor", 0), 0, NOTE_COLOR_NAMES.length - 1);
        list.addView(settingRow("Fond des nouvelles notes", NOTE_COLOR_NAMES[colorIdx],
                () -> choiceDialog("Fond des nouvelles notes", NOTE_COLOR_NAMES, colorIdx, idx -> {
                    prefs.edit().putInt("defaultColor", idx).apply();
                    showSettings();
                })));
        list.addView(spacer(14));
        list.addView(text("Affichage", 15, muted, true));
        list.addView(spacer(8));
        list.addView(settingRow("Affichage", grid ? "Grille" : "Liste",
                () -> choiceDialog("Affichage", new String[]{"Grille", "Liste"}, grid ? 0 : 1, idx -> {
                    grid = idx == 0;
                    prefs.edit().putBoolean("grid", grid).apply();
                    showSettings();
                })));
        list.addView(settingRow("Tri par défaut", sortName(sort),
                () -> choiceDialog("Tri par défaut",
                        new String[]{"Modification récente", "Date de création", "Titre"},
                        sort.ordinal(), idx -> {
                            sort = Sort.values()[idx];
                            prefs.edit().putInt("sort", idx).apply();
                            showSettings();
                        })));
        int[] trashOptions = {7, 30, 60, 90, 0};
        String[] trashNames = {"7 jours", "30 jours", "60 jours", "90 jours", "Jamais"};
        int trashIdx = 1;
        for (int i = 0; i < trashOptions.length; i++) if (trashOptions[i] == trashDays()) trashIdx = i;
        final int ti = trashIdx;
        list.addView(settingRow("Vider la corbeille après", trashNames[ti],
                () -> choiceDialog("Vider la corbeille après", trashNames, ti, idx -> {
                    prefs.edit().putInt("trashDays", trashOptions[idx]).apply();
                    int purged = data.purgeTrash(System.currentTimeMillis(), trashOptions[idx]);
                    if (purged > 0) saveData();
                    showSettings();
                })));

        list.addView(spacer(14));
        list.addView(text("Sauvegarde", 15, muted, true));
        list.addView(spacer(8));
        list.addView(settingRow("Exporter en JSON", "Tout, réimportable sans perte",
                () -> startExport(REQ_EXPORT_JSON, "application/json", "nota-export.json")));
        list.addView(settingRow("Exporter en Markdown", "Lisible partout",
                () -> startExport(REQ_EXPORT_MD, "text/markdown", "nota-export.md")));
        list.addView(settingRow("Importer", "JSON Nota ou Markdown, sans écraser",
                this::startImport));

        list.addView(spacer(14));
        list.addView(text("Mise à jour", 15, muted, true));
        list.addView(spacer(8));
        list.addView(settingRow("Vérifier les mises à jour",
                "Version " + installedVersionName(),
                () -> checkForUpdate(true)));
        TextView updateInfo = text("Nota vérifie à l'ouverture s'il existe une "
                + "version plus récente sur GitHub et peut la télécharger après "
                + "vérification de son empreinte. Internet sert uniquement à "
                + "cela : aucune note n'est envoyée, aucune télémétrie.",
                13.5f, muted, false);
        updateInfo.setLineSpacing(0, 1.25f);
        list.addView(updateInfo);

        list.addView(spacer(18));
        int active = 0;
        for (Note n : data.notes) if (n.trashedAt == 0) active++;
        TextView about = text("Nota " + VERSION + " · " + active + " note(s), "
                + data.labels.size() + " libellé(s), " + Core.tagCounts(data).size()
                + " tag(s), " + Core.graphEdges(data).size() + " lien(s)\nNotes stockées uniquement sur cet appareil. "
                + "Aucun compte, aucune publicité. Internet uniquement pour la mise à jour.", 13.5f, muted, false);
        about.setLineSpacing(0, 1.25f);
        list.addView(about);
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(scroll);
        setScreen(page, true);
    }

    View settingRow(String title, String value, Runnable action) {
        LinearLayout card = row();
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(rounded(surface, 18, border, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        TextView t = text(title, 16, ink, false);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        card.addView(t);
        card.addView(text(value, 14.5f, muted, false));
        card.addView(text("  ›", 17, muted, false));
        card.setOnClickListener(v -> action.run());
        return card;
    }

    void choiceDialog(String title, String[] options, int current,
                      java.util.function.IntConsumer pick) {
        Dialog dlg = makeDialog(title);
        LinearLayout box = dialogBox(dlg);
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            dialogOption(box, dlg, (i == current ? "✓ " : "    ") + options[i], () -> pick.accept(idx));
        }
        dlg.show();
    }

    // ------------------------------------------------------------- export / import

    void startExport(int request, String mime, String filename) {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime);
        intent.putExtra(Intent.EXTRA_TITLE, filename);
        startActivityForResult(intent, request);
    }
    void startImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"application/json", "text/markdown", "text/plain"});
        startActivityForResult(intent, REQ_IMPORT);
    }

    @Override protected void onActivityResult(int request, int result, Intent intent) {
        super.onActivityResult(request, result, intent);
        if (result != RESULT_OK || intent == null || intent.getData() == null) return;
        Uri uri = intent.getData();
        try {
            if (request == REQ_EXPORT_JSON || request == REQ_EXPORT_MD) {
                String content = request == REQ_EXPORT_JSON ? Core.toJson(data) : Core.toMarkdown(data);
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new Exception("fichier inaccessible");
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                }
                showMessage("Export terminé.");
            } else if (request == REQ_IMPORT) {
                byte[] raw = readAll(getContentResolver().openInputStream(uri));
                if (raw.length > 50 * 1024 * 1024)
                    throw new IllegalArgumentException("fichier trop gros (50 Mo maximum)");
                String content = new String(raw, StandardCharsets.UTF_8);
                // tout-ou-rien : on parse et on valide avant de toucher aux données
                Data imported = content.trim().startsWith("{")
                        ? Core.fromJson(content)
                        : Core.fromMarkdown(content, System.currentTimeMillis());
                confirmImport(imported);
            }
        } catch (IllegalArgumentException e) {
            showMessage("Import refusé, aucune note modifiée : " + e.getMessage());
        } catch (Exception e) {
            showMessage("Échec : " + e.getMessage());
        }
    }

    void confirmImport(Data imported) {
        Dialog dlg = makeDialog("Importer ces notes ?");
        LinearLayout box = dialogBox(dlg);
        box.addView(text(imported.notes.size() + " note(s) et " + imported.labels.size()
                + " libellé(s) seront ajoutés. Tes notes actuelles ne seront jamais écrasées : "
                + "en cas de doublon, la note importée arrive en copie.", 15, muted, false));
        box.addView(spacer(18));
        LinearLayout r = row(); r.setGravity(Gravity.END);
        TextView cancel = text("Annuler", 15.5f, muted, true);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        cancel.setOnClickListener(v -> dlg.dismiss());
        TextView ok = text("Importer", 15.5f, Color.WHITE, true);
        ok.setPadding(dp(18), dp(10), dp(18), dp(10));
        ok.setBackground(rounded(accent, 999, 0, 0));
        ok.setOnClickListener(v -> {
            dlg.dismiss();
            int added = Core.mergeImport(data, imported);
            saveData();
            filterView = Core.View.HOME; filterLabelId = null; query = "";
            showHome(false);
            showMessage(added + " note(s) importée(s).");
        });
        r.addView(cancel); r.addView(ok);
        box.addView(r);
        dlg.show();
    }

    // ------------------------------------------------------------- mise à jour directe

    String installedVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName == null ? VERSION : info.versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return VERSION;
        }
    }

    int installedVersionCode() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28
                    ? (int) info.getLongVersionCode() : info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return VERSION_CODE;
        }
    }

    void checkForUpdateOnOpen() {
        if (updateCheckedThisSession) return;
        updateCheckedThisSession = true;
        checkForUpdate(false);
    }

    /**
     * manual=false : silence si à jour ou échec réseau, encadré seulement
     * si nouvelle version. manual=true : réponse explicite dans les 3 cas,
     * un échec ne dit jamais « à jour ».
     */
    void checkForUpdate(final boolean manual) {
        if (updateCheckRunning) {
            if (manual) showMessage("Vérification déjà en cours…");
            return;
        }
        updateCheckRunning = true;
        if (manual) showMessage("Recherche de mise à jour…");
        new Thread(() -> {
            UpdateLogic.Info info = null;
            Exception failure = null;
            try {
                info = UpdateChecker.fetchLatest();
            } catch (Exception e) {
                failure = e;
            }
            final UpdateLogic.Info found = info;
            final Exception error = failure;
            final UpdateLogic.CheckState state = error != null
                    ? UpdateLogic.failureState()
                    : UpdateLogic.state(installedVersionCode(), found);
            runOnUiThread(() -> {
                updateCheckRunning = false;
                if (isFinishing() || isDestroyed()) return;
                if (state == UpdateLogic.CheckState.UPDATE_AVAILABLE) {
                    showUpdateDialog(found);
                } else if (!manual) {
                    // À jour ou échec à l'ouverture : silence.
                } else if (state == UpdateLogic.CheckState.UP_TO_DATE) {
                    messageDialog("Aucune mise à jour",
                            "Nota est à jour (version " + installedVersionName() + ").",
                            "OK", null, null);
                } else {
                    messageDialog("Vérification impossible",
                            "Impossible de vérifier les mises à jour sur GitHub "
                                    + "pour le moment. Vérifie la connexion Internet, "
                                    + "puis réessaie."
                                    + (error != null && error.getMessage() != null
                                            ? "\n\nDétail : " + error.getMessage() : ""),
                            "OK", null, null);
                }
            });
        }).start();
    }

    void showUpdateDialog(UpdateLogic.Info info) {
        String message = "La version " + info.version + " de Nota est disponible "
                + "sur GitHub (tu as la " + installedVersionName() + "). "
                + "Tes notes seront conservées.";
        if (!info.notes.trim().isEmpty()) message += "\n\n" + info.notes.trim();
        messageDialog("Nouvelle version " + info.version + " disponible", message,
                "Mettre à jour", "Plus tard", () -> startUpdateDownload(info));
    }

    void startUpdateDownload(UpdateLogic.Info info) {
        Dialog dlg = makeDialog("Mise à jour");
        dlg.setCancelable(false);
        LinearLayout box = dialogBox(dlg);
        TextView label = text("Téléchargement de la version " + info.version + "…",
                15, muted, false);
        box.addView(label);
        box.addView(spacer(14));
        ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        bar.setProgressTintList(ColorStateList.valueOf(accent));
        bar.setIndeterminateTintList(ColorStateList.valueOf(accent));
        box.addView(bar);
        dlg.show();

        new Thread(() -> {
            try {
                // Tous les flux sont fermés et le SHA-256 vérifié avant le retour.
                File apk = UpdateChecker.downloadApk(this, info, (percent, bytes) ->
                        runOnUiThread(() -> {
                            if (percent >= 0) {
                                bar.setIndeterminate(false);
                                bar.setProgress(percent);
                                label.setText("Téléchargement de la version "
                                        + info.version + " : " + percent + " %");
                            }
                        }));
                runOnUiThread(() -> {
                    dlg.dismiss();
                    if (isFinishing() || isDestroyed()) return;
                    installDownloadedApk(apk);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    dlg.dismiss();
                    if (isFinishing() || isDestroyed()) return;
                    messageDialog("Mise à jour interrompue",
                            e.getMessage() == null ? "Téléchargement impossible."
                                    : e.getMessage(),
                            "OK", null, null);
                });
            }
        }).start();
    }

    boolean canInstallPackages() {
        return Build.VERSION.SDK_INT < 26
                || getPackageManager().canRequestPackageInstalls();
    }

    void installDownloadedApk(File apk) {
        if (canInstallPackages()) {
            launchInstaller(apk);
            return;
        }
        pendingInstallFile = apk;
        messageDialog("Autorisation nécessaire",
                "Pour installer la mise à jour téléchargée depuis GitHub, Android "
                        + "demande d'autoriser Nota à installer des applications. "
                        + "Active « Autoriser depuis cette source », puis reviens "
                        + "ici : l'installation démarrera automatiquement.",
                "Ouvrir le réglage", "Annuler", () -> {
                    try {
                        startActivity(new Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        pendingInstallFile = null;
                        showMessage("Réglage d'autorisation introuvable sur cet appareil.");
                    }
                }, () -> pendingInstallFile = null);
    }

    void launchInstaller(File apk) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(ApkProvider.uriFor(apk), ApkProvider.MIME_APK);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            showMessage("Installateur Android introuvable : " + e.getMessage());
        }
    }

    // ------------------------------------------- liens, tags, journal, graphe

    void openEditorKeepCursor(String id) {
        int sel = bodyEdit == null ? 0 : Math.max(0, bodyEdit.getSelectionStart());
        int scrollY = editorScroll == null ? 0 : editorScroll.getScrollY();
        saveEditor(false);
        openEditor(id, editingIsNew);
        if (bodyEdit != null) {
            int pos = Math.min(sel, bodyEdit.getText().length());
            bodyEdit.setSelection(pos);
            bodyEdit.requestFocus();
        }
        if (editorScroll != null) editorScroll.post(() -> editorScroll.scrollTo(0, scrollY));
    }

    String statsText(String body) {
        int words = Core.wordCount(body);
        int chars = body == null ? 0 : body.length();
        int min = Core.readingMinutes(body);
        return words + " mot" + (words > 1 ? "s" : "") + " · " + chars + " car."
                + (min > 0 ? " · ~" + min + " min" : "");
    }

    CharSequence highlightExcerpt(String excerpt, String query) {
        SpannableString ss = new SpannableString(excerpt);
        String hay = Core.normalize(excerpt);
        for (String raw : Core.splitQuery(query.trim())) {
            String tok = Core.normalize(raw);
            if (tok.isEmpty() || tok.contains(":") || tok.startsWith("#")) continue;
            int at = hay.indexOf(tok);
            if (at >= 0 && at + tok.length() <= ss.length()) {
                ss.setSpan(new BackgroundColorSpan(dark ? 0xFF4A3F7A : 0xFFFFE9A8),
                        at, at + tok.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ss.setSpan(new StyleSpan(Typeface.BOLD), at, at + tok.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return ss;
    }

    void insertAtCursor(String before, String after) {
        if (bodyEdit == null) return;
        Editable ed = bodyEdit.getText();
        int a = Math.max(0, bodyEdit.getSelectionStart());
        int b = Math.max(a, bodyEdit.getSelectionEnd());
        String selected = ed.subSequence(a, b).toString();
        applyingSpan = true;
        ed.replace(a, b, before + selected + after);
        applyingSpan = false;
        bodyEdit.requestFocus();
        bodyEdit.setSelection(a + before.length() + selected.length());
        scheduleAutosave();
        handler.post(this::updateLinkSuggestions);
    }

    final class NoteLinkSpan extends ClickableSpan {
        final String target;
        NoteLinkSpan(String target) { this.target = target; }
        @Override public void onClick(View widget) { openLinkTarget(target); }
        @Override public void updateDrawState(android.text.TextPaint ds) {
            ds.setColor(accent); ds.setUnderlineText(true);
        }
    }
    final class NoteTagSpan extends ClickableSpan {
        final String tag;
        NoteTagSpan(String tag) { this.tag = tag; }
        @Override public void onClick(View widget) {
            saveEditor(false);
            filterView = Core.View.HOME; filterLabelId = null; filterTag = tag;
            editingId = null; showHome(false);
        }
        @Override public void updateDrawState(android.text.TextPaint ds) {
            ds.setColor(accent); ds.setUnderlineText(false);
        }
    }

    /**
     * Spans dynamiques de l'éditeur (jamais persistés) : liens [[...]] et
     * #tags cliquables, glyphes de cases/puces agrandis, texte des cases
     * cochées barré et atténué.
     */
    void refreshDynamicSpans() {
        if (bodyEdit == null || !"editor".equals(screen)) return;
        Editable ed = bodyEdit.getText();
        applyingSpan = true;
        for (NoteLinkSpan sp : ed.getSpans(0, ed.length(), NoteLinkSpan.class)) ed.removeSpan(sp);
        for (NoteTagSpan sp : ed.getSpans(0, ed.length(), NoteTagSpan.class)) ed.removeSpan(sp);
        for (CheckedSpan sp : ed.getSpans(0, ed.length(), CheckedSpan.class)) ed.removeSpan(sp);
        for (MarkerSpan sp : ed.getSpans(0, ed.length(), MarkerSpan.class)) ed.removeSpan(sp);
        String body = ed.toString();
        Note current = editingId == null ? null : data.byId(editingId);
        int offset = 0;
        for (String line : body.split("\n", -1)) {
            int lineStart = offset;
            offset += line.length() + 1;
            Core.ListLine ll = Core.parseListLine(line);
            if (ll == null) continue;
            int markerAt = lineStart + ll.markerStart;
            if (ll.kind == Core.ListLine.CHECK) {
                ed.setSpan(new MarkerSpan(1.45f, ll.checked ? accent
                                : current == null ? muted : noteMuted(current)),
                        markerAt, markerAt + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (ll.checked && lineStart + ll.contentStart < lineStart + line.length())
                    ed.setSpan(new CheckedSpan(), lineStart + ll.contentStart,
                            lineStart + line.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (ll.kind == Core.ListLine.BULLET_K) {
                ed.setSpan(new MarkerSpan(1.25f, accent), markerAt, markerAt + 1,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        for (Core.Link l : Core.extractLinks(body))
            ed.setSpan(new NoteLinkSpan(l.target), l.start, l.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        // tags cherchés sur le corps d'origine, hors liens
        java.util.List<int[]> linkRanges = new ArrayList<>();
        for (Core.Link l : Core.extractLinks(body)) linkRanges.add(new int[]{l.start, l.end});
        java.util.regex.Matcher tm = Core.TAG_PATTERN.matcher(body);
        while (tm.find()) {
            boolean inLink = false;
            for (int[] r : linkRanges) if (tm.start() >= r[0] && tm.start() < r[1]) inLink = true;
            if (!inLink)
                ed.setSpan(new NoteTagSpan(tm.group(1)), tm.start(), tm.end(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        applyingSpan = false;
    }

    void openLinkTarget(String target) {
        saveEditor(false);
        Note dest = Core.resolveLink(data, target, editingId);
        if (dest != null) {
            if (dest.archived) { dest.archived = false; saveData(); }
            openEditor(dest.id, false);
            return;
        }
        messageDialog("Note introuvable",
                "Aucune note ne s'appelle « " + target + " ». La créer maintenant ?",
                "Créer la note", "Annuler", () -> {
                    Note n = new Note();
                    applyDefaultLook(n);
                    long now = System.currentTimeMillis();
                    n.title = target; n.createdAt = now; n.modifiedAt = now;
                    data.notes.add(n); saveData();
                    openEditor(n.id, false);
                });
    }

    /** Suggestions pendant la frappe de [[… : notes existantes + création. */
    void updateLinkSuggestions() {
        if (suggestBar == null || bodyEdit == null || !"editor".equals(screen)) return;
        suggestBar.removeAllViews();
        Editable ed = bodyEdit.getText();
        int cursor = bodyEdit.getSelectionStart();
        if (cursor < 2) { suggestBar.setVisibility(View.GONE); return; }
        String before = ed.subSequence(0, cursor).toString();
        int open = before.lastIndexOf("[[");
        if (open < 0 || before.indexOf("]]", open) >= 0
                || before.substring(open).contains("\n")) {
            suggestBar.setVisibility(View.GONE); return;
        }
        String partial = before.substring(open + 2);
        if (partial.contains("|") || partial.contains("#")) {
            suggestBar.setVisibility(View.GONE); return;
        }
        String want = Core.normalize(partial.trim());
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = row();
        int shown = 0;
        List<Note> candidates = new ArrayList<>();
        for (Note n : data.notes)
            if (n.trashedAt == 0 && !n.id.equals(editingId) && !n.title.trim().isEmpty()
                    && Core.normalize(n.title).contains(want)) candidates.add(n);
        Core.sortNotes(candidates, Sort.MODIFIED, false);
        for (Note n : candidates) {
            if (shown++ >= 8) break;
            final String title = n.title.trim();
            TextView c = chip(title, false);
            c.setOnClickListener(v -> completeLink(open, cursor, title));
            chips.addView(c);
        }
        if (!partial.trim().isEmpty()
                && Core.resolveLink(data, partial.trim(), editingId) == null) {
            TextView create = chip("+ Créer « " + partial.trim() + " »", true);
            create.setOnClickListener(v -> completeLink(open, cursor, partial.trim()));
            chips.addView(create);
        }
        if (chips.getChildCount() == 0) { suggestBar.setVisibility(View.GONE); return; }
        hsv.addView(chips);
        suggestBar.addView(hsv);
        suggestBar.setVisibility(View.VISIBLE);
    }

    void completeLink(int open, int cursor, String title) {
        Editable ed = bodyEdit.getText();
        String after = ed.subSequence(cursor, Math.min(ed.length(), cursor + 2)).toString();
        applyingSpan = true;
        ed.replace(open, cursor, "[[" + title + (after.equals("]]") ? "" : "]]"));
        applyingSpan = false;
        int pos = open + title.length() + 4;
        bodyEdit.setSelection(Math.min(pos, ed.length()));
        suggestBar.setVisibility(View.GONE);
        scheduleAutosave();
        handler.post(this::refreshDynamicSpans);
    }

    /** Sous le corps : tags, liens sortants, rétroliens. */
    void refreshEditorInfo(Note n) {
        if (infoBox == null) return;
        infoBox.removeAllViews();
        java.util.List<String> tags = Core.extractTags(n.body);
        java.util.List<Core.Link> links = Core.extractLinks(n.body);
        java.util.List<Note> backs = Core.backlinks(data, n);
        if (tags.isEmpty() && links.isEmpty() && backs.isEmpty()) return;
        infoBox.addView(spacer(18));
        View line = new View(this);
        line.setBackgroundColor(border);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        infoBox.addView(line);
        if (!tags.isEmpty()) {
            infoBox.addView(spacer(12));
            infoBox.addView(text("Tags", 13, muted, true));
            infoBox.addView(spacer(7));
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = row();
            for (String tag : tags) {
                TextView c = chip("#" + tag, false);
                c.setOnClickListener(v -> {
                    saveEditor(false);
                    filterView = Core.View.HOME; filterLabelId = null; filterTag = tag;
                    editingId = null; showHome(false);
                });
                chips.addView(c);
            }
            hsv.addView(chips);
            infoBox.addView(hsv);
        }
        if (!links.isEmpty()) {
            infoBox.addView(spacer(14));
            infoBox.addView(text("Liens vers", 13, muted, true));
            java.util.Set<String> seen = new HashSet<>();
            for (Core.Link l : links) {
                if (!seen.add(Core.normalize(l.target))) continue;
                Note dest = Core.resolveLink(data, l.target, n.id);
                infoBox.addView(infoRow(l.display(),
                        dest == null ? "note à créer" : "ouvrir",
                        () -> openLinkTarget(l.target)));
            }
        }
        if (!backs.isEmpty()) {
            infoBox.addView(spacer(14));
            infoBox.addView(text("Notes qui mentionnent celle-ci (" + backs.size() + ")", 13, muted, true));
            for (Note b : backs) {
                String title = b.title.trim().isEmpty() ? Core.firstLine(b.body) : b.title.trim();
                infoBox.addView(infoRow(title.isEmpty() ? "Note sans titre" : title, "ouvrir",
                        () -> { saveEditor(false); openEditor(b.id, false); }));
            }
        }
        infoBox.addView(spacer(20));
    }

    View infoRow(String title, String action, Runnable onTap) {
        LinearLayout r = row();
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.setBackground(rounded(surface, 16, border, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(7);
        r.setLayoutParams(lp);
        TextView t = text(title, 15, ink, false);
        t.setMaxLines(1);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(t);
        r.addView(text(action + " ›", 13.5f, accent, true));
        r.setOnClickListener(v -> onTap.run());
        r.setContentDescription(title + ", " + action);
        return r;
    }

    void outlineDialog() {
        if (editingId == null) return;
        saveEditor(false);
        Note n = data.byId(editingId);
        if (n == null) return;
        java.util.List<Object[]> heads = Core.outline(n);
        Dialog dlg = makeDialog("Sommaire");
        LinearLayout box = dialogBox(dlg);
        box.addView(text(statsText(n.body), 13.5f, muted, false));
        box.addView(spacer(8));
        if (heads.isEmpty()) {
            box.addView(text("Aucun titre de section. Sélectionne une ligne puis touche « Titre » dans la barre d'outils.",
                    15, muted, false));
        }
        for (Object[] h : heads) {
            final int pos = (Integer) h[1];
            dialogOption(box, dlg, (String) h[0], () -> {
                if (bodyEdit == null) return;
                bodyEdit.requestFocus();
                bodyEdit.setSelection(Math.min(pos, bodyEdit.getText().length()));
                if (bodyEdit.getLayout() != null && editorScroll != null) {
                    int line = bodyEdit.getLayout().getLineForOffset(
                            Math.min(pos, bodyEdit.getText().length()));
                    int y = bodyEdit.getLayout().getLineTop(line);
                    editorScroll.post(() -> editorScroll.smoothScrollTo(0, Math.max(0, y - dp(20))));
                }
            });
        }
        dlg.show();
    }

    String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
    }
    String todayLabel() {
        return new SimpleDateFormat("d MMMM yyyy", Locale.FRENCH).format(new Date());
    }

    void openDailyNote() {
        if ("editor".equals(screen)) saveEditor(false);
        boolean[] created = new boolean[1];
        Note n = Core.dailyNote(data, todayKey(),
                "Journal — " + todayLabel(),
                "Aujourd'hui\n\nÀ faire\n☐ \n\nNotes\n\n#journal",
                System.currentTimeMillis(), created);
        if (created[0]) { applyDefaultLook(n); saveData(); }
        if (n.archived) { n.archived = false; saveData(); }
        selection.clear();
        openEditor(n.id, false);
    }

    void templatesDialog() {
        Dialog dlg = makeDialog("Nouvelle note depuis un modèle");
        LinearLayout box = dialogBox(dlg);
        for (Core.Template t : Core.templates()) {
            dialogOption(box, dlg, t.name, () -> {
                if ("editor".equals(screen)) saveEditor(false);
                Note n = new Note();
                applyDefaultLook(n);
                long now = System.currentTimeMillis();
                n.title = Core.renderTemplate(t.title, todayLabel());
                n.body = Core.renderTemplate(t.body, todayLabel());
                n.createdAt = now; n.modifiedAt = now;
                if (filterLabelId != null) n.labelIds.add(filterLabelId);
                data.notes.add(n); saveData();
                selection.clear();
                openEditor(n.id, false);
            });
        }
        dlg.show();
    }

    void commandPalette() {
        Dialog dlg = makeDialog("Palette d'actions");
        LinearLayout box = dialogBox(dlg);
        EditText input = new EditText(this);
        input.setHint("Tape une action…");
        input.setTextColor(ink); input.setHintTextColor(muted);
        input.setSingleLine(true);
        input.setBackground(rounded(surface2, 14, border, 1));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.addView(input);
        box.addView(spacer(8));
        LinearLayout actions = column(0);
        box.addView(actions);
        java.util.List<Object[]> all = new ArrayList<>();
        all.add(new Object[]{"Nouvelle note", (Runnable) this::newNote});
        all.add(new Object[]{"Note du jour", (Runnable) this::openDailyNote});
        all.add(new Object[]{"Nouvelle note depuis un modèle", (Runnable) this::templatesDialog});
        all.add(new Object[]{"Graphe des notes", (Runnable) this::showGraph});
        all.add(new Object[]{"Tags", (Runnable) this::showTags});
        all.add(new Object[]{"Libellés", (Runnable) this::showLabels});
        all.add(new Object[]{"Archive", (Runnable) () -> {
            filterView = Core.View.ARCHIVE; filterLabelId = null; filterTag = null; showHome(false); }});
        all.add(new Object[]{"Corbeille", (Runnable) () -> {
            filterView = Core.View.TRASH; filterLabelId = null; filterTag = null; showHome(false); }});
        all.add(new Object[]{"Recherche avancée : aide", (Runnable) this::searchHelpDialog});
        all.add(new Object[]{"Réglages", (Runnable) this::showSettings});
        Runnable fill = () -> {
            actions.removeAllViews();
            String want = Core.normalize(input.getText().toString().trim());
            for (Object[] a : all) {
                if (!want.isEmpty() && !Core.normalize((String) a[0]).contains(want)) continue;
                dialogOption(actions, dlg, (String) a[0], (Runnable) a[1]);
            }
            if (actions.getChildCount() == 0)
                actions.addView(text("Aucune action ne correspond.", 15, muted, false));
        };
        fill.run();
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { fill.run(); }
        });
        dlg.show();
        input.requestFocus();
    }

    void searchHelpDialog() {
        messageDialog("Recherche avancée",
                "Combine les mots et les opérateurs dans le champ de recherche :\n\n"
                + "• tag:projet ou #projet — notes avec ce tag\n"
                + "• libellé:courses — notes avec ce libellé\n"
                + "• titre:réunion — mot dans le titre\n"
                + "• épinglée — notes épinglées\n"
                + "• liste — notes avec liste à cocher\n"
                + "• journal — notes du jour\n"
                + "• \"phrase exacte\" — entre guillemets\n\n"
                + "Exemple : tag:projet épinglée budget",
                "Compris", null, null);
    }

    void showTags() {
        screen = "tags";
        LinearLayout page = column(16);
        LinearLayout head = row();
        View back = iconBtnDrawn("back", "Retour", false);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        back.setOnClickListener(v -> showHome(true));
        head.addView(back);
        head.addView(text("  Tags", 24, ink, true));
        page.addView(head);
        page.addView(spacer(8));
        page.addView(text("Écris #mot dans une note pour la taguer. Touche un tag pour filtrer.",
                14, muted, false));
        page.addView(spacer(14));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = column(0);
        java.util.List<String[]> tags = Core.tagCounts(data);
        if (tags.isEmpty())
            list.addView(text("Aucun tag pour l'instant.", 15, muted, false));
        for (String[] t : tags) {
            final String tag = t[0];
            LinearLayout card = row();
            card.setPadding(dp(16), dp(15), dp(16), dp(15));
            card.setBackground(rounded(surface, 18, border, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);
            TextView name = text("#" + tag, 16.5f, accent, true);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            card.addView(name);
            int count = Integer.parseInt(t[1]);
            card.addView(text(count + (count > 1 ? " notes" : " note"), 13.5f, muted, false));
            card.setOnClickListener(v -> {
                filterView = Core.View.HOME; filterLabelId = null; filterTag = tag;
                showHome(false);
            });
            list.addView(card);
        }
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(scroll);
        setScreen(page, true);
    }

    // ------------------------------------------------------------- graphe

    void showGraph() {
        if ("editor".equals(screen)) saveEditor(false);
        screen = "graph";
        LinearLayout page = column(16);
        LinearLayout head = row();
        View back = iconBtnDrawn("back", "Retour", false);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        back.setOnClickListener(v -> showHome(true));
        head.addView(back);
        head.addView(text("  Graphe", 24, ink, true));
        page.addView(head);
        page.addView(spacer(6));
        int total = 0;
        for (Note n : data.notes) if (n.trashedAt == 0 && !n.isEmpty()) total++;
        java.util.List<Note> nodes = Core.graphNotes(data, 300);
        String info = nodes.size() + " note(s) · " + Core.graphEdges(data).size()
                + " lien(s). Touche un point pour ouvrir la note, pince pour zoomer.";
        if (total > nodes.size())
            info += "\nLimite d'affichage : les 300 notes les plus liées sur " + total + ".";
        if (Core.graphEdges(data).isEmpty())
            info += "\nAucun lien pour l'instant : tape [[ dans une note pour la relier à une autre.";
        TextView infoView = text(info, 13.5f, muted, false);
        infoView.setLineSpacing(0, 1.25f);
        page.addView(infoView);
        page.addView(spacer(10));
        GraphView graph = new GraphView(nodes);
        graph.setBackground(rounded(surface, 22, border, 1));
        graph.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        graph.setContentDescription("Graphe des notes liées");
        page.addView(graph);
        setScreen(page, true);
    }

    final class GraphView extends View {
        final java.util.List<Note> nodes;
        final java.util.List<int[]> edges = new ArrayList<>();
        float[][] pos;
        float scale = 1f, offsetX = 0f, offsetY = 0f;
        float lastX, lastY, lastDist;
        boolean moved;
        GraphView(java.util.List<Note> nodes) {
            super(MainActivity.this);
            this.nodes = nodes;
            Map<String, Integer> index = new java.util.HashMap<>();
            for (int i = 0; i < nodes.size(); i++) index.put(nodes.get(i).id, i);
            for (String[] e : Core.graphEdges(data)) {
                Integer a = index.get(e[0]), b = index.get(e[1]);
                if (a != null && b != null) edges.add(new int[]{a, b});
            }
            layoutNodes();
        }
        void layoutNodes() {
            int n = nodes.size();
            pos = new float[n][2];
            if (n == 0) return;
            for (int i = 0; i < n; i++) {
                double ang = 2 * Math.PI * i / n;
                double r = n == 1 ? 0 : 0.36;
                pos[i][0] = (float) (0.5 + r * Math.cos(ang));
                pos[i][1] = (float) (0.5 + r * Math.sin(ang));
            }
            // relaxation simple : répulsion + ressorts sur les liens
            int iterations = n > 150 ? 45 : 110;
            for (int it = 0; it < iterations; it++) {
                float[][] force = new float[n][2];
                for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
                    float dx = pos[i][0] - pos[j][0], dy = pos[i][1] - pos[j][1];
                    float d2 = dx * dx + dy * dy + 0.0004f;
                    float f = 0.0016f / d2;
                    float d = (float) Math.sqrt(d2);
                    force[i][0] += dx / d * f; force[i][1] += dy / d * f;
                    force[j][0] -= dx / d * f; force[j][1] -= dy / d * f;
                }
                for (int[] e : edges) {
                    float dx = pos[e[1]][0] - pos[e[0]][0], dy = pos[e[1]][1] - pos[e[0]][1];
                    float d = (float) Math.sqrt(dx * dx + dy * dy) + 0.0001f;
                    float f = (d - 0.16f) * 0.045f;
                    force[e[0]][0] += dx / d * f; force[e[0]][1] += dy / d * f;
                    force[e[1]][0] -= dx / d * f; force[e[1]][1] -= dy / d * f;
                }
                for (int i = 0; i < n; i++) {
                    force[i][0] += (0.5f - pos[i][0]) * 0.012f;
                    force[i][1] += (0.5f - pos[i][1]) * 0.012f;
                    pos[i][0] = clampF(pos[i][0] + clampF(force[i][0], -0.02f, 0.02f), 0.05f, 0.95f);
                    pos[i][1] = clampF(pos[i][1] + clampF(force[i][1], -0.02f, 0.02f), 0.05f, 0.95f);
                }
            }
        }
        float clampF(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }
        float px(float x) { return (x * getWidth()) * scale + offsetX; }
        float py(float y) { return (y * getHeight()) * scale + offsetY; }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setColor(border); edge.setStrokeWidth(dp(1.4f));
            for (int[] e : edges)
                cv.drawLine(px(pos[e[0]][0]), py(pos[e[0]][1]),
                        px(pos[e[1]][0]), py(pos[e[1]][1]), edge);
            Paint node = new Paint(Paint.ANTI_ALIAS_FLAG);
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setColor(muted); label.setTextSize(dp(10.5f));
            label.setTextAlign(Paint.Align.CENTER);
            boolean showLabels = nodes.size() <= 90 || scale > 1.7f;
            for (int i = 0; i < nodes.size(); i++) {
                Note n = nodes.get(i);
                int degree = 0;
                for (int[] e : edges) if (e[0] == i || e[1] == i) degree++;
                float r = dp(5 + Math.min(7, degree * 1.4f));
                node.setColor(n.color > 0 ? accent : (dark ? 0xFF8E97B8 : 0xFF7A8099));
                if (degree > 0) node.setColor(accent);
                cv.drawCircle(px(pos[i][0]), py(pos[i][1]), r, node);
                if (showLabels) {
                    String t = n.title.trim().isEmpty() ? Core.firstLine(n.body) : n.title.trim();
                    if (t.length() > 22) t = t.substring(0, 22) + "…";
                    if (!t.isEmpty()) cv.drawText(t, px(pos[i][0]), py(pos[i][1]) - r - dp(4), label);
                }
            }
            if (nodes.isEmpty()) {
                label.setTextSize(dp(15));
                cv.drawText("Aucune note à afficher.", getWidth() / 2f, getHeight() / 2f, label);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getPointerCount() == 2) {
                float dx = ev.getX(0) - ev.getX(1), dy = ev.getY(0) - ev.getY(1);
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (ev.getActionMasked() == MotionEvent.ACTION_MOVE && lastDist > 0) {
                    scale = clampF(scale * dist / lastDist, 0.55f, 4.5f);
                    invalidate();
                }
                lastDist = dist; moved = true;
                return true;
            }
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = ev.getX(); lastY = ev.getY(); moved = false; lastDist = 0;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getX() - lastX, dy = ev.getY() - lastY;
                    if (Math.abs(dx) + Math.abs(dy) > dp(4)) moved = true;
                    if (moved) { offsetX += dx; offsetY += dy; invalidate(); }
                    lastX = ev.getX(); lastY = ev.getY();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (!moved) {
                        int best = -1; float bestD = dp(30);
                        for (int i = 0; i < nodes.size(); i++) {
                            float dx = ev.getX() - px(pos[i][0]), dy = ev.getY() - py(pos[i][1]);
                            float d = (float) Math.sqrt(dx * dx + dy * dy);
                            if (d < bestD) { bestD = d; best = i; }
                        }
                        if (best >= 0) {
                            Note n = nodes.get(best);
                            if (n.archived) { n.archived = false; saveData(); }
                            openEditor(n.id, false);
                        }
                    }
                    return true;
            }
            return super.onTouchEvent(ev);
        }
    }

}
