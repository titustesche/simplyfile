package de.titus.simplyfile.security;

import de.titus.simplyfile.database.UserRepository;
import de.titus.simplyfile.database.models.UserModel;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

@Service
public class ProvisioningOidcUserService extends OidcUserService {
    private static final String ROLES = "https://t-ecosys/roles";
    private final UserRepository userRepository;

    public ProvisioningOidcUserService(UserRepository userRepository) { this.userRepository = userRepository; }

    @Override
    public OidcUser loadUser(@NonNull OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);
        if (!userRepository.existsById(Objects.requireNonNull(oidcUser.getSubject()))) {
            userRepository.save(new UserModel(oidcUser.getSubject(), oidcUser.getFullName(), oidcUser.getEmail()));
        }

        var authorities = new HashSet<GrantedAuthority>(oidcUser.getAuthorities());
        List<String> roles = oidcUser.getIdToken().getClaimAsStringList(ROLES);
        if (roles != null) {
            roles.forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
        }
        return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo());
    }
}
