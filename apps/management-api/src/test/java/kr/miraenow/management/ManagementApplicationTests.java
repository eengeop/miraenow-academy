package kr.miraenow.management;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties={"spring.config.import=", "miraenow.slack.commands-enabled=false"})
class ManagementApplicationTests {

    @TempDir static Path directory;
    @DynamicPropertySource
    static void isolatedStorage(DynamicPropertyRegistry properties){properties.add("miraenow.data-dir",()->directory.toString());}

	@Test
	void contextLoads() {
	}

}
