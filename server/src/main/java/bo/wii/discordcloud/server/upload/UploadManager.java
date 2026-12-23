package bo.wii.discordcloud.server.upload;

import bo.wii.discordcloud.core.DiscordCloudCore;
import bo.wii.discordcloud.core.Logger;
import bo.wii.discordcloud.core.services.upload.UploadBotTask;
import bo.wii.discordcloud.core.services.upload.UploadProgressCallback;
import bo.wii.discordcloud.core.services.upload.UploadTask;
import bo.wii.discordcloud.core.utils.FileHelper;
import bo.wii.discordcloud.server.api.dto.UploadStatusDto;
import bo.wii.discordcloud.server.config.ServerConfig;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

public class UploadManager {

    private static final long FINISHED_UPLOAD_TTL_MS = 60 * 60 * 1000; // how long the status of a finished upload is kept

    private final Map<String, UploadStatus> uploads = new ConcurrentHashMap<>();
    private final Semaphore slots; // one slot = one file being received, queued or sent to Discord
    private long nextNumber = 0;
    private final ServerConfig config;

    // Single thread, so queued files are sent to Discord one by one
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "upload-worker");
        t.setDaemon(true);
        return t;
    });

    public UploadManager(ServerConfig config) {
        this.config = config;
        this.slots = new Semaphore(config.getMaxQueuedUploads());
    }

    /**
     * Reserves a place in the queue. Must be called before receiving the file, so the number
     * of files stored on disk is limited. If the file is not passed to {@link #enqueue},
     * the slot must be released with {@link #releaseSlot()}.
     *
     * @return false if the queue is full
     */
    public boolean tryReserveSlot() {
        return slots.tryAcquire();
    }

    public void releaseSlot() {
        slots.release();
    }

    /**
     * Adds a received file to the queue. The reserved slot is released when the upload is finished.
     *
     * @param id unique upload ID
     * @param tempFile the temporary file, the only one in its directory (the whole directory is deleted after upload)
     * @param destPath relative path inside filesDirectory where .dscl should be saved
     * @param uploadType "WEBHOOK" or "BOT"
     * @param chunkSizeMb chunk size in MB (used only for BOT mode)
     */
    public synchronized void enqueue(String id, File tempFile, String destPath, String uploadType, int chunkSizeMb) {
        uploads.values().removeIf(u -> u.isExpired(FINISHED_UPLOAD_TTL_MS));

        UploadStatus status = new UploadStatus(id, nextNumber++, tempFile.getName());
        uploads.put(id, status);
        executor.execute(() -> {
            try {
                status.start();
                doUpload(tempFile, destPath, uploadType, chunkSizeMb, status);
            } finally {
                FileHelper.deleteDirectory(tempFile.getParentFile());
                slots.release();
            }
        });
    }

    private void doUpload(File tempFile, String destPath, String uploadType, int chunkSizeMb, UploadStatus status) {
        try {
            UploadProgressCallback callback = new UploadProgressCallback() {
                @Override
                public void onLog(String msg) {
                    status.log(msg);
                    Logger.info(UploadManager.class, msg);
                }
                @Override
                public void onProgress(int cur, int total) {
                    status.setProgress(cur, total);
                }
                @Override
                public void onError(String msg) {
                    status.log("ERROR: " + msg);
                    Logger.error(UploadManager.class, msg);
                }
                @Override
                public void onComplete(String structFile) {
                    //status.log("Structure saved: " + structFile);
                }
            };

            boolean success;

            if (uploadType.equalsIgnoreCase("BOT")) {
                int chunkBytes = chunkSizeMb * DiscordCloudCore.MB_SCALAR;
                UploadBotTask task = new UploadBotTask(
                        tempFile,
                        config.getBotToken(),
                        config.getChannelId(),
                        chunkBytes,
                        callback,
                        config.getFilesDirectory(),
                        destPath);
                success = task.execute();
            } else {
                UploadTask task = new UploadTask(
                        tempFile,
                        config.getWebhook(),
                        DiscordCloudCore.CHUNK_FILE_SIZE,
                        callback,
                        config.getFilesDirectory(),
                        destPath);
                success = task.execute();
            }

            if (success) {
                moveStructureFile(tempFile.getName(), destPath, status);
                status.log("Upload completed successfully.");
                status.done();
                Logger.info(UploadManager.class, "Upload done: " + tempFile.getName());
            } else {
                status.fail("Upload failed.");
            }

        } catch (Throwable e) { // any uncaught error would leave the state as UPLOADING forever
            Logger.error(UploadManager.class, "Upload exception: " + e);
            status.fail(e.getMessage());
        }
    }

    private void moveStructureFile(String originalFileName, String destPath, UploadStatus status) throws IOException {
        File dsclSource = new File(originalFileName + FileHelper.STRUCTURE_EXTENSION);

        // Validate destPath is inside filesDirectory (prevent path traversal)
        File baseDir = new File(config.getFilesDirectory()).getCanonicalFile();
        File destDir;
        if (destPath == null || destPath.trim().isEmpty()) {
            destDir = baseDir;
        } else {
            destDir = new File(config.getFilesDirectory(), destPath).getCanonicalFile();
        }

        if (!destDir.toPath().startsWith(baseDir.toPath())) {
            throw new IOException("Invalid destination path: " + destPath);
        }

        destDir.mkdirs();
        File dsclDest = new File(destDir, originalFileName + FileHelper.STRUCTURE_EXTENSION);

        if (!dsclSource.exists()) {
            //FIXME: błąd kiedy wznawia się wysyłanie bo wtedy plik dscl jest w innym miejscu, na razie można ignorować
            throw new IOException("Structure file not found: " + dsclSource.getAbsolutePath());
        }

        Files.move(dsclSource.toPath(), dsclDest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        status.log("File .dscl saved in: " + dsclDest.getPath());
        Logger.info(UploadManager.class, "Moved .dscl to: " + dsclDest.getAbsolutePath());
    }

    /**
     * @return status of the upload, or null if there is no upload with this ID
     */
    public UploadStatusDto getStatusDto(String id) {
        UploadStatus status = id != null ? uploads.get(id) : null;
        if (status == null) {
            return null;
        }

        long uploadsAhead = uploads.values().stream().filter(u -> !u.isFinished() && u.isBefore(status)).count();
        return status.toDto((int) uploadsAhead);
    }

    public boolean hasWebhook() {
        String w = config.getWebhook();
        return w != null && !w.isBlank() && !w.equals("your_webhook");
    }

    public boolean hasBot() {
        String token = config.getBotToken();
        String channel = config.getChannelId();
        return token != null && !token.isBlank() && channel != null && !channel.isBlank();
    }
}

