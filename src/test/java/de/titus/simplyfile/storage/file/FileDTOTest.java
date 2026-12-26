package de.titus.simplyfile.storage.file;

import de.titus.simplyfile.database.dtos.FileDTO;
import de.titus.simplyfile.database.models.FileModel;
import de.titus.simplyfile.database.models.UserModel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FileDTOTest {

    private final UserModel owner = new UserModel("auth0|max", "Max", "max@mustermann.de");

    @Test
    void dtoFromModelCopiesAllFields() {
        FileModel model = new FileModel(
                "hello.txt", "sha", "storage-key", "text/plain", 11L, List.of(), owner
        );

        FileDTO dto = new FileDTO(model);

        assertNull(dto.id());
        assertEquals("hello.txt", dto.filename());
        assertEquals("sha", dto.sha256());
        assertEquals("storage-key", dto.path());
        assertEquals("text/plain", dto.type());
        assertEquals(11L, dto.size());
        assertEquals(owner.toDTO(), dto.owner());
        assertEquals(dto, model.toDTO());
    }

    @Test
    void modelWithoutTagsHasEmptyTags() {
        FileModel model = new FileModel("hello.txt", "sha", "storage-key", "text/plain", 11L);

        assertEquals(List.of(), model.getTags());
    }

    @Test
    void modelKeepsGivenTags() {
        FileModel model = new FileModel(
                "hello.txt", "sha", "storage-key", "text/plain", 11L, List.of("docs", "draft"), owner
        );

        assertEquals(List.of("docs", "draft"), model.getTags());
    }
}
