package fr.dartist.nota;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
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
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
    static final String VERSION = "0.1.1";
    static final int VERSION_CODE = 2;
    static final int REQ_EXPORT_JSON = 11, REQ_EXPORT_MD = 12, REQ_IMPORT = 13;
    static final int RENDER_STEP = 200;

    static final int[] ACCENTS = {0xFF7C5CFF, 0xFF00A8C8, 0xFFE5488C, 0xFFF08A1D, 0xFF2FA84F, 0xFF3D7BFF};
    static final String[] ACCENT_NAMES = {"Violet", "Cyan", "Rose", "Orange", "Vert", "Bleu"};
    // teintes de notes : [clair, sombre], index 0 = aucune
    static final int[][] NOTE_COLORS = {
        {0, 0}, {0xFFE9E2FF, 0xFF2E2450}, {0xFFD8F3FA, 0xFF173F4A},
        {0xFFFFE0EC, 0xFF4A2136}, {0xFFFFEBCB, 0xFF4A3418},
        {0xFFDFF3DF, 0xFF1E4028}, {0xFFFFF3B8, 0xFF47401A},
        {0xFFE3E8FF, 0xFF26305A},
    };
    static final String[] NOTE_COLOR_NAMES = {"Aucune", "Violet", "Cyan", "Rose", "Orange", "Vert", "Jaune", "Bleu"};

    Core.Data data = new Data();
    SharedPreferences prefs;
    Handler handler = new Handler(Looper.getMainLooper());

    // état d'écran
    String screen = "home"; // home, editor, settings, labels
    Core.View filterView = Core.View.HOME;
    String filterLabelId = null;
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
    TextView savedLabel;
    Set<String> pendingStyles = new HashSet<>();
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
        if ("settings".equals(screen) || "labels".equals(screen)) { showHome(true); return; }
        if (filterView != Core.View.HOME || filterLabelId != null) {
            filterView = Core.View.HOME; filterLabelId = null; showHome(false); return;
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
        } catch (Exception e) {
            // jamais de perte silencieuse : on garde une copie du fichier illisible
            try {
                File backup = new File(getFilesDir(), "nota-illisible-" + System.currentTimeMillis() + ".json");
                copyFile(f, backup);
            } catch (Exception ignored) {}
            data = new Data();
            handler.post(() -> showMessage("Fichier de notes illisible : copie de secours conservée, Nota repart à vide."));
        }
    }

    void saveData() {
        try {
            File tmp = new File(getFilesDir(), "nota.json.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(Core.toJson(data).getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(dataFile())) {
                try (FileOutputStream out = new FileOutputStream(dataFile())) {
                    out.write(Core.toJson(data).getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            showMessage("Échec d'enregistrement local : " + e.getMessage());
        }
    }

    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int r;
        try (InputStream i = in) { while ((r = i.read(buf)) > 0) bos.write(buf, 0, r); }
        return bos.toByteArray();
    }
    static void copyFile(File a, File b) throws Exception {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[8192]; int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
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

    TextView chip(String label, boolean active) {
        TextView t = text(label, 13.5f, active ? Color.WHITE : ink, active);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
        lp.leftMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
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
        t.setPadding(dp(6), dp(13), dp(6), dp(13));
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
            if (i == 3) { box.addView(gridRow); box.addView(spacer(10)); gridRow = row(); }
        }
        box.addView(gridRow);
        dlg.show();
    }

    // ------------------------------------------------------------- accueil

    String homeTitle() {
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
            TextView title = text(homeTitle(), 27, ink, true);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            head.addView(title);
            TextView menu = iconBtn("⋮", "Menu");
            menu.setOnClickListener(v -> homeMenu());
            head.addView(menu);
            page.addView(head);
            page.addView(spacer(12));
            // recherche
            EditText search = new EditText(this);
            search.setHint("Rechercher une note…");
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
                    () -> { filterView = Core.View.HOME; filterLabelId = null; showHome(false); }));
            chips.addView(filterChip("Épinglées", filterView == Core.View.PINNED,
                    () -> { filterView = Core.View.PINNED; filterLabelId = null; showHome(false); }));
            chips.addView(filterChip("Listes", filterView == Core.View.LISTS,
                    () -> { filterView = Core.View.LISTS; filterLabelId = null; showHome(false); }));
            for (Label l : data.labels) {
                final Label lab = l;
                chips.addView(filterChip(l.name, l.id.equals(filterLabelId),
                        () -> { filterView = Core.View.HOME; filterLabelId = lab.id; showHome(false); }));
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
            for (int i = 0; i < shown; i++)
                (i % 2 == 0 ? left : right).addView(noteCard(notes.get(i)));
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
                return filterLabelId != null ? "Aucune note avec ce libellé."
                        : "Aucune note pour l'instant.\nTouche + pour écrire la première.";
        }
    }

    int noteFill(Note n) {
        if (n.color > 0 && n.color < NOTE_COLORS.length) return NOTE_COLORS[n.color][dark ? 1 : 0];
        return surface;
    }

    View noteCard(Note n) {
        boolean selected = selection.contains(n.id);
        LinearLayout card = column(14);
        card.setBackground(rounded(noteFill(n), 20, selected ? accent : border, selected ? 2 : 1));
        card.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);

        LinearLayout head = row();
        if (!n.title.trim().isEmpty()) {
            TextView t = text(n.title.trim(), 16.5f, ink, true);
            t.setMaxLines(2);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            head.addView(t);
        } else {
            View sp = new View(this);
            sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
            head.addView(sp);
        }
        if (selected) head.addView(text("✓", 17, accent, true));
        else if (n.pinned) head.addView(text("📌", 13, muted, false));
        if (head.getChildCount() > 1 || !n.title.trim().isEmpty()) {
            card.addView(head);
            card.addView(spacer(5));
        }
        addBodyPreview(card, n);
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

    /** Aperçu rendu (gras/italique/titres/cases), cases cliquables directement. */
    void addBodyPreview(LinearLayout card, Note n) {
        if (n.body.trim().isEmpty()) {
            if (n.title.trim().isEmpty()) card.addView(text("Note vide", 14.5f, muted, false));
            return;
        }
        String[] lines = n.body.split("\n", -1);
        int offset = 0, shownLines = 0;
        StringBuilder block = new StringBuilder();
        int blockStart = 0;
        for (int i = 0; i < lines.length && shownLines < 9; i++) {
            String line = lines[i];
            int lineStart = offset; offset += line.length() + 1;
            boolean check = line.startsWith(Core.CHECK_OFF) || line.startsWith(Core.CHECK_ON);
            if (check) {
                flushBlock(card, n, block, blockStart);
                block.setLength(0);
                final int lineIndex = i;
                boolean done = line.startsWith(Core.CHECK_ON);
                LinearLayout r = row();
                r.setGravity(Gravity.TOP);
                TextView boxGlyph = text(done ? "☑" : "☐", 17, done ? accent : muted, false);
                boxGlyph.setPadding(0, 0, dp(7), 0);
                r.addView(boxGlyph);
                TextView content = new TextView(this);
                content.setText(styledRange(n, lineStart + 2, lineStart + line.length(), done));
                content.setTextSize(14.5f); content.setTextColor(done ? muted : ink);
                content.setMaxLines(2);
                content.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                r.addView(content);
                r.setPadding(0, dp(2), 0, dp(2));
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
                card.addView(r);
                shownLines++;
            } else {
                if (block.length() == 0) blockStart = lineStart;
                if (block.length() > 0) block.append('\n');
                block.append(line);
                shownLines++;
            }
        }
        flushBlock(card, n, block, blockStart);
        if (lines.length > 9) card.addView(text("…", 14.5f, muted, false));
    }

    void flushBlock(LinearLayout card, Note n, StringBuilder block, int blockStart) {
        if (block.length() == 0 || block.toString().trim().isEmpty()) return;
        TextView t = new TextView(this);
        t.setText(styledRange(n, blockStart, blockStart + block.length(), false));
        t.setTextSize(14.5f); t.setTextColor(ink);
        t.setLineSpacing(0, 1.12f);
        card.addView(t);
    }

    /** Applique les spans persistés sur une plage du corps. */
    CharSequence styledRange(Note n, int from, int to, boolean strike) {
        from = clamp(from, 0, n.body.length());
        to = clamp(to, from, n.body.length());
        SpannableString ss = new SpannableString(n.body.substring(from, to));
        for (Span s : n.spans) {
            int a = Math.max(s.start, from), b = Math.min(s.end, to);
            if (a >= b) continue;
            Object span;
            if (s.type.equals("B")) span = new StyleSpan(Typeface.BOLD);
            else if (s.type.equals("I")) span = new StyleSpan(Typeface.ITALIC);
            else span = new RelativeSizeSpan(1.3f);
            ss.setSpan(span, a - from, b - from, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (s.type.equals("H"))
                ss.setSpan(new StyleSpan(Typeface.BOLD), a - from, b - from, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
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
            bar.addView(selAction("📌", () -> bulkTogglePin()));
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
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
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
        dialogOption(box, dlg, "Archive", () -> { filterView = Core.View.ARCHIVE; filterLabelId = null; showHome(false); });
        dialogOption(box, dlg, "Corbeille", () -> { filterView = Core.View.TRASH; filterLabelId = null; showHome(false); });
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

    static final class HeadingSpan extends RelativeSizeSpan {
        HeadingSpan() { super(1.35f); }
    }

    void newNote() {
        Note n = new Note();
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
        pendingStyles.clear();
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(noteFill(n));
        LinearLayout page = column(0);
        page.setPadding(dp(16), dp(12), dp(16), dp(10));

        LinearLayout head = row();
        TextView back = iconBtn("←", "Retour");
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        back.setOnClickListener(v -> closeEditor());
        head.addView(back);
        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
        head.addView(sp);
        TextView pin = iconBtn(n.pinned ? "📌" : "📍", n.pinned ? "Désépingler" : "Épingler");
        pin.setOnClickListener(v -> {
            n.pinned = !n.pinned; saveData();
            pin.setText(n.pinned ? "📌" : "📍");
            pin.setContentDescription(n.pinned ? "Désépingler" : "Épingler");
        });
        head.addView(pin);
        TextView color = iconBtn("🎨", "Couleur");
        color.setOnClickListener(v -> colorDialog(n.color, idx -> {
            saveEditor(false); n.color = idx; saveData(); openEditor(id, editingIsNew);
        }));
        head.addView(color);
        TextView labels = iconBtn("🏷", "Libellés");
        labels.setOnClickListener(v -> labelPicker(n));
        head.addView(labels);
        TextView menu = iconBtn("⋮", "Plus d'actions");
        menu.setOnClickListener(v -> editorMenu(n));
        head.addView(menu);
        page.addView(head);
        page.addView(spacer(10));

        titleEdit = new EditText(this);
        titleEdit.setHint("Titre");
        titleEdit.setText(n.title);
        titleEdit.setTextSize(23);
        titleEdit.setTypeface(Typeface.DEFAULT_BOLD);
        titleEdit.setTextColor(ink); titleEdit.setHintTextColor(muted);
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
        bodyEdit.setTextColor(ink); bodyEdit.setHintTextColor(muted);
        bodyEdit.setTextSize(16.5f);
        bodyEdit.setLineSpacing(0, 1.18f);
        bodyEdit.setBackground(null);
        bodyEdit.setGravity(Gravity.TOP);
        bodyEdit.setMinHeight(dp(320));
        Editable ed = Editable.Factory.getInstance().newEditable(n.body);
        applySpans(ed, n.spans);
        bodyEdit.setText(ed);
        bodyEdit.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_UP && ev.getX() < dp(38)) {
                int offset = bodyEdit.getOffsetForPosition(ev.getX(), ev.getY());
                Editable e = bodyEdit.getText();
                int lineStart = e.toString().lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
                if (lineStart + 1 < e.length()) {
                    char c = e.charAt(lineStart);
                    if (c == '☐' || c == '☑') {
                        applyingSpan = true;
                        e.replace(lineStart, lineStart + 1, c == '☐' ? "☑" : "☐");
                        applyingSpan = false;
                        scheduleAutosave();
                        return true;
                    }
                }
            }
            return false;
        });
        scroll.addView(bodyEdit);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        page.addView(scroll);

        savedLabel = text(savedText(n), 12, muted, false);
        page.addView(savedLabel);
        page.addView(spacer(6));
        page.addView(toolbar(n));
        frame.addView(page);
        setScreen(frame, true);
        root.setBackgroundColor(noteFill(n));

        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (s == bodyEdit.getText() && c > 0 && !pendingStyles.isEmpty() && !applyingSpan) {
                    Editable e = bodyEdit.getText();
                    applyingSpan = true;
                    for (String type : pendingStyles)
                        e.setSpan(makeSpan(type), a, a + c, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    applyingSpan = false;
                }
            }
            public void afterTextChanged(Editable s) { scheduleAutosave(); }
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

    Object makeSpan(String type) {
        if (type.equals("B")) return new StyleSpan(Typeface.BOLD);
        if (type.equals("I")) return new StyleSpan(Typeface.ITALIC);
        return new HeadingSpan();
    }
    void applySpans(Editable ed, List<Span> spans) {
        for (Span s : spans) {
            int a = clamp(s.start, 0, ed.length()), b = clamp(s.end, a, ed.length());
            if (a >= b) continue;
            ed.setSpan(makeSpan(s.type), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (s.type.equals("H"))
                ed.setSpan(new StyleSpan(Typeface.BOLD), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    List<Span> extractSpans(Editable ed) {
        List<Span> out = new ArrayList<>();
        List<int[]> headingRanges = new ArrayList<>();
        for (HeadingSpan h : ed.getSpans(0, ed.length(), HeadingSpan.class)) {
            int a = ed.getSpanStart(h), b = ed.getSpanEnd(h);
            if (a >= 0 && b > a) { out.add(new Span(a, b, "H")); headingRanges.add(new int[]{a, b}); }
        }
        for (StyleSpan st : ed.getSpans(0, ed.length(), StyleSpan.class)) {
            int a = ed.getSpanStart(st), b = ed.getSpanEnd(st);
            if (a < 0 || b <= a) continue;
            String type = st.getStyle() == Typeface.BOLD ? "B"
                    : st.getStyle() == Typeface.ITALIC ? "I" : null;
            if (type == null) continue;
            // le gras décoratif d'un titre n'est pas un gras utilisateur
            boolean decorative = false;
            if (type.equals("B"))
                for (int[] r : headingRanges) if (r[0] == a && r[1] == b) decorative = true;
            if (!decorative) out.add(new Span(a, b, type));
        }
        return out;
    }

    LinearLayout toolbar(Note n) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        toolButtons.clear();
        LinearLayout bar = row();
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackground(rounded(surface, 999, border, 1));
        bar.addView(toolBtn("B", "Gras", "B", true, false));
        bar.addView(toolBtn("I", "Italique", "I", false, true));
        bar.addView(toolBtn("Titre", "Titre de section", "H", false, false));
        TextView bullet = toolBtn("• Liste", "Liste à puces", null, false, false);
        bullet.setOnClickListener(v -> toggleLinePrefix(Core.BULLET));
        bar.addView(bullet);
        TextView check = toolBtn("☐ Liste", "Liste à cocher", null, false, false);
        check.setOnClickListener(v -> toggleLinePrefix(Core.CHECK_OFF));
        bar.addView(check);
        hsv.addView(bar);
        LinearLayout wrap = column(0);
        wrap.addView(hsv);
        return wrap;
    }
    final Map<String, TextView> toolButtons = new LinkedHashMap<>();
    TextView toolBtn(String label, String desc, String styleType, boolean bold, boolean italic) {
        TextView t = text(label, 15, ink, bold);
        if (italic) t.setTypeface(Typeface.defaultFromStyle(Typeface.ITALIC));
        t.setContentDescription(desc);
        t.setPadding(dp(15), dp(9), dp(15), dp(9));
        t.setBackground(rounded(surface2, 999, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(7);
        t.setLayoutParams(lp);
        if (styleType != null) {
            toolButtons.put(styleType, t);
            t.setOnClickListener(v -> toggleStyle(styleType));
        }
        return t;
    }
    void updateToolbarState() {
        if (bodyEdit == null || !"editor".equals(screen)) return;
        int a = bodyEdit.getSelectionStart(), b = bodyEdit.getSelectionEnd();
        for (Map.Entry<String, TextView> e : toolButtons.entrySet()) {
            boolean active = pendingStyles.contains(e.getKey())
                    || (a >= 0 && hasStyle(bodyEdit.getText(), Math.min(a, Math.max(a, b - 1)), e.getKey()));
            e.getValue().setBackground(rounded(active ? accent : surface2, 999, 0, 0));
            e.getValue().setTextColor(active ? Color.WHITE : ink);
        }
    }
    boolean hasStyle(Editable ed, int pos, String type) {
        if (type.equals("H")) {
            for (HeadingSpan h : ed.getSpans(0, ed.length(), HeadingSpan.class))
                if (ed.getSpanStart(h) <= pos && pos < ed.getSpanEnd(h)) return true;
            return false;
        }
        int style = type.equals("B") ? Typeface.BOLD : Typeface.ITALIC;
        for (StyleSpan st : ed.getSpans(0, ed.length(), StyleSpan.class))
            if (st.getStyle() == style && ed.getSpanStart(st) <= pos && pos < ed.getSpanEnd(st))
                return true;
        return false;
    }

    void toggleStyle(String type) {
        Editable ed = bodyEdit.getText();
        int a = bodyEdit.getSelectionStart(), b = bodyEdit.getSelectionEnd();
        if (a < 0) return;
        if (type.equals("H")) { toggleHeading(); return; }
        if (a == b) {
            if (pendingStyles.contains(type)) pendingStyles.remove(type);
            else pendingStyles.add(type);
            updateToolbarState();
            bodyEdit.requestFocus();
            return;
        }
        int start = Math.min(a, b), end = Math.max(a, b);
        int style = type.equals("B") ? Typeface.BOLD : Typeface.ITALIC;
        boolean allStyled = true;
        for (int i = start; i < end; i++) if (!hasStyle(ed, i, type)) { allStyled = false; break; }
        applyingSpan = true;
        if (allStyled) {
            // retirer le style sur la plage en découpant les spans concernés
            for (StyleSpan st : ed.getSpans(0, ed.length(), StyleSpan.class)) {
                if (st.getStyle() != style) continue;
                int sa = ed.getSpanStart(st), sb = ed.getSpanEnd(st);
                if (sb <= start || sa >= end) continue;
                ed.removeSpan(st);
                if (sa < start) ed.setSpan(new StyleSpan(style), sa, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (sb > end) ed.setSpan(new StyleSpan(style), end, sb, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        } else {
            ed.setSpan(new StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        applyingSpan = false;
        scheduleAutosave();
        updateToolbarState();
    }

    void toggleHeading() {
        Editable ed = bodyEdit.getText();
        String s = ed.toString();
        int pos = Math.max(0, bodyEdit.getSelectionStart());
        int lineStart = s.lastIndexOf('\n', Math.max(0, pos - 1)) + 1;
        int lineEnd = s.indexOf('\n', pos);
        if (lineEnd < 0) lineEnd = s.length();
        if (lineStart >= lineEnd) { showMessage("Écris d'abord la ligne à transformer en titre."); return; }
        boolean isHeading = false;
        applyingSpan = true;
        for (HeadingSpan h : ed.getSpans(0, ed.length(), HeadingSpan.class)) {
            if (ed.getSpanStart(h) <= lineStart && ed.getSpanEnd(h) >= lineEnd) {
                ed.removeSpan(h); isHeading = true;
                for (StyleSpan st : ed.getSpans(0, ed.length(), StyleSpan.class))
                    if (st.getStyle() == Typeface.BOLD
                            && ed.getSpanStart(st) == lineStart && ed.getSpanEnd(st) == lineEnd)
                        ed.removeSpan(st);
            }
        }
        if (!isHeading) {
            ed.setSpan(new HeadingSpan(), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ed.setSpan(new StyleSpan(Typeface.BOLD), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        applyingSpan = false;
        scheduleAutosave();
        updateToolbarState();
    }

    void toggleLinePrefix(String prefix) {
        Editable ed = bodyEdit.getText();
        String s = ed.toString();
        int pos = Math.max(0, bodyEdit.getSelectionStart());
        int lineStart = s.lastIndexOf('\n', Math.max(0, pos - 1)) + 1;
        applyingSpan = true;
        if (s.startsWith(prefix, lineStart)
                || (prefix.equals(Core.CHECK_OFF) && s.startsWith(Core.CHECK_ON, lineStart))) {
            ed.delete(lineStart, lineStart + 2);
        } else if (s.startsWith(Core.CHECK_OFF, lineStart) || s.startsWith(Core.CHECK_ON, lineStart)
                || s.startsWith(Core.BULLET, lineStart)) {
            ed.replace(lineStart, lineStart + 2, prefix);
        } else {
            ed.insert(lineStart, prefix);
        }
        applyingSpan = false;
        bodyEdit.requestFocus();
        scheduleAutosave();
    }

    void scheduleAutosave() {
        if (autosave != null) handler.removeCallbacks(autosave);
        autosave = () -> saveEditor(true);
        handler.postDelayed(autosave, 450);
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
        if (changed) n.modifiedAt = System.currentTimeMillis();
        saveData();
        if (updateLabel && savedLabel != null) savedLabel.setText(savedText(n));
    }

    String spansKey(List<Span> spans) {
        StringBuilder sb = new StringBuilder();
        for (Span s : spans) sb.append(s.start).append('-').append(s.end).append(s.type).append(';');
        return sb.toString();
    }

    void closeEditor() {
        if (autosave != null) handler.removeCallbacks(autosave);
        saveEditor(false);
        Note n = editingId == null ? null : data.byId(editingId);
        if (n != null && editingIsNew && n.isEmpty()) {
            data.notes.remove(n);
            saveData();
        }
        editingId = null;
        showHome(true);
    }

    void editorMenu(Note n) {
        Dialog dlg = makeDialog(null);
        LinearLayout box = dialogBox(dlg);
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
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        Note n = new Note();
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
        TextView back = iconBtn("←", "Retour");
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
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
        TextView back = iconBtn("←", "Retour");
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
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
                + data.labels.size() + " libellé(s)\nNotes stockées uniquement sur cet appareil. "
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
                String content = new String(readAll(getContentResolver().openInputStream(uri)),
                        StandardCharsets.UTF_8);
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
}
