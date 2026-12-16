package vantage.remote;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import vantage.Vantage;
import vantage.config.Settings;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

/**
 * Reads and saves files in the Vantage repo with the owner's GitHub token, for the Staff page. The token lives only in
 * config/vantage/owner-token.txt on the owner's own PC and is only ever sent to api.github.com. Without a token
 * that can push to the repo, nothing can be saved: forks and other players can't change what everyone sees.
 */
public final class GitHubFiles {
    private GitHubFiles() {}

    private static final String API = "https://api.github.com/repos/" + Updater.REPO + "/contents/";
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** A file as GitHub has it: its JSON and the sha needed to save over it (null when it doesn't exist yet). */
    public record Loaded(JsonObject json, String sha) {}

    private static Path tokenFile() { return Settings.dir().resolve("owner-token.txt"); }

    public static boolean hasToken() { return token() != null; }

    static String token() {
        try {
            Path f = tokenFile();
            if (!Files.isRegularFile(f)) return null;
            String t = Files.readString(f).trim();
            return t.isEmpty() ? null : t;
        } catch (Exception e) {
            return null;
        }
    }

    /** Saves the token (from the clipboard on the Staff page). Only you can read the file where the system allows it. */
    public static void saveToken(String t) throws Exception {
        Files.createDirectories(Settings.dir());
        Path f = tokenFile();
        Files.writeString(f, t.trim());
        try {
            Files.setPosixFilePermissions(f, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) { // Windows: the file is in your own user folder
        }
    }

    public static void forgetToken() throws Exception {
        Files.deleteIfExists(tokenFile());
    }

    private static HttpClient http() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    private static HttpRequest.Builder req(String path) {
        String t = token();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API + path + "?ref=main")).timeout(Duration.ofSeconds(20))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28").header("User-Agent", "Vantage");
        // the repo is public, so loading works without a token (to look around); saving needs one
        if (t != null) b.header("Authorization", "Bearer " + t);
        return b;
    }

    /** A text file as GitHub has it, and its sha (null text and sha when it doesn't exist). */
    public record Text(String text, String sha) {}

    /** Reads a file from main. A missing file comes back with null text and sha. */
    public static Text loadText(String path) throws Exception {
        HttpResponse<String> res = http().send(req(path).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 404) return new Text(null, null);
        if (res.statusCode() == 401) throw new IllegalStateException("GitHub didn't accept the token");
        if (res.statusCode() != 200) throw new IllegalStateException("GitHub said " + res.statusCode());
        JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
        String content = new String(Base64.getMimeDecoder().decode(o.get("content").getAsString()), StandardCharsets.UTF_8);
        return new Text(content, o.get("sha").getAsString());
    }

    /** Reads a JSON file from main. A missing file comes back empty, with no sha. */
    public static Loaded load(String path) throws Exception {
        Text t = loadText(path);
        if (t.text() == null) return new Loaded(new JsonObject(), null);
        JsonElement j = JsonParser.parseString(t.text());
        return new Loaded(j.isJsonObject() ? j.getAsJsonObject() : new JsonObject(), t.sha());
    }

    /** Commits a JSON file to main. Returns the new sha. */
    public static String save(String path, JsonObject json, String sha, String message) throws Exception {
        return saveText(path, PRETTY.toJson(json) + "\n", sha, message);
    }

    /** Commits a text file to main (sha null for a new file). Returns the new sha. */
    public static String saveText(String path, String text, String sha, String message) throws Exception {
        if (token() == null) throw new IllegalStateException("paste a GitHub token first");
        JsonObject body = new JsonObject();
        body.addProperty("message", message);
        body.addProperty("branch", "main");
        body.addProperty("content", Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)));
        if (sha != null) body.addProperty("sha", sha);
        HttpResponse<String> res = http().send(req(path).PUT(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 409) throw new IllegalStateException("the file changed on GitHub since it was loaded; press Reload");
        if (res.statusCode() == 401) throw new IllegalStateException("GitHub didn't accept the token");
        if (res.statusCode() == 403 || res.statusCode() == 404) throw new IllegalStateException("the token can't write to " + Updater.REPO);
        if (res.statusCode() != 200 && res.statusCode() != 201) throw new IllegalStateException("GitHub said " + res.statusCode());
        Vantage.LOG.info("Saved {} to {}", path, Updater.REPO);
        return JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("content").get("sha").getAsString();
    }

    /**
     * Starts the repo's release workflow on main (Actions > release), which builds every Minecraft version and
     * publishes them as one release. The token needs Actions: Read and write for this.
     */
    public static void startRelease() throws Exception {
        String t = token();
        if (t == null) throw new IllegalStateException("paste a GitHub token first");
        HttpRequest r = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + Updater.REPO + "/actions/workflows/release.yml/dispatches"))
                .timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + t)
                .header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28").header("User-Agent", "Vantage")
                .POST(HttpRequest.BodyPublishers.ofString("{\"ref\":\"main\",\"inputs\":{\"mc\":\"all\"}}")).build();
        HttpResponse<String> res = http().send(r, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 403 || res.statusCode() == 404)
            throw new IllegalStateException("the token can't start Actions: give it Actions: Read and write on " + Updater.REPO);
        if (res.statusCode() == 401) throw new IllegalStateException("GitHub didn't accept the token");
        if (res.statusCode() != 204) throw new IllegalStateException("GitHub said " + res.statusCode());
        Vantage.LOG.info("Started the release workflow on {}", Updater.REPO);
    }
}
