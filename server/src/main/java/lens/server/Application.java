package lens.server;

import lens.GrokClient;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class Application {
    @Bean
    GrokClient grokClient() {
        return GrokClient.fromEnvironment();
    }

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}


