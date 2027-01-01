import fr.dartist.nota.Core;
import fr.dartist.nota.UpdateLogic;
import fr.dartist.nota.Core.*;
import java.util.List;

/** Tests JVM de la logique Nota. Lancer : voir TESTS.md. */
public class NotaTests {
    static int passed, failed;
    static void check(String name, boolean cond) {
        if (cond) { passed++; }
        else { failed++; System.out.println("ÉCHEC : " + name); }
    }
    static Note note(String title, String body, long mod) {
        Note n = new Note();
        n.title = title; n.body = body;
        n.createdAt = mod; n.modifiedAt = mod;
        return n;
    }
    public static void main(String[] args) {
        long now = 1_800_000_000_000L;

        // recherche / filtres
        Data d = new Data();
        Label courses = new Label(); courses.name = "Courses";
        Label travail = new Label(); travail.name = "Travail";
        d.labels.add(courses); d.labels.add(travail);
        Note a = note("Café du matin", "Acheter du café et du lait", now - 3000);
        a.labelIds.add(courses.id);
        Note b = note("Réunion", "☐ Préparer les slides\n☑ Envoyer l'ordre du jour", now - 2000);
        b.labelIds.add(travail.id); b.pinned = true;
        Note c = note("Idées", "• Voyage\n• Photo", now - 1000);
        Note arch = note("Ancien", "archive", now - 500); arch.archived = true;
        Note trash = note("Jetée", "corbeille", now - 400); trash.trashedAt = now - 400;
        d.notes.add(a); d.notes.add(b); d.notes.add(c); d.notes.add(arch); d.notes.add(trash);

        check("recherche accent-insensible", Core.filter(d, View.HOME, null, "cafe", Sort.MODIFIED).size() == 1);
        check("recherche multi-mots", Core.filter(d, View.HOME, null, "café lait", Sort.MODIFIED).size() == 1);
        check("recherche sans résultat", Core.filter(d, View.HOME, null, "zzz", Sort.MODIFIED).isEmpty());
        check("accueil exclut archive+corbeille", Core.filter(d, View.HOME, null, "", Sort.MODIFIED).size() == 3);
        check("épinglées", Core.filter(d, View.PINNED, null, "", Sort.MODIFIED).size() == 1);
        check("listes à cocher", Core.filter(d, View.LISTS, null, "", Sort.MODIFIED).size() == 1);
        check("archive", Core.filter(d, View.ARCHIVE, null, "", Sort.MODIFIED).size() == 1);
        check("corbeille", Core.filter(d, View.TRASH, null, "", Sort.MODIFIED).size() == 1);
        check("filtre libellé", Core.filter(d, View.HOME, courses.id, "", Sort.MODIFIED).size() == 1);
        check("libellé + recherche combinés",
                Core.filter(d, View.HOME, travail.id, "slides", Sort.MODIFIED).size() == 1
                && Core.filter(d, View.HOME, travail.id, "café", Sort.MODIFIED).isEmpty());

        // tri + épinglées d'abord à l'accueil
        List<Note> home = Core.filter(d, View.HOME, null, "", Sort.MODIFIED);
        check("épinglée en premier", home.get(0) == b);
        check("tri modification", home.get(1) == c && home.get(2) == a);
        List<Note> byTitle = Core.filter(d, View.HOME, null, "", Sort.TITLE);
        check("tri titre (épinglée d'abord)", byTitle.get(0) == b && byTitle.get(1) == a);
        List<Note> byCreated = Core.filter(d, View.ARCHIVE, null, "", Sort.CREATED);
        check("tri création", byCreated.size() == 1);

        // listes à cocher : bascule
        check("cocher", Core.toggleChecklistLine(b, 0) && b.body.startsWith("☑ Préparer"));
        check("décocher", Core.toggleChecklistLine(b, 0) && b.body.startsWith("☐ Préparer"));
        check("ligne non-case rejetée", !Core.toggleChecklistLine(b, 5) && !Core.toggleChecklistLine(c, 0));
        check("hasChecklist", b.hasChecklist() && !c.hasChecklist());

        // libellés : compteur + suppression sans perte de notes
        check("compteur libellé", d.labelCount(courses.id) == 1);
        Data d2 = Core.fromJson(Core.toJson(d));
        d2.deleteLabel(courses.id);
        check("suppression libellé garde la note",
                d2.notes.size() == 5 && d2.byId(a.id).labelIds.isEmpty() && d2.labels.size() == 1);

        // corbeille : purge
        Data pd = new Data();
        Note old = note("vieux", "", now); old.trashedAt = now - 31L * 86400000L;
        Note recent = note("récent", "", now); recent.trashedAt = now - 2L * 86400000L;
        Note alive = note("vivant", "", now);
        pd.notes.add(old); pd.notes.add(recent); pd.notes.add(alive);
        check("purge 30 jours", pd.purgeTrash(now, 30) == 1 && pd.notes.size() == 2);
        check("purge jamais (0)", pd.purgeTrash(now, 0) == 0 && pd.notes.size() == 2);
        check("purge 1 jour", pd.purgeTrash(now, 1) == 1 && pd.notes.size() == 1);

        // export -> import JSON sans perte (spans, couleurs, états, libellés)
        Note rich = note("Titre « spécial »\navec retour", "gras et italique\n☐ tâche\nTitre section", now);
        rich.spans.add(new Span(0, 4, "B"));
        rich.spans.add(new Span(8, 16, "I"));
        rich.spans.add(new Span(25, 38, "H"));
        rich.color = 3; rich.pinned = true; rich.labelIds.add(courses.id);
        Data src = new Data(); src.labels.add(courses); src.notes.add(rich); src.notes.add(b);
        String json = Core.toJson(src);
        Data back = Core.fromJson(json);
        Note r2 = back.byId(rich.id);
        check("aller-retour JSON : note retrouvée", r2 != null);
        check("aller-retour JSON : titre/corps exacts",
                r2.title.equals(rich.title) && r2.body.equals(rich.body));
        check("aller-retour JSON : spans exacts", r2.spans.size() == 3
                && r2.spans.get(0).start == 0 && r2.spans.get(0).end == 4 && r2.spans.get(0).type.equals("B")
                && r2.spans.get(2).type.equals("H"));
        check("aller-retour JSON : état/couleur/libellé",
                r2.pinned && r2.color == 3 && r2.labelIds.contains(courses.id)
                && back.labels.size() == 1 && back.labels.get(0).name.equals("Courses"));
        check("aller-retour JSON : ré-export identique", Core.toJson(back).equals(json));

        // import invalide rejeté sans perte
        String[] bad = {
            "", "pas du json", "{\"format\":\"autre\",\"version\":1,\"notes\":[]}",
            "{\"format\":\"nota\",\"version\":2,\"notes\":[]}",
            "{\"format\":\"nota\",\"version\":1}",
            "{\"format\":\"nota\",\"version\":1,\"notes\":[{\"id\":\"x\"}]}",
            "{\"format\":\"nota\",\"version\":1,\"notes\":[{\"id\":\"x\",\"title\":\"t\",\"body\":\"b\",\"spans\":[{\"s\":0,\"e\":99,\"t\":\"B\"}]}]}",
            "{\"format\":\"nota\",\"version\":1,\"notes\":[{\"id\":\"x\",\"title\":\"t\",\"body\":\"b\"},{\"id\":\"x\",\"title\":\"t\",\"body\":\"b\"}]}",
        };
        int rejected = 0;
        for (String s : bad) {
            try { Core.fromJson(s); } catch (IllegalArgumentException e) { rejected++; }
        }
        check("imports invalides rejetés (" + rejected + "/" + bad.length + ")", rejected == bad.length);

        // fusion sans écrasement
        Data target = Core.fromJson(json);
        int before = target.notes.size();
        int added = Core.mergeImport(target, Core.fromJson(json));
        check("fusion : doublons ajoutés avec nouvel id, rien écrasé",
                added == 2 && target.notes.size() == before + 2 && target.labels.size() == 1);
        check("fusion : libellé rapproché par nom",
                target.notes.get(before).labelIds.contains(courses.id));

        // Markdown export / import
        String md = Core.noteToMarkdown(rich, src);
        check("markdown : titre", md.contains("# Titre"));
        check("markdown : gras/italique", md.contains("**gras**") && md.contains("*italique*"));
        check("markdown : case", md.contains("- [ ] tâche"));
        check("markdown : titre de section", md.contains("## Titre section"));
        Data mdBack = Core.fromMarkdown(Core.toMarkdown(src), now);
        check("markdown aller-retour : nombre de notes", mdBack.notes.size() == 2);
        Note m0 = null;
        for (Note n : mdBack.notes) if (n.title.startsWith("Titre")) m0 = n;
        check("markdown aller-retour : case + spans", m0 != null && m0.hasChecklist()
                && m0.spans.stream().anyMatch(s -> s.type.equals("B"))
                && m0.spans.stream().anyMatch(s -> s.type.equals("H")));
        boolean mdBad = false;
        try { Core.fromMarkdown("   \n\n", now); } catch (IllegalArgumentException e) { mdBad = true; }
        check("markdown vide rejeté", mdBad);

        // volume réaliste : 1000 notes, recherche + tri
        Data big = new Data();
        for (int i = 0; i < 1000; i++) {
            Note n = note("Note " + i, "Contenu numéro " + i + (i % 100 == 0 ? " motrare" : "")
                    + "\n☐ tâche " + i, now - i * 1000L);
            if (i % 10 == 0) n.pinned = true;
            big.notes.add(n);
        }
        long t0 = System.nanoTime();
        List<Note> found = Core.filter(big, View.HOME, null, "motrare", Sort.MODIFIED);
        List<Note> all = Core.filter(big, View.HOME, null, "", Sort.TITLE);
        List<Note> lists = Core.filter(big, View.LISTS, null, "tâche", Sort.MODIFIED);
        long ms = (System.nanoTime() - t0) / 1000000;
        check("1000 notes : recherche exacte", found.size() == 10);
        check("1000 notes : tri complet", all.size() == 1000 && all.get(0).pinned);
        check("1000 notes : listes", lists.size() == 1000);
        check("1000 notes : rapide (" + ms + " ms)", ms < 2000);
        String bigJson = Core.toJson(big);
        check("1000 notes : JSON aller-retour", Core.fromJson(bigJson).notes.size() == 1000);

        // mise à jour directe : comparaison de versions
        String sha = UpdateLogic.sha256Hex("apk de test");
        String updateJson = "{\"version\":\"0.1.1\",\"versionCode\":2,"
                + "\"apkUrl\":\"https://github.com/dartist-fr/nota/releases/download/v0.1.1/Nota-0_1_1.apk\","
                + "\"sha256\":\"" + sha + "\",\"notes\":\"Bouton de mise à jour.\"}";
        UpdateLogic.Info info = UpdateLogic.parse(updateJson);
        check("update.json valide analysé", info.version.equals("0.1.1")
                && info.versionCode == 2 && info.sha256.equals(sha)
                && info.notes.contains("mise à jour"));
        check("mise à jour : plus récent proposé",
                UpdateLogic.isUpdateAvailable(1, info)
                && UpdateLogic.state(1, info) == UpdateLogic.CheckState.UPDATE_AVAILABLE);
        check("mise à jour : égal = à jour",
                !UpdateLogic.isUpdateAvailable(2, info)
                && UpdateLogic.state(2, info) == UpdateLogic.CheckState.UP_TO_DATE);
        check("mise à jour : plus ancien = à jour, pas de retour arrière",
                !UpdateLogic.isUpdateAvailable(3, info)
                && UpdateLogic.state(3, info) == UpdateLogic.CheckState.UP_TO_DATE);
        check("mise à jour : échec réseau jamais « à jour »",
                UpdateLogic.failureState() == UpdateLogic.CheckState.FAILED
                && UpdateLogic.failureState() != UpdateLogic.CheckState.UP_TO_DATE
                && UpdateLogic.state(2, null) == UpdateLogic.CheckState.FAILED);

        // update.json invalide rejeté (traité comme échec, pas comme à jour)
        String[] badUpdate = {
            "",
            "pas du json",
            "{}",
            "{\"version\":\"0.1.1\",\"versionCode\":2}",
            updateJson.replace("\"versionCode\":2", "\"versionCode\":0"),
            updateJson.replace("\"versionCode\":2", "\"versionCode\":-1"),
            updateJson.replace("\"0.1.1\"", "\"abc\""),
            updateJson.replace("dartist-fr/nota", "autre/nota"),
            updateJson.replace("v0.1.1/Nota-0_1_1.apk", "v0.1.0/Nota-0_1_0.apk"),
            updateJson.replace("https://github.com", "http://github.com"),
            updateJson.replace(sha, "xyz"),
            updateJson.replace(sha, sha.substring(1)),
        };
        int updateRejected = 0;
        for (String badJson : badUpdate) {
            try { UpdateLogic.parse(badJson); }
            catch (IllegalArgumentException e) { updateRejected++; }
        }
        check("update.json invalides rejetés (" + updateRejected + "/" + badUpdate.length + ")",
                updateRejected == badUpdate.length);

        // empreinte SHA-256 : conforme acceptée, différente rejetée
        check("SHA-256 conforme accepté",
                UpdateLogic.verifySha256(UpdateLogic.sha256Hex("apk de test"), sha));
        check("SHA-256 différent rejeté",
                !UpdateLogic.verifySha256(UpdateLogic.sha256Hex("apk modifié"), sha));
        check("SHA-256 mal formé rejeté",
                !UpdateLogic.verifySha256("abc", sha) && !UpdateLogic.verifySha256(sha, null)
                && !UpdateLogic.isSha256(sha + "0"));

        System.out.println(passed + "/" + (passed + failed) + " tests réussis"
                + (failed > 0 ? " — " + failed + " ÉCHEC(S)" : ""));
        if (failed > 0) System.exit(1);
    }
}
