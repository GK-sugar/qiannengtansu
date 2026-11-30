package com.qnct;

import com.qnct.config.DatabaseExistenceInitializer;
import com.qnct.config.DemoDatabasePreparer;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Arrays;

@SpringBootApplication
@MapperScan("com.qnct.mapper")
@EnableAsync
@EnableScheduling
public class QnctApplication {

    private static boolean demoRequested;

    public static boolean isDemoRequested() {
        return demoRequested;
    }

    public static void main(String[] args) {
        boolean demo = Arrays.asList(args).contains("-demo");
        String[] springArgs = demo
                ? Arrays.stream(args).filter(arg -> !"-demo".equals(arg)).toArray(String[]::new)
                : args;
        SpringApplication app = new SpringApplication(QnctApplication.class);
        if (demo) {
            rejectConflictingProfiles(springArgs);
            demoRequested = true;
            System.setProperty("spring.profiles.active", "demo");
            app.addInitializers(new DemoDatabasePreparer());
        } else {
            app.addInitializers(new DatabaseExistenceInitializer());
        }
        app.run(springArgs);
    }

    private static void rejectConflictingProfiles(String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--spring.profiles.active=")) {
                String profiles = arg.substring("--spring.profiles.active=".length());
                if (!"demo".equals(profiles)) {
                    throw new IllegalStateException("-demo cannot be combined with profile " + profiles);
                }
            }
        }
        String environmentProfiles = System.getenv("SPRING_PROFILES_ACTIVE");
        if (environmentProfiles != null && !environmentProfiles.isBlank() && !"demo".equals(environmentProfiles)) {
            throw new IllegalStateException("-demo cannot be combined with SPRING_PROFILES_ACTIVE=" + environmentProfiles);
        }
    }
}
