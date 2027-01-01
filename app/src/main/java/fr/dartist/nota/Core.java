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

/** Cœur logique de Nota, sans dépendance Android (testable en JVM). */
public final class Core {
    private Core() {}

    public static final String CHECK_OFF = "☐ ";
    public static final String CHECK_ON = "☑ ";
    public static final String BULLET = "• ";
    public static final int COLOR_COUNT = 8;

    public static String newId() { return UUID.randomUUID().toString(); }

    // ---------------------------------------------------------------- modèle

    public static final class Span {
        public int start, end;
        public String type; // B, I, H
        public Span(int s, int e, String t) { start = s; end = e; type = t; }
        public Span copy() { return new Span(start, end, type); }
    }

    public static final class Note {
        public String id = newId();
        public String title = "";
        public String body = "";
        public List<Span> spans = new ArrayList<>();
        public boolean pinned, archived;
        public long createdAt, modifiedAt, trashedAt; // trashedAt=0 : pas en corbeille
        public int color; // 0 = aucune
        public List<String> labelIds = new ArrayList<>();

        public Note copy() {
            Note n = new Note();
            n.id = id; n.title = title; n.body = body;
            for (Span s : spans) n.spans.add(s.copy());
            n.pinned = pinned; n.archived = archived;
            n.createdAt = createdAt; n.modifiedAt = modifiedAt; n.trashedAt = trashedAt;
            n.color = color; n.labelIds = new ArrayList<>(labelIds);
            return n;
        }
        public boolean isEmpty() { return title.trim().isEmpty() && body.trim().isEmpty(); }
        public boolean hasChecklist() {
            for (String line : body.split("\n", -1))
                if (line.startsWith(CHECK_OFF) || line.startsWith(CHECK_ON)) return true;
            return false;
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

    public static boolean matches(Note n, String query) {
        String q = normalize(query == null ? "" : query.trim());
        if (q.isEmpty()) return true;
        String hay = normalize(n.title + "\n" + n.body);
        for (String word : q.split("\\s+")) if (!hay.contains(word)) return false;
        return true;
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
            if (ok && matches(n, query)) out.add(n);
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
        if (line.startsWith(CHECK_OFF) || line.startsWith(CHECK_ON) || line.startsWith(BULLET))
            return line.substring(2);
        return line;
    }

    /** Bascule la case d'une ligne (index de ligne). Renvoie true si basculée. */
    public static boolean toggleChecklistLine(Note n, int lineIndex) {
        String[] lines = n.body.split("\n", -1);
        if (lineIndex < 0 || lineIndex >= lines.length) return false;
        String l = lines[lineIndex];
        if (l.startsWith(CHECK_OFF)) lines[lineIndex] = CHECK_ON + l.substring(2);
        else if (l.startsWith(CHECK_ON)) lines[lineIndex] = CHECK_OFF + l.substring(2);
        else return false;
        n.body = join(lines);
        return true;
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
                  .append(",\"t\":\"").append(esc(s.type)).append("\"}");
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
            if (n.color < 0 || n.color >= COLOR_COUNT) n.color = 0;
            if (n.id.isEmpty() || !ids.add("N" + n.id))
                throw new IllegalArgumentException("id de note invalide ou dupliqué");
            Object lids = nm.get("labelIds");
            if (lids != null) {
                if (!(lids instanceof List)) throw new IllegalArgumentException("labelIds invalides");
                for (Object x : (List<Object>) lids) {
                    if (!(x instanceof String)) throw new IllegalArgumentException("labelId invalide");
                    n.labelIds.add((String) x);
                }
            }
            Object spans = nm.get("spans");
            if (spans != null) {
                if (!(spans instanceof List)) throw new IllegalArgumentException("spans invalides");
                for (Object x : (List<Object>) spans) {
                    Map<String, Object> sm = asMap(x, "span");
                    int s = reqInt(sm, "s"), e = reqInt(sm, "e");
                    String t = reqString(sm, "t");
                    if (!t.equals("B") && !t.equals("I") && !t.equals("H"))
                        throw new IllegalArgumentException("type de span inconnu");
                    if (s < 0 || e > n.body.length() || s >= e)
                        throw new IllegalArgumentException("span hors limites");
                    n.spans.add(new Span(s, e, t));
                }
            }
            d.notes.add(n);
        }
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

    public static String bodyToMarkdown(Note n) {
        String[] lines = n.body.split("\n", -1);
        StringBuilder out = new StringBuilder();
        int offset = 0;
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            int lineStart = offset, lineEnd = offset + line.length();
            offset = lineEnd + 1;
            String prefix = "", content = line;
            int contentStart = lineStart;
            if (line.startsWith(CHECK_OFF)) { prefix = "- [ ] "; content = line.substring(2); contentStart += 2; }
            else if (line.startsWith(CHECK_ON)) { prefix = "- [x] "; content = line.substring(2); contentStart += 2; }
            else if (line.startsWith(BULLET)) { prefix = "- "; content = line.substring(2); contentStart += 2; }
            boolean heading = false;
            for (Span s : n.spans)
                if (s.type.equals("H") && s.start <= contentStart && s.end >= lineEnd && !content.trim().isEmpty())
                    heading = true;
            // marqueurs gras/italique dans la ligne
            Map<Integer, String> marks = new LinkedHashMap<>();
            for (Span s : n.spans) {
                if (s.type.equals("H")) continue;
                int a = Math.max(s.start, contentStart), b = Math.min(s.end, lineEnd);
                if (a >= b) continue;
                String mk = s.type.equals("B") ? "**" : "*";
                marks.put(a - contentStart, marks.getOrDefault(a - contentStart, "") + mk);
                marks.put(b - contentStart, mk + marks.getOrDefault(b - contentStart, ""));
            }
            StringBuilder lb = new StringBuilder();
            for (int i = 0; i <= content.length(); i++) {
                String mk = marks.get(i);
                if (mk != null) lb.append(mk);
                if (i < content.length()) lb.append(content.charAt(i));
            }
            if (li > 0) out.append('\n');
            if (heading && prefix.isEmpty()) out.append("## ");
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
                String line = raw.trim();
                if (first && line.startsWith("# ")) { n.title = line.substring(2).trim(); first = false; continue; }
                first = false;
                if (line.startsWith("Libellés :")) continue;
                boolean heading = false;
                String prefix = "";
                if (line.startsWith("## ")) { heading = true; line = line.substring(3); }
                else if (line.startsWith("- [ ] ")) { prefix = CHECK_OFF; line = line.substring(6); }
                else if (line.startsWith("- [x] ") || line.startsWith("- [X] ")) { prefix = CHECK_ON; line = line.substring(6); }
                else if (line.startsWith("- ") || line.startsWith("* ")) { prefix = BULLET; line = line.substring(2); }
                // gras / italique
                StringBuilder clean = new StringBuilder();
                int base = body.length() + (body.length() > 0 ? 1 : 0) + prefix.length();
                int i = 0;
                while (i < line.length()) {
                    if (line.startsWith("**", i)) {
                        int close = line.indexOf("**", i + 2);
                        if (close > i + 2) {
                            spans.add(new Span(base + clean.length(), base + clean.length() + (close - i - 2), "B"));
                            clean.append(line, i + 2, close); i = close + 2; continue;
                        }
                    }
                    if (line.charAt(i) == '*') {
                        int close = line.indexOf('*', i + 1);
                        if (close > i + 1) {
                            spans.add(new Span(base + clean.length(), base + clean.length() + (close - i - 1), "I"));
                            clean.append(line, i + 1, close); i = close + 1; continue;
                        }
                    }
                    clean.append(line.charAt(i)); i++;
                }
                if (body.length() > 0) body.append('\n');
                int lineStart = body.length();
                body.append(prefix).append(clean);
                if (heading && clean.length() > 0)
                    spans.add(new Span(lineStart, body.length(), "H"));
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
