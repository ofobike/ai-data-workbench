package com.trendee.workbench;

import com.trendee.workbench.config.AppProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * AI 数据采集与分析工作台后端启动类。
 * 默认激活 dev profile，数据库/日志级别等环境配置由 application-{profile}.yml（dev/prod）提供。
 * SQL 由 MyBatis Mapper XML 执行，表结构由 Flyway 迁移脚本管理。
 */
@SpringBootApplication
@MapperScan("com.trendee.workbench.mapper")
@EnableConfigurationProperties(AppProperties.class)
public class WorkbenchApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkbenchApplication.class, args);
    }
}
