package fr.dartist.nota;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cœur logique de Nota, sans dépendance Android (testable en JVM). */
public final class Core {
    private Core() {}

    public static final String CHECK_OFF = "☐ ";
    public static final String CHECK_ON = "☑ ";
    public static final String BULLET = "• ";
    public static final int COLOR_COUNT = 16;
    public static final int GRADIENT_COUNT = 7; // 0 = aucun + 6 dégradés
    public static final int PATTERN_COUNT = 4;  // 0 aucun, 1 points, 2 grille, 3 lignes
    public static final int FONT_COUNT = 5;     // 0 sans, 1 serif, 2 mono, 3 cursive, 4 condensée
    /** Types de spans acceptés. B/I/H sont les types historiques (0.1/0.2). */
    public static final java.util.Set<String> SPAN_TYPES = new HashSet<>(java.util.Arrays.asList(
            "B", "I", "H", "H1", "H2", "H3", "U", "S", "CODE", "Q",
            "HL", "FG", "SZ", "AL"));

    public static String newId() { return UUID.randomUUID().toString(); }

    // ---------------------------------------------------------------- modèle

    public static final class Span {
        public int start, end;
        public String type; // B, I, H, H1..H3, U, S, CODE, Q, HL, FG, SZ, AL
        /** HL/FG : couleur ARGB ; SZ : taille en % (75, 100, 125, 150) ; AL : 0 gauche, 1 centre, 2 droite. */
        public int value;
        public Span(int s, int e, String t) { start = s; end = e; type = t; }
        public Span(int s, int e, String t, int v) { start = s; end = e; type = t; value = v; }
        public Span copy() { return new Span(start, end, type, value); }
    }

    public static final class Note {
        public String id = newId();
        public String title = "";
        public String body = "";
        public List<Span> spans = new ArrayList<>();
        public boolean pinned, archived;
        public long createdAt, modifiedAt, trashedAt; // trashedAt=0 : pas en corbeille
        public int color; // 0 = aucune, sinon index dans la palette de fonds
        public int bgGradient; // 0 = aucun
        public int bgPattern;  // 0 aucun, 1 points, 2 grille, 3 lignes
        public int bgCustom;   // couleur ARGB personnalisée, 0 = aucune (prioritaire)
        public int font;       // 0 sans, 1 serif, 2 mono, 3 cursive, 4 condensée
        public int lineSpacing = 118; // interligne en %
        public List<String> labelIds = new ArrayList<>();
        public String dailyDate = ""; // yyyy-MM-dd si note du jour, sinon vide
        transient String searchCache; transient int searchCacheKey;

        public Note copy() {
            Note n = new Note();
            n.id = id; n.title = title; n.body = body;
            for (Span s : spans) n.spans.add(s.copy());
            n.pinned = pinned; n.archived = archived;
            n.createdAt = createdAt; n.modifiedAt = modifiedAt; n.trashedAt = trashedAt;
            n.color = color; n.bgGradient = bgGradient; n.bgPattern = bgPattern;
            n.bgCustom = bgCustom; n.font = font; n.lineSpacing = lineSpacing;
            n.labelIds = new ArrayList<>(labelIds); n.dailyDate = dailyDate;
            return n;
        }
        public boolean isEmpty() { return title.trim().isEmpty() && body.trim().isEmpty(); }
        public boolean hasChecklist() {
            for (String line : body.split("\n", -1)) {
                ListLine ll = parseListLine(line);
                if (ll != null && ll.kind == ListLine.CHECK) return true;
            }
            return false;
        }
        /** Un fond personnalisé (couleur, dégradé, motif, couleur libre) compte comme contenu. */
        public boolean hasCustomLook() {
            return color != 0 || bgGradient != 0 || bgPattern != 0 || bgCustom != 0 || font != 0;
        }
    }

    public static final class Label {
        public String id = newId();
        public String name = "";
        public int color;
        public Label copy() { Label l = new Label(); l.id = id; l.name = name; l.color = color; return l; }
    }

    public enum View { HOME, PINNED, LISTS, ARCHIVE, TRASH }
    public enum Sort { MODIFIED, CREATED, TITLE }

    public static final class Data {
        public List<Note> notes = new ArrayList<>();
        public List<Label> labels = new ArrayList<>();

        public Note byId(String id) {
            for (Note n : notes) if (n.id.equals(id)) return n;
            return null;
        }
        public Label labelById(String id) {
            for (Label l : labels) if (l.id.equals(id)) return l;
            return null;
        }
        public int labelCount(String labelId) {
            int c = 0;
            for (Note n : notes) if (n.trashedAt == 0 && n.labelIds.contains(labelId)) c++;
            return c;
        }
        /** Supprime un libellé et le retire des notes (les notes restent). */
        public void deleteLabel(String labelId) {
            labels.removeIf(l -> l.id.equals(labelId));
            for (Note n : notes) n.labelIds.remove(labelId);
        }
        /** Purge définitive des notes en corbeille depuis plus de {@code days} jours. days<=0 : jamais. */
        public int purgeTrash(long now, int days) {
            if (days <= 0) return 0;
            long limit = now - days * 86400000L;
            int before = notes.size();
            notes.removeIf(n -> n.trashedAt > 0 && n.trashedAt < limit);
            return before - notes.size();
        }
    }

    // ------------------------------------------------------------ recherche

    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return n;
    }

    static String haystack(Note n) {
        int key = (n.title + "\n" + n.body).hashCode();
        if (n.searchCache == null || n.searchCacheKey != key) {
            n.searchCache = normalize(n.title + "\n" + n.body);
            n.searchCacheKey = key;
        }
        return n.searchCache;
    }

    public static boolean matches(Note n, String query) {
        String q = normalize(query == null ? "" : query.trim());
        if (q.isEmpty()) return true;
        String hay = haystack(n);
        for (String word : q.split("\\s+")) if (!hay.contains(word)) return false;
        return true;
    }

    /** Recherche avancée : tag:x, libellé:x, titre:x, épinglée, liste, archive, corbeille, mots libres (ET). */
    public static boolean matchesQuery(Data d, Note n, String query) {
        if (query == null || query.trim().isEmpty()) return true;
        for (String raw : splitQuery(query.trim())) {
            String tok = normalize(raw);
            if (tok.startsWith("tag:") || tok.startsWith("#")) {
                String want = tok.startsWith("tag:") ? tok.substring(4) : tok.substring(1);
                boolean ok = false;
                for (String t : extractTags(n.body)) if (normalize(t).equals(want)) ok = true;
                if (!ok) return false;
            } else if (tok.startsWith("libelle:") || tok.startsWith("label:")) {
                String want = tok.substring(tok.indexOf(':') + 1);
                boolean ok = false;
                if (d != null) for (String lid : n.labelIds) {
                    Label l = d.labelById(lid);
                    if (l != null && normalize(l.name).contains(want)) ok = true;
                }
                if (!ok) return false;
            } else if (tok.startsWith("titre:")) {
                if (!normalize(n.title).contains(tok.substring(6))) return false;
            } else if (tok.equals("epinglee") || tok.equals("epingle") || tok.equals("pinned")) {
                if (!n.pinned) return false;
            } else if (tok.equals("liste") || tok.equals("listes")) {
                if (!n.hasChecklist()) return false;
            } else if (tok.equals("archive") || tok.equals("archivee")) {
                if (!n.archived) return false;
            } else if (tok.equals("corbeille")) {
                if (n.trashedAt == 0) return false;
            } else if (tok.equals("jour") || tok.equals("journal")) {
                if (n.dailyDate == null || n.dailyDate.isEmpty()) return false;
            } else {
                if (!haystack(n).contains(tok)) return false;
            }
        }
        return true;
    }

    static List<String> splitQuery(String q) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder(); boolean quoted = false;
        for (int i = 0; i < q.length(); i++) {
            char c = q.charAt(i);
            if (c == '"') { quoted = !quoted; continue; }
            if (Character.isWhitespace(c) && !quoted) {
                if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); }
            } else cur.append(c);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    /** Extrait autour du premier mot libre trouvé, pour l'affichage des résultats. */
    public static String excerpt(Note n, String query, int radius) {
        String body = n.body == null ? "" : n.body.replace('\n', ' ');
        if (query == null || query.trim().isEmpty()) return body.length() > radius * 2 ? body.substring(0, radius * 2) + "…" : body;
        String hay = normalize(body);
        for (String raw : splitQuery(query.trim())) {
            String tok = normalize(raw);
            if (tok.contains(":") || tok.startsWith("#")) continue;
            int at = hay.indexOf(tok);
            if (at < 0) continue;
            int a = Math.max(0, at - radius), b = Math.min(body.length(), at + tok.length() + radius);
            return (a > 0 ? "…" : "") + body.substring(a, b).trim() + (b < body.length() ? "…" : "");
        }
        return body.length() > radius * 2 ? body.substring(0, radius * 2) + "…" : body;
    }

    public static List<Note> filter(Data d, View view, String labelId, String query, Sort sort) {
        List<Note> out = new ArrayList<>();
        for (Note n : d.notes) {
            boolean ok;
            switch (view) {
                case TRASH: ok = n.trashedAt > 0; break;
                case ARCHIVE: ok = n.trashedAt == 0 && n.archived; break;
                case PINNED: ok = n.trashedAt == 0 && !n.archived && n.pinned; break;
                case LISTS: ok = n.trashedAt == 0 && !n.archived && n.hasChecklist(); break;
                default: ok = n.trashedAt == 0 && !n.archived; break;
            }
            if (ok && labelId != null && !n.labelIds.contains(labelId)) ok = false;
            if (ok && matchesQuery(d, n, query)) out.add(n);
        }
        sortNotes(out, sort, view == View.HOME && labelId == null);
        return out;
    }

    public static void sortNotes(List<Note> list, Sort sort, boolean pinnedFirst) {
        Comparator<Note> c;
        switch (sort) {
            case CREATED: c = Comparator.comparingLong((Note n) -> n.createdAt).reversed(); break;
            case TITLE: c = Comparator.comparing((Note n) -> normalize(
                    n.title.trim().isEmpty() ? firstLine(n.body) : n.title)); break;
            default: c = Comparator.comparingLong((Note n) -> n.modifiedAt).reversed(); break;
        }
        if (pinnedFirst)
            c = Comparator.comparing((Note n) -> !n.pinned).thenComparing(c);
        Collections.sort(list, c);
    }

    public static String firstLine(String body) {
        if (body == null) return "";
        for (String line : body.split("\n", -1)) {
            String t = stripPrefix(line).trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    public static String stripPrefix(String line) {
        ListLine ll = parseListLine(line);
        return ll == null ? line : line.substring(ll.contentStart);
    }

    // ------------------------------------------------------------ listes
    // Une ligne de liste = indentation (2 espaces par niveau) + marqueur :
    // « ☐ »/« ☑ » case, « • » puce, « 3. » numérotée. Le marqueur fait
    // partie du texte (compatible avec les notes 0.1/0.2 et le Markdown).

    public static final class ListLine {
        public static final int CHECK = 1, BULLET_K = 2, NUMBER = 3;
        public int indent;       // niveau (0, 1, 2…)
        public int kind;
        public boolean checked;  // cases uniquement
        public int number;       // listes numérotées uniquement
        public int markerStart;  // début du marqueur dans la ligne
        public int contentStart; // début du contenu dans la ligne
        public String marker() {
            switch (kind) {
                case CHECK: return checked ? CHECK_ON : CHECK_OFF;
                case NUMBER: return number + ". ";
                default: return BULLET;
            }
        }
        public String indentText() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < indent; i++) sb.append("  ");
            return sb.toString();
        }
    }

    /** Analyse une ligne ; null si ce n'est pas une ligne de liste. */
    public static ListLine parseListLine(String line) {
        if (line == null) return null;
        int i = 0;
        while (i < line.length() && line.charAt(i) == ' ') i++;
        if (i % 2 != 0) return null; // indentation par paires d'espaces
        String rest = line.substring(i);
        ListLine ll = new ListLine();
        ll.indent = i / 2;
        ll.markerStart = i;
        if (rest.startsWith(CHECK_OFF)) { ll.kind = ListLine.CHECK; ll.checked = false; ll.contentStart = i + 2; }
        else if (rest.startsWith(CHECK_ON)) { ll.kind = ListLine.CHECK; ll.checked = true; ll.contentStart = i + 2; }
        else if (rest.startsWith(BULLET)) { ll.kind = ListLine.BULLET_K; ll.contentStart = i + 2; }
        else {
            int j = 0;
            while (j < rest.length() && Character.isDigit(rest.charAt(j))) j++;
            if (j == 0 || j > 4 || j + 1 >= rest.length()
                    || rest.charAt(j) != '.' || rest.charAt(j + 1) != ' ') return null;
            ll.kind = ListLine.NUMBER;
            ll.number = Integer.parseInt(rest.substring(0, j));
            ll.contentStart = i + j + 2;
        }
        return ll;
    }

    /** Résultat d'une édition de texte pure (retour à la ligne, raccourci…). */
    public static final class EditResult {
        public String text; public int cursor;
        /** Niveau de titre à appliquer à la frappe suivante (raccourci #), sinon null. */
        public String pendingHeading;
        EditResult(String t, int c) { text = t; cursor = c; }
    }

    /**
     * Retour à la ligne dans l'éditeur, comportement des applis de notes :
     * - ligne de liste non vide : nouvelle ligne avec le marqueur suivant
     *   (case vide, puce, numéro + 1), même indentation, curseur après ;
     * - ligne de liste vide : on sort de la liste (marqueur retiré, pas de
     *   nouvelle ligne) ; si indentée, on désindente d'abord d'un niveau ;
     * - sinon : null (retour à la ligne normal).
     * Le curseur peut être au milieu du contenu : la ligne est coupée là.
     */
    public static EditResult enterKey(String body, int cursor) {
        if (body == null || cursor < 0 || cursor > body.length()) return null;
        int lineStart = body.lastIndexOf('\n', Math.max(0, cursor - 1)) + 1;
        int lineEnd = body.indexOf('\n', cursor);
        if (lineEnd < 0) lineEnd = body.length();
        String line = body.substring(lineStart, lineEnd);
        ListLine ll = parseListLine(line);
        if (ll == null) return null;
        String content = line.substring(ll.contentStart);
        int rel = cursor - lineStart;
        if (content.trim().isEmpty()) {
            // sortie de liste : désindenter d'abord, sinon retirer le marqueur
            if (ll.indent > 0) {
                String newLine = line.substring(2);
                String text = body.substring(0, lineStart) + newLine + body.substring(lineEnd);
                return new EditResult(text, lineStart + Math.max(0, rel - 2));
            }
            String text = body.substring(0, lineStart) + body.substring(lineEnd);
            return new EditResult(text, lineStart);
        }
        if (rel < ll.contentStart) return null; // curseur dans le marqueur : normal
        ListLine next = new ListLine();
        next.indent = ll.indent; next.kind = ll.kind;
        next.checked = false;
        next.number = ll.number + 1;
        String insert = "\n" + next.indentText() + next.marker();
        String text = body.substring(0, cursor) + insert + body.substring(cursor);
        return new EditResult(text, cursor + insert.length());
    }

    /**
     * Raccourcis de frappe façon Markdown, déclenchés par l'espace qui vient
     * d'être tapée (curseur juste après) en début de ligne :
     * « - »/« * » → puce, « [] »/« [ ] » → case, « 1. » → numérotée (déjà
     * textuel, rien à faire), « # »/« ## »/« ### » → titre (pendingHeading),
     * « > » → citation signalée par pendingHeading="Q".
     * Renvoie null si aucun raccourci ne s'applique.
     */
    public static EditResult markdownShortcut(String body, int cursor) {
        if (body == null || cursor < 2 || cursor > body.length()) return null;
        if (body.charAt(cursor - 1) != ' ') return null;
        int lineStart = body.lastIndexOf('\n', Math.max(0, cursor - 1)) + 1;
        String before = body.substring(lineStart, cursor - 1); // sans l'espace tapée
        int i = 0;
        while (i < before.length() && before.charAt(i) == ' ') i++;
        if (i % 2 != 0) return null;
        String indent = before.substring(0, i);
        String token = before.substring(i);
        String replacement = null;
        String pending = null;
        switch (token) {
            case "-": case "*": replacement = indent + BULLET; break;
            case "[]": case "[ ]": replacement = indent + CHECK_OFF; break;
            case "#": replacement = indent; pending = "H1"; break;
            case "##": replacement = indent; pending = "H2"; break;
            case "###": replacement = indent; pending = "H3"; break;
            case ">": replacement = indent; pending = "Q"; break;
            default: return null;
        }
        String text = body.substring(0, lineStart) + replacement + body.substring(cursor);
        EditResult r = new EditResult(text, lineStart + replacement.length());
        r.pendingHeading = pending;
        return r;
    }

    /** Indente (+1) ou désindente (-1) la ligne du curseur (liste ou non). */
    public static EditResult indentLine(String body, int cursor, int delta) {
        if (body == null || cursor < 0 || cursor > body.length() || delta == 0) return null;
        int lineStart = body.lastIndexOf('\n', Math.max(0, cursor - 1)) + 1;
        int lineEnd = body.indexOf('\n', cursor);
        if (lineEnd < 0) lineEnd = body.length();
        String line = body.substring(lineStart, lineEnd);
        if (delta > 0) {
            ListLine ll = parseListLine(line);
            if (ll != null && ll.indent >= 5) return null; // profondeur raisonnable
            return new EditResult(body.substring(0, lineStart) + "  " + body.substring(lineStart),
                    cursor + 2);
        }
        if (!line.startsWith("  ")) return null;
        return new EditResult(body.substring(0, lineStart) + body.substring(lineStart + 2),
                Math.max(lineStart, cursor - 2));
    }

    /** Renumérote les listes numérotées contiguës (même indentation) à partir du premier numéro. */
    public static String renumber(String body) {
        if (body == null) return "";
        String[] lines = body.split("\n", -1);
        Map<Integer, Integer> next = new HashMap<>();
        for (int i = 0; i < lines.length; i++) {
            ListLine ll = parseListLine(lines[i]);
            if (ll == null) { next.clear(); continue; }
            if (ll.kind != ListLine.NUMBER) {
                // une autre liste au même niveau ou moins profond casse la suite
                next.keySet().removeIf(k -> k >= ll.indent);
                continue;
            }
            Integer expected = next.get(ll.indent);
            int num = expected == null ? ll.number : expected;
            if (num != ll.number) {
                lines[i] = ll.indentText() + num + ". " + lines[i].substring(ll.contentStart);
            }
            next.put(ll.indent, num + 1);
            next.keySet().removeIf(k -> k > ll.indent);
        }
        return join(lines);
    }

    /** Bascule la case d'une ligne (index de ligne, indentation acceptée). */
    public static boolean toggleChecklistLine(Note n, int lineIndex) {
        String[] lines = n.body.split("\n", -1);
        if (lineIndex < 0 || lineIndex >= lines.length) return false;
        ListLine ll = parseListLine(lines[lineIndex]);
        if (ll == null || ll.kind != ListLine.CHECK) return false;
        String l = lines[lineIndex];
        lines[lineIndex] = l.substring(0, ll.markerStart)
                + (ll.checked ? CHECK_OFF : CHECK_ON) + l.substring(ll.contentStart);
        n.body = join(lines);
        return true;
    }

    /** Coche ou décoche toutes les cases ; renvoie le nombre de lignes changées. */
    public static int setAllChecked(Note n, boolean checked) {
        String[] lines = n.body.split("\n", -1);
        int changed = 0;
        for (int i = 0; i < lines.length; i++) {
            ListLine ll = parseListLine(lines[i]);
            if (ll != null && ll.kind == ListLine.CHECK && ll.checked != checked) {
                lines[i] = lines[i].substring(0, ll.markerStart)
                        + (checked ? CHECK_ON : CHECK_OFF) + lines[i].substring(ll.contentStart);
                changed++;
            }
        }
        if (changed > 0) n.body = join(lines);
        return changed;
    }

    static String join(String[] parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) { if (i > 0) sb.append('\n'); sb.append(parts[i]); }
        return sb.toString();
    }

    // ------------------------------------------------------------------ JSON

    public static String esc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String toJson(Data d) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"format\":\"nota\",\"version\":1,\"labels\":[");
        for (int i = 0; i < d.labels.size(); i++) {
            Label l = d.labels.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":\"").append(esc(l.id)).append("\",\"name\":\"")
              .append(esc(l.name)).append("\",\"color\":").append(l.color).append('}');
        }
        sb.append("],\"notes\":[");
        for (int i = 0; i < d.notes.size(); i++) {
            Note n = d.notes.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":\"").append(esc(n.id))
              .append("\",\"title\":\"").append(esc(n.title))
              .append("\",\"body\":\"").append(esc(n.body))
              .append("\",\"pinned\":").append(n.pinned)
              .append(",\"archived\":").append(n.archived)
              .append(",\"createdAt\":").append(n.createdAt)
              .append(",\"modifiedAt\":").append(n.modifiedAt)
              .append(",\"trashedAt\":").append(n.trashedAt)
              .append(",\"color\":").append(n.color)
              .append(",\"bgGradient\":").append(n.bgGradient)
              .append(",\"bgPattern\":").append(n.bgPattern)
              .append(",\"bgCustom\":").append(n.bgCustom)
              .append(",\"font\":").append(n.font)
              .append(",\"lineSpacing\":").append(n.lineSpacing)
              .append(",\"dailyDate\":\"").append(esc(n.dailyDate == null ? "" : n.dailyDate)).append("\"")
              .append(",\"labelIds\":[");
            for (int j = 0; j < n.labelIds.size(); j++) {
                if (j > 0) sb.append(',');
                sb.append('"').append(esc(n.labelIds.get(j))).append('"');
            }
            sb.append("],\"spans\":[");
            for (int j = 0; j < n.spans.size(); j++) {
                Span s = n.spans.get(j);
                if (j > 0) sb.append(',');
                sb.append("{\"s\":").append(s.start).append(",\"e\":").append(s.end)
                  .append(",\"t\":\"").append(esc(s.type)).append('"');
                if (s.value != 0) sb.append(",\"v\":").append(s.value);
                sb.append('}');
            }
            sb.append("]}");
        }
        sb.append("]}");
        return sb.toString();
    }

    /** Parse et valide un export Nota. Lève IllegalArgumentException si invalide, sans effet de bord. */
    @SuppressWarnings("unchecked")
    public static Data fromJson(String text) {
        Object root = Json.parse(text);
        if (!(root instanceof Map)) throw new IllegalArgumentException("racine invalide");
        Map<String, Object> m = (Map<String, Object>) root;
        if (!"nota".equals(m.get("format"))) throw new IllegalArgumentException("format inconnu");
        Object ver = m.get("version");
        if (!(ver instanceof Number) || ((Number) ver).intValue() != 1)
            throw new IllegalArgumentException("version inconnue");
        Data d = new Data();
        Set<String> ids = new HashSet<>();
        Object labels = m.get("labels");
        if (labels != null) {
            if (!(labels instanceof List)) throw new IllegalArgumentException("labels invalides");
            for (Object o : (List<Object>) labels) {
                Map<String, Object> lm = asMap(o, "libellé");
                Label l = new Label();
                l.id = reqString(lm, "id"); l.name = reqString(lm, "name");
                l.color = optInt(lm, "color", 0);
                if (l.color < 0 || l.color >= COLOR_COUNT) l.color = 0;
                if (l.id.isEmpty() || !ids.add("L" + l.id))
                    throw new IllegalArgumentException("id de libellé invalide ou dupliqué");
                d.labels.add(l);
            }
        }
        Object notes = m.get("notes");
        if (!(notes instanceof List)) throw new IllegalArgumentException("notes absentes");
        for (Object o : (List<Object>) notes) {
            Map<String, Object> nm = asMap(o, "note");
            Note n = new Note();
            n.id = reqString(nm, "id");
            n.title = reqString(nm, "title");
            n.body = reqString(nm, "body");
            n.pinned = optBool(nm, "pinned"); n.archived = optBool(nm, "archived");
            n.createdAt = optLong(nm, "createdAt"); n.modifiedAt = optLong(nm, "modifiedAt");
            n.trashedAt = optLong(nm, "trashedAt");
            n.color = optInt(nm, "color", 0);
            // champs 0.3.0 optionnels : absents dans les notes 0.2.1 et avant
            n.bgGradient = optInt(nm, "bgGradient", 0);
            n.bgPattern = optInt(nm, "bgPattern", 0);
            n.bgCustom = optInt(nm, "bgCustom", 0);
            n.font = optInt(nm, "font", 0);
            n.lineSpacing = optInt(nm, "lineSpacing", 118);
            Object dd = nm.get("dailyDate");
            if (dd != null) {
                if (!(dd instanceof String)) throw new IllegalArgumentException("dailyDate invalide");
                n.dailyDate = (String) dd;
                if (!n.dailyDate.isEmpty() && !n.dailyDate.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
                    n.dailyDate = "";
            }
            if (n.createdAt < 0) n.createdAt = 0;
            if (n.modifiedAt < 0) n.modifiedAt = n.createdAt;
            if (n.trashedAt < 0) n.trashedAt = 0;
            if (n.color < 0 || n.color >= COLOR_COUNT) n.color = 0;
            if (n.bgGradient < 0 || n.bgGradient >= GRADIENT_COUNT) n.bgGradient = 0;
            if (n.bgPattern < 0 || n.bgPattern >= PATTERN_COUNT) n.bgPattern = 0;
            if (n.font < 0 || n.font >= FONT_COUNT) n.font = 0;
            if (n.lineSpacing < 90 || n.lineSpacing > 200) n.lineSpacing = 118;
            if (n.id.isEmpty() || !ids.add("N" + n.id))
                throw new IllegalArgumentException("id de note invalide ou dupliqué");
            Object lids = nm.get("labelIds");
            if (lids != null) {
                if (!(lids instanceof List)) throw new IllegalArgumentException("labelIds invalides");
                for (Object x : (List<Object>) lids) {
                    if (!(x instanceof String)) throw new IllegalArgumentException("labelId invalide");
                    if (!n.labelIds.contains((String) x)) n.labelIds.add((String) x);
                }
            }
            Object spans = nm.get("spans");
            if (spans != null) {
                if (!(spans instanceof List)) throw new IllegalArgumentException("spans invalides");
                for (Object x : (List<Object>) spans) {
                    Map<String, Object> sm = asMap(x, "span");
                    int s = reqInt(sm, "s"), e = reqInt(sm, "e");
                    String t = reqString(sm, "t");
                    if (!SPAN_TYPES.contains(t))
                        throw new IllegalArgumentException("type de span inconnu");
                    if (s < 0 || e > n.body.length() || s >= e)
                        throw new IllegalArgumentException("span hors limites");
                    int v = optInt(sm, "v", 0);
                    if (t.equals("SZ") && (v < 50 || v > 300)) v = 100;
                    if (t.equals("AL") && (v < 0 || v > 2)) v = 0;
                    n.spans.add(new Span(s, e, t, v));
                }
            }
            d.notes.add(n);
        }
        // libellés fantômes (référence sans libellé) : retirés, notes conservées
        for (Note n : d.notes) n.labelIds.removeIf(lid -> d.labelById(lid) == null);
        return d;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object o, String what) {
        if (!(o instanceof Map)) throw new IllegalArgumentException(what + " invalide");
        return (Map<String, Object>) o;
    }
    static String reqString(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (!(v instanceof String)) throw new IllegalArgumentException(k + " manquant");
        return (String) v;
    }
    static int reqInt(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (!(v instanceof Number)) throw new IllegalArgumentException(k + " manquant");
        return ((Number) v).intValue();
    }
    static int optInt(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        if (v == null) return def;
        if (!(v instanceof Number)) throw new IllegalArgumentException(k + " invalide");
        return ((Number) v).intValue();
    }
    static long optLong(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) return 0;
        if (!(v instanceof Number)) throw new IllegalArgumentException(k + " invalide");
        return ((Number) v).longValue();
    }
    static boolean optBool(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) return false;
        if (!(v instanceof Boolean)) throw new IllegalArgumentException(k + " invalide");
        return (Boolean) v;
    }

    /**
     * Fusionne un import dans les données actuelles, sans jamais écraser :
     * en cas d'id déjà présent, la note importée reçoit un nouvel id ;
     * les libellés sont rapprochés par nom (insensible à la casse).
     * Renvoie le nombre de notes ajoutées.
     */
    public static int mergeImport(Data target, Data imported) {
        Map<String, String> labelMap = new HashMap<>();
        for (Label il : imported.labels) {
            Label found = null;
            for (Label l : target.labels)
                if (normalize(l.name).equals(normalize(il.name))) { found = l; break; }
            if (found == null) {
                found = il.copy();
                if (target.labelById(found.id) != null) found.id = newId();
                target.labels.add(found);
            }
            labelMap.put(il.id, found.id);
        }
        int added = 0;
        for (Note in : imported.notes) {
            Note n = in.copy();
            if (target.byId(n.id) != null) n.id = newId();
            List<String> mapped = new ArrayList<>();
            for (String lid : n.labelIds) {
                String m = labelMap.get(lid);
                if (m != null && !mapped.contains(m)) mapped.add(m);
            }
            n.labelIds = mapped;
            target.notes.add(n);
            added++;
        }
        return added;
    }

    // -------------------------------------------------------------- Markdown

    public static String noteToMarkdown(Note n, Data d) {
        StringBuilder sb = new StringBuilder();
        if (!n.title.trim().isEmpty()) sb.append("# ").append(n.title.trim()).append("\n\n");
        sb.append(bodyToMarkdown(n));
        if (d != null && !n.labelIds.isEmpty()) {
            sb.append("\n\nLibellés : ");
            boolean first = true;
            for (String lid : n.labelIds) {
                Label l = d.labelById(lid);
                if (l == null) continue;
                if (!first) sb.append(", ");
                sb.append(l.name); first = false;
            }
        }
        return sb.toString().trim() + "\n";
    }

    /**
     * Export Markdown du corps. Fidèle pour : listes (cases, puces,
     * numérotées, indentation), titres, citation, gras, italique, barré,
     * souligné (<u>), code, surlignage (==). Les couleurs de texte, tailles,
     * alignements, police, interligne et fond de note n'existent pas en
     * Markdown : ils sont conservés uniquement dans l'export JSON.
     */
    public static String bodyToMarkdown(Note n) {
        String[] lines = n.body.split("\n", -1);
        StringBuilder out = new StringBuilder();
        int offset = 0;
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            int lineStart = offset, lineEnd = offset + line.length();
            offset = lineEnd + 1;
            ListLine ll = parseListLine(line);
            String prefix = "", content = line;
            int contentStart = lineStart;
            if (ll != null) {
                String marker;
                switch (ll.kind) {
                    case ListLine.CHECK: marker = ll.checked ? "- [x] " : "- [ ] "; break;
                    case ListLine.NUMBER: marker = ll.number + ". "; break;
                    default: marker = "- ";
                }
                prefix = ll.indentText() + marker;
                content = line.substring(ll.contentStart);
                contentStart = lineStart + ll.contentStart;
            }
            String headingPrefix = "";
            boolean quote = false;
            for (Span sp : n.spans) {
                if (sp.start <= contentStart && sp.end >= lineEnd && !content.trim().isEmpty()) {
                    if (sp.type.equals("H1")) headingPrefix = "## ";
                    else if (sp.type.equals("H") || sp.type.equals("H2")) headingPrefix = "## ";
                    else if (sp.type.equals("H3")) headingPrefix = "### ";
                    else if (sp.type.equals("Q")) quote = true;
                }
            }
            // marqueurs en ligne : [position, ordre, texte] ; fermetures avant ouvertures
            List<Object[]> marks = new ArrayList<>();
            for (Span sp : n.spans) {
                String open, close;
                switch (sp.type) {
                    case "B": open = "**"; close = "**"; break;
                    case "I": open = "*"; close = "*"; break;
                    case "S": open = "~~"; close = "~~"; break;
                    case "U": open = "<u>"; close = "</u>"; break;
                    case "CODE": open = "`"; close = "`"; break;
                    case "HL": open = "=="; close = "=="; break;
                    default: continue; // FG, SZ, AL, titres, citation : pas en Markdown
                }
                int a = Math.max(sp.start, contentStart), b = Math.min(sp.end, lineEnd);
                if (a >= b) continue;
                marks.add(new Object[]{a - contentStart, 1, open});
                marks.add(new Object[]{b - contentStart, 0, close});
            }
            marks.sort((x, y) -> {
                int c = Integer.compare((Integer) x[0], (Integer) y[0]);
                return c != 0 ? c : Integer.compare((Integer) x[1], (Integer) y[1]);
            });
            StringBuilder lb = new StringBuilder();
            int mi = 0;
            for (int i = 0; i <= content.length(); i++) {
                while (mi < marks.size() && (Integer) marks.get(mi)[0] == i) {
                    lb.append((String) marks.get(mi)[2]); mi++;
                }
                if (i < content.length()) lb.append(content.charAt(i));
            }
            if (li > 0) out.append('\n');
            if (quote && prefix.isEmpty()) out.append("> ");
            else if (!headingPrefix.isEmpty() && prefix.isEmpty()) out.append(headingPrefix);
            out.append(prefix).append(lb);
        }
        return out.toString();
    }

    public static String toMarkdown(Data d) {
        StringBuilder sb = new StringBuilder();
        List<Note> notes = new ArrayList<>();
        for (Note n : d.notes) if (n.trashedAt == 0) notes.add(n);
        sortNotes(notes, Sort.MODIFIED, false);
        for (int i = 0; i < notes.size(); i++) {
            if (i > 0) sb.append("\n---\n\n");
            sb.append(noteToMarkdown(notes.get(i), d));
        }
        return sb.toString();
    }

    /** Import Markdown : notes séparées par une ligne ---, titre = premier # . */
    public static Data fromMarkdown(String text, long now) {
        Data d = new Data();
        String[] chunks = text.split("(?m)^---\\s*$");
        for (String chunk : chunks) {
            String c = chunk.trim();
            if (c.isEmpty()) continue;
            Note n = new Note();
            n.createdAt = now; n.modifiedAt = now;
            String[] lines = c.split("\n", -1);
            StringBuilder body = new StringBuilder();
            List<Span> spans = new ArrayList<>();
            boolean first = true;
            for (String raw : lines) {
                // indentation conservée (sous-listes), fin de ligne nettoyée
                String line = raw.replaceAll("\\s+$", "");
                String trimmed = line.trim();
                if (first && trimmed.startsWith("# ")) { n.title = trimmed.substring(2).trim(); first = false; continue; }
                first = false;
                if (trimmed.startsWith("Libellés :")) continue;
                int indentSpaces = 0;
                while (indentSpaces < line.length() && line.charAt(indentSpaces) == ' ') indentSpaces++;
                String indent = line.substring(0, indentSpaces - (indentSpaces % 2));
                String rest = line.substring(indentSpaces);
                String lineSpanType = null;
                String prefix = "";
                if (rest.startsWith("### ")) { lineSpanType = "H3"; rest = rest.substring(4); indent = ""; }
                else if (rest.startsWith("## ")) { lineSpanType = "H2"; rest = rest.substring(3); indent = ""; }
                else if (rest.startsWith("# ")) { lineSpanType = "H1"; rest = rest.substring(2); indent = ""; }
                else if (rest.startsWith("> ")) { lineSpanType = "Q"; rest = rest.substring(2); indent = ""; }
                else if (rest.startsWith("- [ ] ")) { prefix = CHECK_OFF; rest = rest.substring(6); }
                else if (rest.startsWith("- [x] ") || rest.startsWith("- [X] ")) { prefix = CHECK_ON; rest = rest.substring(6); }
                else if (rest.startsWith("- ") || rest.startsWith("* ")) { prefix = BULLET; rest = rest.substring(2); }
                else {
                    int j = 0;
                    while (j < rest.length() && Character.isDigit(rest.charAt(j))) j++;
                    if (j > 0 && j <= 4 && j + 1 < rest.length()
                            && rest.charAt(j) == '.' && rest.charAt(j + 1) == ' ') {
                        prefix = rest.substring(0, j + 2);
                        rest = rest.substring(j + 2);
                    }
                }
                // marqueurs en ligne : gras, italique, barré, code, surligné, souligné
                StringBuilder clean = new StringBuilder();
                int base = body.length() + (body.length() > 0 ? 1 : 0) + indent.length() + prefix.length();
                String[][] inline = {
                    {"**", "**", "B"}, {"~~", "~~", "S"}, {"==", "==", "HL"},
                    {"<u>", "</u>", "U"}, {"`", "`", "CODE"}, {"*", "*", "I"},
                };
                int i = 0;
                while (i < rest.length()) {
                    boolean matched = false;
                    for (String[] mk : inline) {
                        if (!rest.startsWith(mk[0], i)) continue;
                        int close = rest.indexOf(mk[1], i + mk[0].length());
                        if (close <= i + mk[0].length()) continue;
                        int spanStart = base + clean.length();
                        clean.append(rest, i + mk[0].length(), close);
                        int v = mk[2].equals("HL") ? 0xFFFFE082 : 0;
                        spans.add(new Span(spanStart, base + clean.length(), mk[2], v));
                        i = close + mk[1].length();
                        matched = true;
                        break;
                    }
                    if (!matched) { clean.append(rest.charAt(i)); i++; }
                }
                if (body.length() > 0) body.append('\n');
                int lineStart = body.length();
                body.append(indent).append(prefix).append(clean);
                if (lineSpanType != null && clean.length() > 0)
                    spans.add(new Span(lineStart, body.length(), lineSpanType));
            }
            n.body = body.toString().trim();
            // recaler les spans si trim a retiré un début (rare : lignes vides en tête)
            int shift = 0;
            String full = body.toString();
            while (shift < full.length() && (full.charAt(shift) == '\n' || full.charAt(shift) == ' ')) shift++;
            for (Span s : spans) {
                s.start = Math.max(0, s.start - shift);
                s.end = Math.min(n.body.length(), s.end - shift);
                if (s.start < s.end) n.spans.add(s);
            }
            if (!n.isEmpty()) d.notes.add(n);
        }
        if (d.notes.isEmpty()) throw new IllegalArgumentException("aucune note dans le fichier");
        return d;
    }


    // ------------------------------------------- liens, tags, graphe, journal

    public static final class Link {
        public String target = "", alias = "", heading = "";
        public int start, end; // plage [[...]] dans le corps
        public String display() { return alias.isEmpty() ? target : alias; }
    }

    static final Pattern LINK_PATTERN = Pattern.compile("\\[\\[([^\\[\\]\\n|#]+)(?:#([^\\[\\]\\n|]+))?(?:\\|([^\\[\\]\\n]+))?\\]\\]");
    static final Pattern TAG_PATTERN = Pattern.compile("(?<![\\p{L}\\p{N}_/])#([\\p{L}][\\p{L}\\p{N}_\\-/]*)");

    public static List<Link> extractLinks(String body) {
        List<Link> out = new ArrayList<>();
        if (body == null) return out;
        Matcher m = LINK_PATTERN.matcher(body);
        while (m.find()) {
            Link l = new Link();
            l.target = m.group(1).trim();
            l.heading = m.group(2) == null ? "" : m.group(2).trim();
            l.alias = m.group(3) == null ? "" : m.group(3).trim();
            l.start = m.start(); l.end = m.end();
            if (!l.target.isEmpty()) out.add(l);
        }
        return out;
    }

    /** Résout [[Titre]] : titre exact (accents/casse ignorés), hors corbeille, plus récente si doublons. */
    public static Note resolveLink(Data d, String target, String excludeId) {
        String want = normalize(target == null ? "" : target.trim());
        Note best = null;
        for (Note n : d.notes) {
            if (n.trashedAt > 0 || n.id.equals(excludeId)) continue;
            if (!normalize(n.title.trim()).equals(want)) continue;
            if (best == null || n.modifiedAt > best.modifiedAt) best = n;
        }
        return best;
    }

    /** Notes (hors corbeille, hors elle-même) qui contiennent un lien vers cette note. */
    public static List<Note> backlinks(Data d, Note note) {
        List<Note> out = new ArrayList<>();
        if (note.title.trim().isEmpty()) return out;
        for (Note n : d.notes) {
            if (n.trashedAt > 0 || n.id.equals(note.id)) continue;
            for (Link l : extractLinks(n.body)) {
                Note r = resolveLink(d, l.target, n.id);
                if (r != null && r.id.equals(note.id)) { out.add(n); break; }
            }
        }
        sortNotes(out, Sort.MODIFIED, false);
        return out;
    }

    /** Renomme les liens [[ancien]] en [[nouveau]] dans toutes les notes ; spans recalés. Renvoie le nb de notes touchées. */
    public static int renameLinks(Data d, String oldTitle, String newTitle, String excludeId) {
        if (oldTitle == null || newTitle == null) return 0;
        String oldN = normalize(oldTitle.trim());
        if (oldN.isEmpty() || oldN.equals(normalize(newTitle.trim()))) return 0;
        int touched = 0;
        for (Note n : d.notes) {
            if (n.id.equals(excludeId)) continue;
            List<Link> links = extractLinks(n.body);
            boolean changed = false;
            // de la fin vers le début pour garder les positions valides
            for (int i = links.size() - 1; i >= 0; i--) {
                Link l = links.get(i);
                if (!normalize(l.target).equals(oldN)) continue;
                String repl = "[[" + newTitle.trim()
                        + (l.heading.isEmpty() ? "" : "#" + l.heading)
                        + (l.alias.isEmpty() ? "" : "|" + l.alias) + "]]";
                int delta = repl.length() - (l.end - l.start);
                n.body = n.body.substring(0, l.start) + repl + n.body.substring(l.end);
                for (Span sp : n.spans) {
                    if (sp.start >= l.end) { sp.start += delta; sp.end += delta; }
                    else if (sp.end > l.start) sp.end = Math.max(sp.start + 1, sp.end + delta);
                }
                changed = true;
            }
            if (changed) { n.searchCache = null; touched++; }
        }
        return touched;
    }

    public static List<String> extractTags(String body) {
        List<String> out = new ArrayList<>();
        if (body == null) return out;
        // les liens [[...#titre]] ne sont pas des tags
        String clean = LINK_PATTERN.matcher(body).replaceAll(" ");
        Matcher m = TAG_PATTERN.matcher(clean);
        while (m.find()) {
            String t = m.group(1);
            while (t.endsWith("-") || t.endsWith("/")) t = t.substring(0, t.length() - 1);
            if (t.isEmpty()) continue;
            boolean seen = false;
            for (String x : out) if (normalize(x).equals(normalize(t))) seen = true;
            if (!seen) out.add(t);
        }
        return out;
    }

    /** Tags et compteurs (notes hors corbeille), triés par compteur décroissant puis nom. */
    public static List<String[]> tagCounts(Data d) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, String> display = new HashMap<>();
        for (Note n : d.notes) {
            if (n.trashedAt > 0) continue;
            for (String t : extractTags(n.body)) {
                String k = normalize(t);
                counts.computeIfAbsent(k, x -> new int[1])[0]++;
                display.putIfAbsent(k, t);
            }
        }
        List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, int[]> e : counts.entrySet())
            out.add(new String[]{display.get(e.getKey()), String.valueOf(e.getValue()[0])});
        out.sort((a, b) -> {
            int c = Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1]));
            return c != 0 ? c : normalize(a[0]).compareTo(normalize(b[0]));
        });
        return out;
    }

    /** Arêtes du graphe : paires d'ids (source, cible), liens résolus, sans doublon ni boucle. */
    public static List<String[]> graphEdges(Data d) {
        List<String[]> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Note n : d.notes) {
            if (n.trashedAt > 0) continue;
            for (Link l : extractLinks(n.body)) {
                Note r = resolveLink(d, l.target, n.id);
                if (r == null) continue;
                String key = n.id + ">" + r.id;
                if (seen.add(key)) out.add(new String[]{n.id, r.id});
            }
        }
        return out;
    }

    /** Notes du graphe : les plus connectées d'abord, limitées à max (limite annoncée dans l'écran). */
    public static List<Note> graphNotes(Data d, int max) {
        Map<String, Integer> degree = new HashMap<>();
        for (String[] e : graphEdges(d)) {
            degree.merge(e[0], 1, Integer::sum);
            degree.merge(e[1], 1, Integer::sum);
        }
        List<Note> out = new ArrayList<>();
        for (Note n : d.notes) if (n.trashedAt == 0 && !n.isEmpty()) out.add(n);
        out.sort((a, b) -> {
            int c = Integer.compare(degree.getOrDefault(b.id, 0), degree.getOrDefault(a.id, 0));
            return c != 0 ? c : Long.compare(b.modifiedAt, a.modifiedAt);
        });
        if (out.size() > max) out = new ArrayList<>(out.subList(0, max));
        return out;
    }

    /** Trouve ou crée la note du jour (clé yyyy-MM-dd). Renvoie la note ; created[0] dit si créée. */
    public static Note dailyNote(Data d, String dateKey, String title, String body, long now, boolean[] created) {
        for (Note n : d.notes)
            if (dateKey.equals(n.dailyDate) && n.trashedAt == 0) {
                if (created != null) created[0] = false;
                return n;
            }
        Note n = new Note();
        n.title = title; n.body = body; n.dailyDate = dateKey;
        n.createdAt = now; n.modifiedAt = now;
        d.notes.add(n);
        if (created != null) created[0] = true;
        return n;
    }

    public static final class Template {
        public String name, title, body;
        Template(String name, String title, String body) { this.name = name; this.title = title; this.body = body; }
    }

    public static List<Template> templates() {
        List<Template> out = new ArrayList<>();
        out.add(new Template("Réunion", "Réunion — {{date}}",
                "Participants\n• \n\nOrdre du jour\n• \n\nDécisions\n☐ \n\nÀ suivre\n☐ "));
        out.add(new Template("Projet", "Projet — ",
                "Objectif\n\nÉtapes\n☐ \n☐ \n\nNotes liées (tape [[ pour lier une note)\n\n#projet"));
        out.add(new Template("Journal", "Journal — {{date}}",
                "Aujourd'hui\n\nGratitude\n• \n\nDemain\n☐ \n\n#journal"));
        out.add(new Template("Idée", "Idée — ",
                "Le problème\n\nL'idée\n\nPremier pas\n☐ \n\n#idée"));
        return out;
    }

    public static String renderTemplate(String text, String dateLabel) {
        return text == null ? "" : text.replace("{{date}}", dateLabel);
    }

    /** Sommaire : lignes en titre de section (span H), avec leur position dans le corps. */
    public static List<Object[]> outline(Note n) {
        List<Object[]> out = new ArrayList<>();
        String[] lines = n.body.split("\n", -1);
        int offset = 0;
        for (String line : lines) {
            int lineStart = offset, lineEnd = offset + line.length();
            offset = lineEnd + 1;
            if (line.trim().isEmpty()) continue;
            for (Span s : n.spans)
                if ((s.type.equals("H") || s.type.startsWith("H1") || s.type.equals("H2")
                        || s.type.equals("H3"))
                        && s.start <= lineStart && s.end >= lineEnd) {
                    out.add(new Object[]{stripPrefix(line).trim(), lineStart});
                    break;
                }
        }
        return out;
    }

    public static int wordCount(String text) {
        if (text == null || text.trim().isEmpty()) return 0;
        int c = 0;
        for (String w : text.trim().split("\\s+")) if (!w.isEmpty()) c++;
        return c;
    }

    /** Temps de lecture estimé en minutes (200 mots/min, minimum 1 si du texte). */
    public static int readingMinutes(String text) {
        int w = wordCount(text);
        return w == 0 ? 0 : Math.max(1, (int) Math.ceil(w / 200.0));
    }

    // ------------------------------------------------------------ JSON parseur

    static final class Json {
        private final String s; private int p;
        private Json(String s) { this.s = s; }
        static Object parse(String text) {
            if (text == null) throw new IllegalArgumentException("fichier vide");
            Json j = new Json(text);
            j.ws();
            Object v = j.value();
            j.ws();
            if (j.p != j.s.length()) throw new IllegalArgumentException("contenu en trop");
            return v;
        }
        void ws() { while (p < s.length() && " \t\n\r".indexOf(s.charAt(p)) >= 0) p++; }
        Object value() {
            if (p >= s.length()) throw new IllegalArgumentException("fin inattendue");
            char c = s.charAt(p);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't') { expect("true"); return Boolean.TRUE; }
            if (c == 'f') { expect("false"); return Boolean.FALSE; }
            if (c == 'n') { expect("null"); return null; }
            return number();
        }
        void expect(String lit) {
            if (!s.startsWith(lit, p)) throw new IllegalArgumentException("valeur invalide");
            p += lit.length();
        }
        Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            p++; ws();
            if (p < s.length() && s.charAt(p) == '}') { p++; return m; }
            while (true) {
                ws();
                String k = string();
                ws();
                if (p >= s.length() || s.charAt(p) != ':') throw new IllegalArgumentException("':' attendu");
                p++; ws();
                m.put(k, value());
                ws();
                if (p >= s.length()) throw new IllegalArgumentException("'}' attendu");
                char c = s.charAt(p++);
                if (c == '}') return m;
                if (c != ',') throw new IllegalArgumentException("',' attendu");
            }
        }
        List<Object> array() {
            List<Object> l = new ArrayList<>();
            p++; ws();
            if (p < s.length() && s.charAt(p) == ']') { p++; return l; }
            while (true) {
                ws();
                l.add(value());
                ws();
                if (p >= s.length()) throw new IllegalArgumentException("']' attendu");
                char c = s.charAt(p++);
                if (c == ']') return l;
                if (c != ',') throw new IllegalArgumentException("',' attendu");
            }
        }
        String string() {
            if (p >= s.length() || s.charAt(p) != '"') throw new IllegalArgumentException("chaîne attendue");
            p++;
            StringBuilder sb = new StringBuilder();
            while (p < s.length()) {
                char c = s.charAt(p++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (p >= s.length()) break;
                    char e = s.charAt(p++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (p + 4 > s.length()) throw new IllegalArgumentException("\\u invalide");
                            sb.append((char) Integer.parseInt(s.substring(p, p + 4), 16));
                            p += 4; break;
                        default: throw new IllegalArgumentException("échappement invalide");
                    }
                } else sb.append(c);
            }
            throw new IllegalArgumentException("chaîne non terminée");
        }
        Number number() {
            int start = p;
            while (p < s.length() && "-+0123456789.eE".indexOf(s.charAt(p)) >= 0) p++;
            if (start == p) throw new IllegalArgumentException("valeur invalide");
            String num = s.substring(start, p);
            try {
                if (num.contains(".") || num.contains("e") || num.contains("E"))
                    return Double.parseDouble(num);
                return Long.parseLong(num);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("nombre invalide");
            }
        }
    }
}
