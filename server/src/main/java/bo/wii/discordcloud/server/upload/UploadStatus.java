package bo.wii.discordcloud.server.upload;

import bo.wii.discordcloud.server.api.dto.UploadStatusDto;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

class UploadStatus {

    enum State {
        QUEUED,
        UPLOADING,
        DONE,
        ERROR
    }

    private final String id;
    private final long number; // order in the queue
    private final String fileName;
    private final List<String> logs = new CopyOnWriteArrayList<>();
    private volatile State state = State.QUEUED;
    private volatile int currentPart;
    private volatile int totalParts;
    private volatile String error;
    private volatile long finishedAt;

    UploadStatus(String id, long number, String fileName) {
        this.id = id;
        this.number = number;
        this.fileName = fileName;
    }

    void start() {
        state = State.UPLOADING;
    }

    void setProgress(int currentPart, int totalParts) {
        this.currentPart = currentPart;
        this.totalParts = totalParts;
    }

    void log(String msg) {
        logs.add(msg);
    }

    void done() {
        finish(State.DONE);
    }

    void fail(String error) {
        this.error = error;
        finish(State.ERROR);
    }

    private void finish(State finalState) {
        finishedAt = System.currentTimeMillis(); // must be set before the state
        state = finalState;
    }

    boolean isFinished() {
        return state == State.DONE || state == State.ERROR;
    }

    /**
     * @return true if the upload finished more than ttlMs milliseconds ago
     */
    boolean isExpired(long ttlMs) {
        return isFinished() && System.currentTimeMillis() - finishedAt > ttlMs;
    }

    boolean isBefore(UploadStatus other) {
        return number < other.number;
    }

    UploadStatusDto toDto(int uploadsAhead) {
        UploadStatusDto dto = new UploadStatusDto();
        dto.id = id;
        dto.state = state.name().toLowerCase(); // read first, so a finished upload always has complete logs
        dto.fileName = fileName;
        dto.uploadsAhead = uploadsAhead;
        dto.currentPart = currentPart;
        dto.totalParts = totalParts;
        dto.logs = new ArrayList<>(logs);
        dto.error = error;
        return dto;
    }
}
