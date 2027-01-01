package fr.dartist.nota;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Mise à jour directe depuis GitHub, sans passer par l'API GitHub
 * (limitée à 60 requêtes/heure sans authentification) :
 * lecture du fichier update.json en brut sur la branche main, puis
 * téléchargement de l'APK depuis l'asset de la release, avec
 * vérification SHA-256 avant toute installation.
 * Seules ces deux requêtes utilisent le réseau : aucune note n'est
 * jamais envoyée. Méthodes bloquantes : à appeler hors du fil UI.
 */
public final class UpdateChecker {

    public interface ProgressListener {
        /** percent vaut -1 si la taille totale est inconnue. */
        void onProgress(int percent, long downloadedBytes);
    }

    private static final long MAX_APK_BYTES = 50L * 1024 * 1024;

    private UpdateChecker() {
    }

    /** Lit et analyse update.json. Lève IOException en cas d'échec réseau. */
    public static UpdateLogic.Info fetchLatest() throws IOException {
        // Paramètre anti-cache : raw.githubusercontent.com sert un cache CDN,
        // on veut la version fraîchement publiée.
        String url = UpdateLogic.UPDATE_JSON_URL + "?t=" + System.currentTimeMillis();
        HttpURLConnection connection = open(url);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("GitHub a répondu HTTP " + code);
            }
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buffer = new char[4096];
                int read;
                while ((read = reader.read(buffer)) != -1) {
                    body.append(buffer, 0, read);
                    if (body.length() > 64 * 1024) {
                        throw new IOException("update.json anormalement grand");
                    }
                }
            }
            try {
                return UpdateLogic.parse(body.toString());
            } catch (IllegalArgumentException e) {
                throw new IOException("update.json illisible : " + e.getMessage(), e);
            }
        } finally {
            connection.disconnect();
        }
    }

    /**
     * Télécharge l'APK de la mise à jour dans cache/updates, vérifie son
     * SHA-256 et renvoie le fichier prêt à installer. Tous les flux sont
     * fermés avant le retour. En cas d'empreinte différente, le fichier est
     * supprimé et une IOException est levée : rien n'est installé.
     */
    public static File downloadApk(Context context, UpdateLogic.Info info,
                                   ProgressListener progress) throws IOException {
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Dossier de téléchargement inaccessible");
        }
        String fileName = "Nota-" + info.version.replace('.', '_') + ".apk";
        File target = new File(dir, fileName);
        File partial = new File(dir, fileName + ".part");

        HttpURLConnection connection = open(info.apkUrl);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("Téléchargement refusé : HTTP " + code);
            }
            long total = connection.getContentLengthLong();
            if (total > MAX_APK_BYTES) {
                throw new IOException("APK anormalement grand, annulé");
            }
            long downloaded = 0;
            byte[] buffer = new byte[64 * 1024];
            try (InputStream in = connection.getInputStream();
                 FileOutputStream out = new FileOutputStream(partial)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    downloaded += read;
                    if (downloaded > MAX_APK_BYTES) {
                        throw new IOException("APK anormalement grand, annulé");
                    }
                    if (progress != null) {
                        int percent = total > 0
                                ? (int) Math.min(100, downloaded * 100 / total) : -1;
                        progress.onProgress(percent, downloaded);
                    }
                }
                out.flush();
            }
        } catch (IOException e) {
            // Téléchargement interrompu : pas de fichier partiel conservé.
            //noinspection ResultOfMethodCallIgnored
            partial.delete();
            throw e;
        } finally {
            connection.disconnect();
        }

        if (!UpdateLogic.verifySha256(sha256(partial), info.sha256)) {
            //noinspection ResultOfMethodCallIgnored
            partial.delete();
            throw new IOException("Empreinte SHA-256 différente de celle publiée "
                    + "sur GitHub : installation annulée par sécurité.");
        }
        if (target.exists()) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        }
        if (!partial.renameTo(target)) {
            throw new IOException("Impossible de préparer le fichier d'installation");
        }
        return target;
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(30_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "Nota-Android");
        connection.setRequestProperty("Cache-Control", "no-cache");
        return connection;
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            try (InputStream in = new FileInputStream(file)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            return UpdateLogic.toHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 indisponible", e);
        }
    }
}
