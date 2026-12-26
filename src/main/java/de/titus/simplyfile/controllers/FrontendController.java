package de.titus.simplyfile.controllers;

import de.titus.simplyfile.database.UserRepository;
import de.titus.simplyfile.database.dtos.UserDTO;
import de.titus.simplyfile.database.models.UserModel;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.ModelAndView;

import java.util.UUID;

/**
 * Serves the single page frontend (static/index.html). The frontend reads the
 * selected file from the path, so shared links like /file/{id} keep working.
 */
@Controller
public class FrontendController {

    private final UserRepository userRepository;

    public FrontendController(
            UserRepository userRepository
    ) {
        this.userRepository = userRepository;
    }

    @GetMapping({"/", "/file/{id}"})
    public String app(@PathVariable(value = "id", required = false) UUID id) {
        return "forward:/index.html";
    }

    @GetMapping({"/files", "/upload"})
    public String legacyPages() {
        return "redirect:/";
    }

    @GetMapping("/headertest")
    public String headertest(
            @AuthenticationPrincipal OidcUser user,
            Model model
    ) {
        UserDTO userDto = userRepository.findById(user.getSubject())
                .orElseThrow(() -> new IllegalArgumentException("User not found"))
                .toDTO();
        model.addAttribute("user", userDto.toDTO());
        return "headertest";
    }
}
