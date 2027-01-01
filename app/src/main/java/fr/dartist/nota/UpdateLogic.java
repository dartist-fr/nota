package fr.dartist.nota;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Logique pure de la mise à jour directe depuis GitHub : analyse du fichier
 * update.json publié dans le dépôt et décision de proposer ou non la mise à
 * jour. Aucune dépendance Android, testable sur JVM (tests/NotaTests).
 *
 * Format attendu de update.json :
 * {
 *   "version": "0.1.1",
 *   "versionCode": 2,
 *   "apkUrl": "https://github.com/dartist-fr/nota/releases/download/v0.1.1/Nota-0_1_1.apk",
 *   "sha256": "<64 caractères hexadécimaux>",
 *   "notes": "Texte affiché dans la proposition de mise à jour."
 * }
 */
public final class UpdateLogic {

    /** Adresse du fichier de version, lu en brut sur GitHub (pas d'API). */
    public static final String UPDATE_JSON_URL =
            "https://raw.githubusercontent.com/dartist-fr/nota/main/update.json";

    private static final String APK_URL_PREFIX =
            "https://github.com/dartist-fr/nota/releases/download/";

    private UpdateLogic() {
    }

    /** Résultat d'une vérification : un échec n'est jamais « à jour ». */
    public enum CheckState {
        UPDATE_AVAILABLE,
        UP_TO_DATE,
        FAILED
    }

    /** Informations de la dernière version publiée, lues dans update.json. */
    public static final class Info {
        public final String version;
        public final int versionCode;
        public final String apkUrl;
        public final String sha256;
        public final String notes;

        public Info(String version, int versionCode, String apkUrl,
                    String sha256, String notes) {
            this.version = version;
            this.versionCode = versionCode;
            this.apkUrl = apkUrl;
            this.sha256 = sha256;
            this.notes = notes == null ? "" : notes;
        }
    }

    /**
     * Analyse update.json. Lève IllegalArgumentException si le contenu est
     * invalide ou incomplet : l'appelant traite cela comme un échec de
     * vérification, jamais comme « à jour ».
     */
    public static Info parse(String json) {
        if (json == null) throw new IllegalArgumentException("update.json vide");
        // Vrai parseur JSON (celui de Core) : un champ cité dans les notes
        // ne peut pas être confondu avec le vrai champ.
        java.util.Map<String, Object> m;
        try {
            Object root = Core.Json.parse(json);
            if (!(root instanceof java.util.Map)) throw new IllegalArgumentException("racine invalide");
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> map = (java.util.Map<String, Object>) root;
            m = map;
        } catch (IllegalArgumentException e) { throw e; }
        String version = m.get("version") instanceof String ? (String) m.get("version") : null;
        String apkUrl = m.get("apkUrl") instanceof String ? (String) m.get("apkUrl") : null;
        String sha256 = m.get("sha256") instanceof String ? (String) m.get("sha256") : null;
        String notes = m.get("notes") instanceof String ? (String) m.get("notes") : null;
        int versionCode = m.get("versionCode") instanceof Number
                ? ((Number) m.get("versionCode")).intValue() : -1;

        if (version == null || version.trim().isEmpty()) {
            throw new IllegalArgumentException("version manquante");
        }
        version = version.trim();
        if (!version.matches("[0-9]+(\\.[0-9]+){1,3}")) {
            throw new IllegalArgumentException("version invalide");
        }
        if (versionCode <= 0) {
            throw new IllegalArgumentException("versionCode invalide");
        }
        // L'URL doit être exactement celle de la release annoncée :
        // pas d'APK hébergé ailleurs ni d'asset d'une autre version.
        String expectedUrl = APK_URL_PREFIX + "v" + version + "/Nota-"
                + version.replace('.', '_') + ".apk";
        if (apkUrl == null || !expectedUrl.equals(apkUrl.trim())) {
            throw new IllegalArgumentException("apkUrl invalide");
        }
        if (sha256 == null || !isSha256(sha256.trim())) {
            throw new IllegalArgumentException("sha256 invalide");
        }
        return new Info(version, versionCode, expectedUrl,
                sha256.trim().toLowerCase(), notes);
    }

    /** Vrai seulement si la version distante est strictement plus récente. */
    public static boolean isUpdateAvailable(int installedVersionCode, Info info) {
        return info != null && info.versionCode > installedVersionCode;
    }

    /**
     * État après une vérification réussie. Sans information valide
     * (info == null), l'état est FAILED, jamais UP_TO_DATE.
     */
    public static CheckState state(int installedVersionCode, Info info) {
        if (info == null) return CheckState.FAILED;
        return isUpdateAvailable(installedVersionCode, info)
                ? CheckState.UPDATE_AVAILABLE : CheckState.UP_TO_DATE;
    }

    /** État après un échec réseau ou un update.json illisible. */
    public static CheckState failureState() {
        return CheckState.FAILED;
    }

    public static boolean isSha256(String value) {
        if (value == null || value.length() != 64) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F');
            if (!hex) return false;
        }
        return true;
    }

    /** Empreinte SHA-256 hexadécimale d'un contenu en mémoire. */
    public static String sha256Hex(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return toHex(digest.digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    public static String sha256Hex(String content) {
        return sha256Hex(content.getBytes(StandardCharsets.UTF_8));
    }

    /** Vrai seulement si l'empreinte calculée égale celle publiée. */
    public static boolean verifySha256(String actualHex, String expectedHex) {
        return actualHex != null && expectedHex != null
                && isSha256(actualHex.trim()) && isSha256(expectedHex.trim())
                && actualHex.trim().equalsIgnoreCase(expectedHex.trim());
    }

    static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) hex.append(String.format("%02x", b));
        return hex.toString();
    }

}
