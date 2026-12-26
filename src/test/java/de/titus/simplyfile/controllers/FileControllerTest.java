package de.titus.simplyfile.controllers;

import de.titus.simplyfile.database.models.FileModel;
import de.titus.simplyfile.database.models.UserModel;
import de.titus.simplyfile.database.dtos.FileDTO;
import de.titus.simplyfile.storage.file.FileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FileControllerTest {

    private static final String SUBJECT = "auth0|max";
    private static final String EMAIL = "max@mustermann.de";
    private static final String NAME = "Max";
    private static final UserModel OWNER = new UserModel(SUBJECT, NAME, EMAIL);
    private static final UserModel OTHER_USER = new UserModel("auth0|erika", "Erika", "erika@mustermann.de");

    private FileService fileService;
    private OidcUser user;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        fileService = mock(FileService.class);
        FileController controller = new FileController(fileService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        user = mock(OidcUser.class);
        when(user.getSubject()).thenReturn(SUBJECT);
        when(user.getEmail()).thenReturn(EMAIL);
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(user, null));
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadReturnsFileDto() throws Exception {
        UUID id = UUID.randomUUID();
        FileDTO dto = new FileDTO(id, "hello.txt", "sha", "storage-key", "text/plain", 11L, OWNER.toDTO(), null);

        when(fileService.upload(any(MultipartFile.class), eq(List.of("docs", "draft")), eq(user))).thenReturn(dto);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "hello.txt",
                "text/plain",
                "hello world".getBytes()
        );

        mockMvc.perform(multipart("/file/upload").file(file).param("tags", "docs", "draft"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.filename").value("hello.txt"))
                .andExpect(jsonPath("$.sha256").value("sha"))
                .andExpect(jsonPath("$.path").value("storage-key"))
                .andExpect(jsonPath("$.type").value("text/plain"))
                .andExpect(jsonPath("$.size").value(11))
                .andExpect(jsonPath("$.owner.email").value(EMAIL));
    }

    // The frontend and the CI workflow upload without tags
    @Test
    void uploadWithoutTagsIsAccepted() throws Exception {
        FileDTO dto = new FileDTO(UUID.randomUUID(), "hello.txt", "sha", "storage-key", "text/plain", 11L, OWNER.toDTO(), null);

        when(fileService.upload(any(MultipartFile.class), any(), eq(user))).thenReturn(dto);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "hello.txt",
                "text/plain",
                "hello world".getBytes()
        );

        mockMvc.perform(multipart("/file/upload").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename").value("hello.txt"));
    }

    @Test
    void uploadWithoutFilePartIsRejected() throws Exception {
        mockMvc.perform(multipart("/file/upload").param("tags", "docs"))
                .andExpect(status().isBadRequest());

        verify(fileService, never()).upload(any(), any(), any());
    }

    @Test
    void downloadReturnsFileContent() throws Exception {
        UUID id = UUID.randomUUID();
        FileModel model = new FileModel("hello.txt", "sha", "storage-key", "text/plain", 11L);

        when(fileService.get(id)).thenReturn(model);
        when(fileService.download(model)).thenReturn(new ByteArrayResource("hello world".getBytes()));

        mockMvc.perform(get("/file/{id}/download", id))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"hello.txt\""
                ))
                .andExpect(content().contentType("application/octet-stream"))
                .andExpect(content().bytes("hello world".getBytes()));
    }

    @Test
    void listReturnsOnlyFilesOfTheUser() throws Exception {
        when(fileService.getAll()).thenReturn(List.of(
                new FileModel("report.pdf", "abc", "storage-key", "application/pdf", 1024L, List.of(), OWNER),
                new FileModel("other.pdf", "def", "other-key", "application/pdf", 1L, List.of(), OTHER_USER),
                new FileModel("legacy.pdf", "ghi", "legacy-key", "application/pdf", 1L, List.of(), null)
        ));

        mockMvc.perform(get("/file/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].filename").value("report.pdf"))
                .andExpect(jsonPath("$[0].sha256").value("abc"))
                .andExpect(jsonPath("$[0].type").value("application/pdf"))
                .andExpect(jsonPath("$[0].size").value(1024));
    }

    @Test
    void listWithoutFilesReturnsEmptyArray() throws Exception {
        when(fileService.getAll()).thenReturn(List.of());

        mockMvc.perform(get("/file/list"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void invalidFileIdIsRejected() throws Exception {
        mockMvc.perform(get("/file/{id}/download", "not-a-uuid"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/file/{id}", "not-a-uuid"))
                .andExpect(status().isBadRequest());

        verify(fileService, never()).get(any());
    }

    @Test
    void deleteRemovesFile() throws Exception {
        UUID id = UUID.randomUUID();
        FileModel model = new FileModel("hello.txt", "sha", "storage-key", "text/plain", 11L);

        when(fileService.get(id)).thenReturn(model);

        mockMvc.perform(delete("/file/{id}", id))
                .andExpect(status().isNoContent());

        verify(fileService).delete(model);
    }
}
