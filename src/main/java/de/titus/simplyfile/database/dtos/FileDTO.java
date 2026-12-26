package de.titus.simplyfile.database.dtos;

import de.titus.simplyfile.database.models.FileModel;

import java.util.List;
import java.util.UUID;

public record FileDTO(
        UUID id,
        String filename,
        String sha256,
        String path,
        String type,
        Long size,
        UserDTO owner,
        List<UserDTO> sharedWith
) {
    public FileDTO(UUID id, String name, String path, long size) {
        this(id, name, null, path, null, size, null, null);
    }

    public FileDTO(FileModel model) {
        this(model.getId(), model.getName(), model.getSha256(), model.getPath(), model.getType(), model.getSize(), model.toDTO().getOwner(), model.toDTO().getSharedWith());
    }

    public UserDTO getOwner() {
        return owner;
    }

    public List<UserDTO> getSharedWith() {
        return sharedWith;
    }
}
