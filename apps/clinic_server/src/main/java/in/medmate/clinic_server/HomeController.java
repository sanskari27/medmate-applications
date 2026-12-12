package in.medmate.clinic_server;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HomeController {
    @GetMapping("/")
    public HomeBody home() {
        return new HomeBody("clinic-server");
    }

    public record HomeBody(String name) {}
}
