package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.QueryLogger;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class TaskTrackerSpringApplication {
    private static final Logger SQL_LOG = LoggerFactory.getLogger("dev.drizzql.sql");

    public static void main(String[] args) {
        SpringApplication.run(TaskTrackerSpringApplication.class, args);
    }

    @Bean
    QueryLogger queryLogger() {
        return QueryLogger.onCompletion(metrics -> {
            if (SQL_LOG.isInfoEnabled()) {
                SQL_LOG.info("SQL: {} [duration={} ms, success={}]",
                        metrics.sql(), String.format(Locale.ROOT, "%.3f", metrics.elapsedNanos() / 1_000_000.0),
                        metrics.success());
            }
        });
    }
}
