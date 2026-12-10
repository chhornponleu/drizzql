package dev.drizzql.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.sqlite.SQLiteDataSource;
import javax.sql.DataSource;

final class DrizzqlAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DrizzqlAutoConfiguration.class))
            .withUserConfiguration(SingleDataSourceConfiguration.class);

    @Test
    void discoversDialectAndCreatesSpringManagedBean() {
        runner.run(context -> {
            assertEquals(1, context.getBeansOfType(Drizzql.class).size());
            assertInstanceOf(SpringManagedDrizzql.class, context.getBean(Drizzql.class));
            assertEquals(Dialects.SQLITE.id(), context.getBean(Drizzql.class).dialect().id());
        });
    }

    @Test
    void backsOffForUserProvidedDrizzqlBean() {
        runner.withBean("customDrizzql", Drizzql.class,
                        () -> new Drizzql(sqliteDataSource("custom"), Dialects.SQLITE))
                .run(context -> assertEquals(
                        "customDrizzql",
                        context.getBeanNamesForType(Drizzql.class)[0]));
    }

    @Test
    void usesExplicitDialectAndDataSourceName() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DrizzqlAutoConfiguration.class))
                .withUserConfiguration(MultipleDataSourceConfiguration.class)
                .withPropertyValues(
                        "drizzql.data-source=selected",
                        "drizzql.dialect=sqlite")
                .run(context -> {
                    assertEquals(
                            context.getBean("selected"),
                            context.getBean(SpringManagedDrizzql.class).dataSource());
                });
    }

    private static SQLiteDataSource sqliteDataSource(String name) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite::memory:");
        return dataSource;
    }

    @Configuration(proxyBeanMethods = false)
    static class SingleDataSourceConfiguration {
        @Bean
        DataSource dataSource() {
            return sqliteDataSource("auto-config");
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MultipleDataSourceConfiguration {
        @Bean
        DataSource ignored() {
            return sqliteDataSource("ignored");
        }

        @Bean
        DataSource selected() {
            return sqliteDataSource("selected");
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource selected) {
            return new DataSourceTransactionManager(selected);
        }
    }
}
