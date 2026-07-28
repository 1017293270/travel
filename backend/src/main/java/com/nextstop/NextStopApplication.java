package com.nextstop;

import com.nextstop.config.AppProperties;
import com.nextstop.config.AiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
@EnableConfigurationProperties({AppProperties.class, AiProperties.class})
public class NextStopApplication {
    public static void main(String[] args) {
        SpringApplication.run(NextStopApplication.class, args);
    }
}
