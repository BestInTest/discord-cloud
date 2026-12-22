package bo.wii.discordcloud.server.api.dto;

import java.util.List;

public class UploadStatusDto {
    public String id;
    public String state; // queued, uploading, done, error
    public int uploadsAhead; // unfinished uploads before this one in the queue
    public String fileName;
    public int currentPart;
    public int totalParts;
    public List<String> logs;
    public String error;
}

