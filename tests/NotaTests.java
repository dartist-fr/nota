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
        check("aller-retour JSON : ré-export stable (libellé fantôme retiré)",
                Core.toJson(Core.fromJson(Core.toJson(back))).equals(Core.toJson(back))
                && back.byId(b.id).labelIds.isEmpty());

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
                && m0.spans.stream().anyMatch(s -> s.type.equals("H") || s.type.equals("H2")));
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


        // ---- liens [[...]], rétroliens, renommage
        Data ld = new Data();
        Note projet = note("Projet Alpha", "Objectif #projet\nVoir [[Réunion]] et [[Idée|mon idée]].", now);
        Note reunion = note("Réunion", "Compte rendu, suite dans [[Projet Alpha]].", now - 1000);
        Note idee = note("Idée", "Penser à [[Projet Alpha#Objectif]] et [[Note absente]].", now - 2000);
        Note autre = note("Autre", "Rien à voir #journal", now - 3000);
        ld.notes.add(projet); ld.notes.add(reunion); ld.notes.add(idee); ld.notes.add(autre);
        check("liens extraits (alias + titre de section)",
                Core.extractLinks(projet.body).size() == 2
                && Core.extractLinks(idee.body).get(0).heading.equals("Objectif")
                && Core.extractLinks(projet.body).get(1).alias.equals("mon idée"));
        check("lien résolu accent/casse ignorés",
                Core.resolveLink(ld, "reunion", projet.id) == reunion);
        check("lien absent non résolu", Core.resolveLink(ld, "Note absente", idee.id) == null);
        check("rétroliens", Core.backlinks(ld, projet).size() == 2
                && Core.backlinks(ld, autre).isEmpty());
        check("graphe : arêtes résolues sans doublon", Core.graphEdges(ld).size() == 4);
        check("graphe : notes triées par liens", Core.graphNotes(ld, 300).get(0) == projet);
        int touched = Core.renameLinks(ld, "Projet Alpha", "Projet Bêta", projet.id);
        check("renommage : liens mis à jour (alias/titre conservés)",
                touched == 2 && reunion.body.contains("[[Projet Bêta]]")
                && idee.body.contains("[[Projet Bêta#Objectif]]"));
        projet.title = "Projet Bêta";
        check("renommage : rétroliens toujours là", Core.backlinks(ld, projet).size() == 2);
        // spans recalés après renommage plus long
        Data sd = new Data();
        Note cible = note("A", "", now);
        Note source = note("S", "voir [[A]] puis gras", now);
        source.spans.add(new Span(16, 20, "B"));
        sd.notes.add(cible); sd.notes.add(source);
        Core.renameLinks(sd, "A", "Titre beaucoup plus long", cible.id);
        check("renommage : spans recalés",
                source.body.substring(source.spans.get(0).start, source.spans.get(0).end).equals("gras"));

        // ---- tags
        check("tags extraits, lien #titre exclu",
                Core.extractTags("a #projet et #idée-2027, lien [[Note#Section]], pas #123 ni a#b").size() == 2);
        check("tags : compteurs", Core.tagCounts(ld).stream()
                .anyMatch(t -> t[0].equals("projet") && t[1].equals("1")));
        check("recherche tag:", Core.filter(ld, View.HOME, null, "tag:journal", Sort.MODIFIED).size() == 1);
        check("recherche #tag", Core.filter(ld, View.HOME, null, "#projet", Sort.MODIFIED).size() == 1);
        check("recherche épinglée + liste",
                Core.filter(d, View.HOME, null, "épinglée liste", Sort.MODIFIED).size() == 1);
        check("recherche titre:", Core.filter(ld, View.HOME, null, "titre:réunion", Sort.MODIFIED).size() == 1);
        check("recherche libellé:", Core.filter(d, View.HOME, null, "libellé:courses", Sort.MODIFIED).size() == 1);
        check("recherche phrase entre guillemets",
                Core.filter(d, View.HOME, null, "\"café et du lait\"", Sort.MODIFIED).size() == 1);
        check("extrait de recherche", Core.excerpt(a, "lait", 10).contains("lait"));

        // ---- note du jour + modèles + sommaire + compteurs
        Data dd = new Data();
        boolean[] created = new boolean[1];
        Note day1 = Core.dailyNote(dd, "2027-01-01", "Journal — 1 janvier 2027", "corps #journal", now, created);
        Note day2 = Core.dailyNote(dd, "2027-01-01", "autre titre", "autre", now + 1000, created);
        check("note du jour créée une seule fois", day1 == day2 && !created[0] && dd.notes.size() == 1);
        check("recherche journal", Core.filter(dd, View.HOME, null, "journal", Sort.MODIFIED).size() == 1);
        check("modèles intégrés", Core.templates().size() >= 3
                && Core.renderTemplate(Core.templates().get(0).title, "1 janvier 2027").contains("1 janvier 2027"));
        Note outlined = note("Doc", "Intro\nPremière partie\ntexte\nDeuxième partie", now);
        outlined.spans.add(new Span(6, 21, "H"));
        outlined.spans.add(new Span(28, 43, "H"));
        check("sommaire", Core.outline(outlined).size() == 2
                && Core.outline(outlined).get(0)[0].equals("Première partie"));
        check("compteur mots + lecture", Core.wordCount("un deux  trois") == 3
                && Core.readingMinutes("") == 0 && Core.readingMinutes("mot ".repeat(201)) == 2);

        // ---- migration 0.1.1 : ancien export sans dailyDate, toujours importable
        String oldJson = "{\"format\":\"nota\",\"version\":1,\"labels\":[],\"notes\":[{"
                + "\"id\":\"ancien\",\"title\":\"Ancienne note\",\"body\":\"voir [[Réunion]] #projet\","
                + "\"pinned\":true,\"createdAt\":1,\"modifiedAt\":2,\"color\":1,\"labelIds\":[\"fantome\"],\"spans\":[]}]}";
        Data migrated = Core.fromJson(oldJson);
        check("migration 0.1.1 : note conservée, libellé fantôme retiré",
                migrated.notes.size() == 1 && migrated.notes.get(0).pinned
                && migrated.notes.get(0).labelIds.isEmpty()
                && migrated.notes.get(0).dailyDate.isEmpty());
        Data roundTrip = Core.fromJson(Core.toJson(dd));
        check("export/import : dailyDate conservée",
                roundTrip.notes.get(0).dailyDate.equals("2027-01-01"));
        String mdLinks = Core.noteToMarkdown(projet, ld);
        check("markdown : liens et tags conservés tels quels",
                mdLinks.contains("[[Réunion]]") && mdLinks.contains("#projet"));
        check("1000 notes : graphe borné", Core.graphNotes(big, 300).size() == 300);

        // ---- 0.3.0 : listes intelligentes (retour à la ligne, raccourcis, indentation)
        Core.EditResult er;
        er = Core.enterKey("☐ Acheter du lait", 17);
        check("entrée case : nouvelle case vide", er != null
                && er.text.equals("☐ Acheter du lait\n☐ ") && er.cursor == er.text.length());
        er = Core.enterKey("☑ Fait", 6);
        check("entrée case cochée : suivante décochée", er != null
                && er.text.equals("☑ Fait\n☐ "));
        er = Core.enterKey("☐ ", 2);
        check("entrée case vide : sortie de liste", er != null && er.text.equals("") && er.cursor == 0);
        er = Core.enterKey("• Pomme\n• ", 10);
        check("entrée puce vide : sortie, lignes précédentes intactes", er != null
                && er.text.equals("• Pomme\n"));
        er = Core.enterKey("• Pomme", 7);
        check("entrée puce : puce suivante", er != null && er.text.equals("• Pomme\n• "));
        er = Core.enterKey("1. Un\n2. Deux", 13);
        check("entrée numérotée : numéro + 1", er != null
                && er.text.equals("1. Un\n2. Deux\n3. "));
        er = Core.enterKey("  ☐ Sous-tâche", 14);
        check("entrée indentée : même indentation", er != null
                && er.text.equals("  ☐ Sous-tâche\n  ☐ "));
        er = Core.enterKey("  ☐ ", 4);
        check("entrée sous-case vide : désindente d'abord", er != null
                && er.text.equals("☐ "));
        er = Core.enterKey("☐ Acheter du lait", 9);
        check("entrée au milieu : ligne coupée, case suivante", er != null
                && er.text.equals("☐ Acheter\n☐  du lait"));
        check("entrée ligne normale : null", Core.enterKey("Bonjour", 7) == null);
        check("entrée curseur dans le marqueur : null", Core.enterKey("☐ Tâche", 1) == null);

        er = Core.markdownShortcut("- ", 2);
        check("raccourci - : puce", er != null && er.text.equals("• ") && er.cursor == 2);
        er = Core.markdownShortcut("[] ", 3);
        check("raccourci [] : case", er != null && er.text.equals("☐ "));
        er = Core.markdownShortcut("[ ] ", 4);
        check("raccourci [ ] : case", er != null && er.text.equals("☐ "));
        er = Core.markdownShortcut("## ", 3);
        check("raccourci ## : titre 2 en attente", er != null && er.text.equals("")
                && "H2".equals(er.pendingHeading));
        er = Core.markdownShortcut("> ", 2);
        check("raccourci > : citation en attente", er != null && "Q".equals(er.pendingHeading));
        check("raccourci au milieu d'une phrase : null",
                Core.markdownShortcut("mot - ", 6) == null);
        er = Core.markdownShortcut("  - ", 4);
        check("raccourci indenté conservé", er != null && er.text.equals("  • "));

        er = Core.indentLine("☐ Tâche", 2, 1);
        check("indenter", er != null && er.text.equals("  ☐ Tâche") && er.cursor == 4);
        er = Core.indentLine("  ☐ Tâche", 4, -1);
        check("désindenter", er != null && er.text.equals("☐ Tâche") && er.cursor == 2);
        check("désindenter sans indentation : null", Core.indentLine("☐ Tâche", 2, -1) == null);
        check("renumérotation", Core.renumber("1. Un\n1. Deux\n5. Trois\n\n9. Reprise")
                .equals("1. Un\n2. Deux\n3. Trois\n\n9. Reprise"));
        check("renumérotation sous-liste indépendante",
                Core.renumber("1. Un\n  1. a\n  1. b\n1. Deux")
                        .equals("1. Un\n  1. a\n  2. b\n2. Deux"));

        Note indented = note("L", "☐ a\n  ☐ b\n  ☑ c\n• d\n1. e", now);
        check("hasChecklist indentée", indented.hasChecklist());
        check("cocher une sous-case", Core.toggleChecklistLine(indented, 1)
                && indented.body.contains("  ☑ b"));
        check("tout cocher", Core.setAllChecked(indented, true) == 1
                && indented.body.startsWith("☑ a"));
        check("tout décocher", Core.setAllChecked(indented, false) == 3
                && !indented.body.contains("☑"));
        check("stripPrefix numérotée indentée",
                Core.stripPrefix("    12. Texte").equals("Texte"));

        // ---- 0.3.0 : styles riches + fond, aller-retour JSON
        Note styled = note("Stylée", "gras souligné barré code surligné coloré grand centré", now);
        styled.spans.add(new Span(0, 4, "B"));
        styled.spans.add(new Span(5, 13, "U"));
        styled.spans.add(new Span(14, 19, "S"));
        styled.spans.add(new Span(20, 24, "CODE"));
        styled.spans.add(new Span(25, 33, "HL", 0xFFFFE082));
        styled.spans.add(new Span(34, 40, "FG", 0xFF7C5CFF));
        styled.spans.add(new Span(41, 46, "SZ", 150));
        styled.spans.add(new Span(47, 53, "AL", 1));
        styled.color = 12; styled.bgGradient = 2; styled.bgPattern = 3;
        styled.bgCustom = 0xFF123456; styled.font = 1; styled.lineSpacing = 135;
        Data styledData = new Data(); styledData.notes.add(styled);
        Note styledBack = Core.fromJson(Core.toJson(styledData)).byId(styled.id);
        check("styles riches : spans et valeurs conservés", styledBack.spans.size() == 8
                && styledBack.spans.stream().anyMatch(sp -> sp.type.equals("HL") && sp.value == 0xFFFFE082)
                && styledBack.spans.stream().anyMatch(sp -> sp.type.equals("SZ") && sp.value == 150)
                && styledBack.spans.stream().anyMatch(sp -> sp.type.equals("AL") && sp.value == 1));
        check("fond personnalisé conservé", styledBack.color == 12 && styledBack.bgGradient == 2
                && styledBack.bgPattern == 3 && styledBack.bgCustom == 0xFF123456
                && styledBack.font == 1 && styledBack.lineSpacing == 135);
        Note copied = styled.copy();
        check("copie de note : fond et police suivent", copied.bgCustom == styled.bgCustom
                && copied.font == 1 && copied.bgPattern == 3);

        // migration 0.2.1 : export avec dailyDate, ancienne palette, spans B/I/H
        String json021 = "{\"format\":\"nota\",\"version\":1,\"labels\":[],\"notes\":[{"
                + "\"id\":\"n021\",\"title\":\"Note 0.2.1\",\"body\":\"gras\\n☐ tâche\\nSection\","
                + "\"pinned\":false,\"archived\":false,\"createdAt\":10,\"modifiedAt\":20,\"trashedAt\":0,"
                + "\"color\":7,\"dailyDate\":\"2027-01-01\",\"labelIds\":[],"
                + "\"spans\":[{\"s\":0,\"e\":4,\"t\":\"B\"},{\"s\":13,\"e\":20,\"t\":\"H\"}]}]}";
        Data mig021 = Core.fromJson(json021);
        Note migNote = mig021.notes.get(0);
        check("migration 0.2.1 : rien perdu, nouveaux champs par défaut",
                migNote.title.equals("Note 0.2.1") && migNote.color == 7
                && migNote.dailyDate.equals("2027-01-01") && migNote.spans.size() == 2
                && migNote.bgGradient == 0 && migNote.bgPattern == 0 && migNote.bgCustom == 0
                && migNote.font == 0 && migNote.lineSpacing == 118);
        check("migration 0.2.1 : ré-export relisible",
                Core.fromJson(Core.toJson(mig021)).notes.get(0).spans.size() == 2);
        boolean badSpan = false;
        try {
            Core.fromJson(json021.replace("\"t\":\"B\"", "\"t\":\"ZZ\""));
        } catch (IllegalArgumentException e) { badSpan = true; }
        check("type de span inconnu toujours rejeté", badSpan);

        // Markdown riche : export fidèle (hors couleurs/tailles/fond) + import
        Note mdNote = note("Doc", "Titre un\ncitation ici\n☐ tâche\n  • sous-puce\n1. un\n2. deux\nbarré et code", now);
        mdNote.spans.add(new Span(0, 8, "H1"));
        mdNote.spans.add(new Span(9, 21, "Q"));
        mdNote.spans.add(new Span(58, 63, "S"));
        mdNote.spans.add(new Span(67, 71, "CODE"));
        String mdRich = Core.bodyToMarkdown(mdNote);
        check("markdown riche : titre/citation/listes",
                mdRich.contains("## Titre un") && mdRich.contains("> citation ici")
                && mdRich.contains("- [ ] tâche") && mdRich.contains("  - sous-puce")
                && mdRich.contains("1. un") && mdRich.contains("2. deux"));
        check("markdown riche : barré et code",
                mdRich.contains("~~barré~~") && mdRich.contains("`code`"));
        Data mdRichBack = Core.fromMarkdown("# Doc\n\n" + mdRich + "\n", now);
        Note mdBackNote = mdRichBack.notes.get(0);
        check("markdown riche aller-retour : listes et spans",
                mdBackNote.hasChecklist() && mdBackNote.body.contains("  • sous-puce")
                && mdBackNote.body.contains("2. deux")
                && mdBackNote.spans.stream().anyMatch(sp -> sp.type.equals("Q"))
                && mdBackNote.spans.stream().anyMatch(sp -> sp.type.equals("S"))
                && mdBackNote.spans.stream().anyMatch(sp -> sp.type.equals("CODE")));
        Note outlined2 = note("Doc", "Grand titre\ntexte\nPetit titre", now);
        outlined2.spans.add(new Span(0, 11, "H1"));
        outlined2.spans.add(new Span(18, 29, "H3"));
        check("sommaire H1/H3", Core.outline(outlined2).size() == 2);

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
