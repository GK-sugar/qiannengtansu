package com.qnct;

import com.qnct.config.DatabaseExistenceInitializer;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.qnct.mapper")
@EnableAsync
@EnableScheduling
public class QnctApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(QnctApplication.class);
        app.addInitializers(new DatabaseExistenceInitializer());
        app.run(args);
    }
}
