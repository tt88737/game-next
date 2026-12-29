package com.gamenext;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.gamenext")
@MapperScan("com.gamenext.**.mapper")
@EnableScheduling
public class GameNextApplication {

    public static void main(String[] args) {
        SpringApplication.run(GameNextApplication.class, args);
    }
}
