package de.titus.simplyfile.controllers;

import de.titus.simplyfile.database.models.FileModel;
import de.titus.simplyfile.database.dtos.FileDTO;
import de.titus.simplyfile.storage.file.FileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/file")
public class FileController {

    private final FileService fileService;
    private static final Logger log = LoggerFactory.getLogger(FileController.class);

    public FileController(
            FileService fileService
    ) {
        this.fileService = fileService;
    }

    @PostMapping("upload")
    public ResponseEntity<FileDTO> upload(
            @AuthenticationPrincipal OidcUser user,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "tags", required = false) List<String> tags
    ) {
        return ResponseEntity.ok(fileService.upload(file, tags, user));
    }

    @GetMapping("list")
    public ResponseEntity<List<FileDTO>> list(@AuthenticationPrincipal OidcUser user) {
        return ResponseEntity.ok(
                fileService.getAll()
                        .stream()
                        // Files uploaded before owners existed have no owner email
                        .filter(file -> file.getOwner() != null
                                && file.getOwner().getId().equals(user.getSubject()))
                        .map(FileDTO::new)
                        .toList()
        );
    }

    @DeleteMapping("{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) throws IOException {
        fileService.delete(fileService.get(id));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("{id}/download")
    public ResponseEntity<Resource> download(@PathVariable("id") UUID id) throws IOException {

        FileModel file = fileService.get(id);
        Resource resource = fileService.download(file);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.getName() + "\""
                )
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }
}
