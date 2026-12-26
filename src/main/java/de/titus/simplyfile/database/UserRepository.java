package de.titus.simplyfile.database;

import de.titus.simplyfile.database.models.UserModel;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserModel, String> {
}
