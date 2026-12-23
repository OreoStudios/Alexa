package fr.elias.alexa;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.modulith.core.ApplicationModules;

@SpringBootTest
class AlexaApplicationTests {
    @Test
    void contextLoads() {}

    @Test
    void moduleBoundariesAreValid() {
        ApplicationModules.of(AlexaApplication.class).verify();
    }
}
