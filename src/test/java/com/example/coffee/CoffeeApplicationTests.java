package com.example.coffee;

import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class CoffeeApplicationTests {

    @Test
    void contextLoads() {
    }

}
