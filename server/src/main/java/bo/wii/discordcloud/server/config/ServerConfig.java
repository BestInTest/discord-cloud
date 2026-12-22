package bo.wii.discordcloud.server.config;

import org.bspfsystems.yamlconfiguration.configuration.InvalidConfigurationException;
import org.bspfsystems.yamlconfiguration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

public class ServerConfig {

    private String host;
    private int port;
    private boolean ssl;
    private String keystoreFilePath;
    private String keystorePassword;
    private String keystoreAlias;
    private String webhook;
    private String botToken;
    private String channelId;
    private int uploadChunkSizeMb;
    private int maxUploadSizeMb;
    private int maxQueuedUploads;
    private boolean prefetchEnabled;
    private boolean requireToken;
    private int sessionDurationSeconds;
    private String tokenFile;
    private String filesDirectory;
    private String cacheDirectory;
    private int loginRateLimitMaxFailures;
    private int loginRateLimitWindowSeconds;
    private boolean autoRemoveDownloadedFiles;
    private boolean chunkCacheEnabled;
    private int chunkCacheMaxSizeMb;
    private int chunkCacheTtlMinutes;

    public ServerConfig(String configFile) throws IOException, InvalidConfigurationException {
        File file = new File(configFile);
        if (!file.exists()) {
            createDefaultConfig(file);
        }
        loadConfig(file);
        createRequiredDirectories();
    }

    private void loadConfig(File f) throws IOException, InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.load(f);

        host = config.getString("host", "0.0.0.0");
        port = config.getInt("port", 26025);
        ssl = getStrictBoolean(config, "ssl", false);
        keystoreFilePath = config.getString("keystoreFilePath", "path/to/keystore.p12");
        keystorePassword = config.getString("keystorePassword", "your_keystore_password");
        keystoreAlias = config.getString("alias", "cert");
        webhook = config.getString("webhook", "");
        botToken = config.getString("botToken", "");
        channelId = config.getString("channelId", "");
        uploadChunkSizeMb = config.getInt("uploadChunkSizeMb", 20);
        maxUploadSizeMb = getPositiveInt(config, "maxUploadSizeMb", 8192);
        maxQueuedUploads = getPositiveInt(config, "maxQueuedUploads", 10);
        prefetchEnabled = config.getBoolean("prefetch", true);
        requireToken = getStrictBoolean(config, "requireToken", false);
        sessionDurationSeconds = config.getInt("sessionDurationSeconds", 43200);
        tokenFile = config.getString("tokenFile", "access-tokens.json");
        filesDirectory = config.getString("filesDirectory", "files");
        cacheDirectory = config.getString("cacheDirectory", ".server-cache");
        loginRateLimitMaxFailures = config.getInt("loginRateLimitMaxFailures", 10);
        loginRateLimitWindowSeconds = config.getInt("loginRateLimitWindowSeconds", 600);
        autoRemoveDownloadedFiles = config.getBoolean("autoRemoveDownloadedFiles", true);
        chunkCacheEnabled = config.getBoolean("chunkCache.enabled", false);
        chunkCacheMaxSizeMb = config.getInt("chunkCache.maxSizeMb", 256);
        chunkCacheTtlMinutes = config.getInt("chunkCache.ttlMinutes", 30);
    }

    /**
     * Unlike {@link YamlConfiguration#getBoolean(String, boolean)}, does not silently return
     * the default when the value has a wrong type (for example "true" in quotes is a string).
     */
    private static boolean getStrictBoolean(YamlConfiguration config, String key, boolean def) throws InvalidConfigurationException {
        Object value = config.get(key);
        if (value == null) {
            return def;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        throw new InvalidConfigurationException("'" + key + "' must be true or false (without quotes), but was: \"" + value + "\"");
    }

    private static int getPositiveInt(YamlConfiguration config, String key, int def) throws InvalidConfigurationException {
        int value = config.getInt(key, def);
        if (value <= 0) {
            throw new InvalidConfigurationException("'" + key + "' must be greater than 0, but was: " + value);
        }
        return value;
    }

    private void createDefaultConfig(File f) {
        YamlConfiguration config = new YamlConfiguration();

        config.set("host", "0.0.0.0");
        config.setComments("host", Arrays.asList("Bind address. Use 127.0.0.1 to expose the server only locally.", "Default: 0.0.0.0"));

        config.set("port", 26025);
        config.setComments("port", Arrays.asList("", "Port for the HTTP server.", "Default: 26025"));

        config.set("ssl", false);
        config.setComments("ssl", Arrays.asList("", "Enable HTTPS.", "Default: false"));
        config.set("keystoreFilePath", "path/to/keystore.p12");
        config.setComments("keystoreFilePath", Arrays.asList("Path to a PKCS12 (.p12) or JKS keystore used when ssl=true."));
        config.set("keystorePassword", "your_keystore_password");
        config.set("alias", "cert");
        config.setComments("alias", Arrays.asList("Preferred certificate alias when the keystore contains multiple entries."));

        config.set("webhook", "");
        config.setComments("webhook", Arrays.asList("", "Webhook URL used to refresh links for files uploaded in WEBHOOK mode.", "Can be left empty if you only serve BOT-mode files."));

        config.set("botToken", "");
        config.setComments("botToken", Arrays.asList("", "Discord bot token used to refresh links for files uploaded in BOT mode.", "Can be left empty if you only serve WEBHOOK-mode files."));

        config.set("channelId", "");
        config.setComments("channelId", Arrays.asList("", "Discord channel ID used for bot-mode uploads via the web interface.",
                "Required when uploading files using the BOT method.",
                "Enable Developer Mode in Discord, right-click channel -> Copy ID"));

        config.set("uploadChunkSizeMb", 20);
        config.setComments("uploadChunkSizeMb", Arrays.asList("", "Default chunk size in MB used for bot-mode uploads via the web interface.",
                "Does not apply to webhook uploads.",
                "Free/Non-Nitro: 20 MB",
                "Server Boost Level 2: 50 MB",
                "Server Boost Level 3: 100 MB",
                "Default: 20"));

        config.set("maxUploadSizeMb", 8192);
        config.setComments("maxUploadSizeMb", Arrays.asList("", "Maximum size (in MB) of a single file uploaded via the web interface.",
                "Default: 8192 (8 GB)"));

        config.set("maxQueuedUploads", 10);
        config.setComments("maxQueuedUploads", Arrays.asList("", "Maximum number of files that can be uploaded to the server and wait for sending to Discord at the same time.",
                "Files are sent to Discord one by one. New uploads are rejected when the queue is full.",
                "Queued files are stored in 'cacheDirectory' and can take up to maxQueuedUploads * maxUploadSizeMb of disk space.",
                "Default: 10"));

        config.set("prefetch", true);
        config.setComments("prefetch", Arrays.asList("", "Enable part prefetching for faster sequential streaming.", "Default: true"));

        config.set("requireToken", false);
        config.setComments("requireToken", Arrays.asList("", "Require a valid access token or authenticated browser session for API and file routes.", "Start server with '--help' option to see more details", "Default: false"));

        config.set("sessionDurationSeconds", 43200);
        config.setComments("sessionDurationSeconds", Arrays.asList("", "Lifetime of browser sessions created by /api/auth.", "Default: 43200 (12 hours)"));

        config.set("tokenFile", "access-tokens.json");
        config.setComments("tokenFile", Arrays.asList("", "JSON file used for storing hashed access tokens."));

        config.set("filesDirectory", "files");
        config.setComments("filesDirectory", Arrays.asList("", "Directory containing .dscl structure files."));

        config.set("cacheDirectory", ".server-cache");
        config.setComments("cacheDirectory", Arrays.asList("", "Directory for storing temporarily downloaded file chunks."));

        config.set("loginRateLimitMaxFailures", 10);
        config.setComments("loginRateLimitMaxFailures", Arrays.asList("", "Maximum number of failed login attempts before blocking an IP."));

        config.set("loginRateLimitWindowSeconds", 600);
        config.setComments("loginRateLimitWindowSeconds", Arrays.asList("Time window (in seconds) for counting failures."));

        config.set("autoRemoveDownloadedFiles", true);
        config.setComments("autoRemoveDownloadedFiles", Arrays.asList("", "Delete temporary downloaded chunks after sending them to the client.", "Default: true"));

        config.set("chunkCache.enabled", true);
        config.setComments("chunkCache", Arrays.asList(
                "",
                "Keeps frequently downloaded chunks on disk to avoid re-fetching them from Discord.",
                "Chunks are retained based on how often they are accessed.",
                "When enabled, autoRemoveDownloadedFiles is overridden and cache manages chunk lifecycle.",
                "Default: true"));

        config.set("chunkCache.maxSizeMb", 256);
        config.setComments("chunkCache.maxSizeMb", Arrays.asList(
                "Maximum total disk space (in MB) that all cached chunks may occupy.",
                "When exceeded, the least recently used chunks are removed first.",
                "Default: 256"));

        config.set("chunkCache.ttlMinutes", 30);
        config.setComments("chunkCache.ttlMinutes", Arrays.asList(
                "How many minutes of inactivity before a chunk is considered stale and deleted.",
                "The timer resets every time the chunk is served to a client.",
                "Set to 0 to disable TTL cleanup (chunks are only removed when the size limit is hit).",
                "Default: 30"));

        try {
            config.save(f);
        } catch (IOException e) {
            System.err.println("[ServerConfig] Failed to save default config: " + e.getMessage());
        }
    }

    private void createRequiredDirectories() {
        File filesDir = new File(filesDirectory);
        if (!filesDir.exists()) {
            filesDir.mkdirs();
        }
        File cacheDir = new File(cacheDirectory);
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
    }

    public void setHost(String host) {
        this.host = host;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public void setSsl(boolean ssl) {
        this.ssl = ssl;
    }

    public void setWebhook(String webhook) {
        this.webhook = webhook;
    }

    public void setPrefetchEnabled(boolean prefetchEnabled) {
        this.prefetchEnabled = prefetchEnabled;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public boolean isSsl() {
        return ssl;
    }

    public String getKeystoreFilePath() {
        return keystoreFilePath;
    }

    public String getKeystorePassword() {
        return keystorePassword;
    }

    public String getKeystoreAlias() {
        return keystoreAlias;
    }

    public String getWebhook() {
        return webhook;
    }

    public String getBotToken() {
        return botToken;
    }

    public String getChannelId() {
        return channelId;
    }

    public int getUploadChunkSizeMb() {
        return uploadChunkSizeMb;
    }

    public int getMaxQueuedUploads() {
        return maxQueuedUploads;
    }

    public int getMaxUploadSizeMb() {
        return maxUploadSizeMb;
    }

    public long getMaxUploadSizeBytes() {
        return maxUploadSizeMb * 1024L * 1024L;
    }

    /**
     * Max file size + 1 MB for other form fields and headers
     */
    public long getMaxUploadRequestSizeBytes() {
        return getMaxUploadSizeBytes() + 1024L * 1024L;
    }

    public boolean isPrefetchEnabled() {
        return prefetchEnabled;
    }

    public boolean isRequireToken() {
        return requireToken;
    }

    public int getSessionDurationSeconds() {
        return sessionDurationSeconds;
    }

    public String getTokenFile() {
        return tokenFile;
    }

    public String getFilesDirectory() {
        return filesDirectory;
    }

    public String getCacheDirectory() {
        return cacheDirectory;
    }

    public int getLoginRateLimitMaxFailures() {
        return loginRateLimitMaxFailures;
    }

    public int getLoginRateLimitWindowSeconds() {
        return loginRateLimitWindowSeconds;
    }

    public boolean isAutoRemoveDownloadedFiles() {
        return autoRemoveDownloadedFiles;
    }

    public boolean isChunkCacheEnabled() {
        return chunkCacheEnabled;
    }

    public int getChunkCacheMaxSizeMb() {
        return chunkCacheMaxSizeMb;
    }

    public int getChunkCacheTtlMinutes() {
        return chunkCacheTtlMinutes;
    }
}
