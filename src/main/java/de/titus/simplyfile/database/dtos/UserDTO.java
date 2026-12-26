package de.titus.simplyfile.database.dtos;

public record UserDTO(
        String id,
        String name,
        String email
) {
    public UserDTO toDTO() {
        return new UserDTO(this.id, this.name, this.email);
    }
}
