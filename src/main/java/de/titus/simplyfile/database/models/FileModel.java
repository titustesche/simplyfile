package de.titus.simplyfile.database.models;

import de.titus.simplyfile.database.dtos.FileDTO;
import de.titus.simplyfile.database.dtos.UserDTO;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FileModel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Setter
    private String name;

    @Setter
    private String sha256;

    @Setter
    private String path;

    @Setter
    private String type;

    @Setter
    private Long size;

    private List<String> tags;

    @ManyToOne
    private UserModel owner;

    @ManyToMany
    private List<UserModel> sharedWith;

    public FileModel(
            String name,
            String sha256,
            String path,
            String type,
            Long size,
            List<String> tags,
            UserModel owner
    ) {
        this.name = name;
        this.sha256 = sha256;
        this.path = path;
        this.type = type;
        this.size = size;
        this.tags = tags;
        this.owner = owner;
        this.sharedWith = new ArrayList<>();
    }

    public FileModel(
            String name,
            String sha256,
            String path,
            String type,
            Long size
    ) {
        this(name, sha256, path, type, size, new ArrayList<>(), null);
    }

    public FileDTO toDTO() {
        return new FileDTO(
                this.id,
                this.name,
                this.sha256,
                this.path,
                this.type,
                this.size,
                this.owner.toDTO(),
                this.sharedWith
                    .stream()
                    .map(UserModel::toDTO)
                    .collect(Collectors.toList())
        );
    }
}
