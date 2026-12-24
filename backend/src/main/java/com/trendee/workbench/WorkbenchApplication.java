package com.trendee.workbench;

import com.trendee.workbench.config.AppProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

// Spring Boot 启动类。默认 dev profile，SQL 走 MyBatis XML，表结构由 Flyway 管理。
@SpringBootApplication
@MapperScan("com.trendee.workbench.mapper")
@EnableConfigurationProperties(AppProperties.class)
public class WorkbenchApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkbenchApplication.class, args);
    }
}
