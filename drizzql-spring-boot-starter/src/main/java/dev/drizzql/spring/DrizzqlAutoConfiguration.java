package dev.drizzql.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.QueryLogger;
import dev.drizzql.sql.Dialect;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;

@AutoConfiguration(after = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class
})
@ConditionalOnClass({Drizzql.class, DataSource.class})
@ConditionalOnBean({DataSource.class, PlatformTransactionManager.class})
@ConditionalOnMissingBean(Drizzql.class)
@EnableConfigurationProperties(DrizzqlProperties.class)
public class DrizzqlAutoConfiguration {
    @Bean
    public Drizzql drizzql(
            ConfigurableListableBeanFactory beanFactory,
            DrizzqlProperties properties,
            PlatformTransactionManager transactionManager,
            ObjectProvider<QueryLogger> queryLogger) {
        DataSource dataSource = selectDataSource(beanFactory, properties);
        Dialect configured = DialectDiscovery.from(properties.getDialect());
        Dialect dialect = configured == null ? DialectDiscovery.discover(dataSource) : configured;
        return new SpringManagedDrizzql(
                new SpringConnectionManager(dataSource),
                dialect,
                transactionManager,
                queryLogger.getIfAvailable(QueryLogger::none));
    }

    private static DataSource selectDataSource(
            ConfigurableListableBeanFactory beanFactory,
            DrizzqlProperties properties) {
        if (properties.getDataSource() != null && !properties.getDataSource().isBlank()) {
            return beanFactory.getBean(properties.getDataSource(), DataSource.class);
        }
        Map<String, DataSource> candidates = beanFactory.getBeansOfType(DataSource.class);
        if (candidates.size() != 1) {
            throw new IllegalStateException("Expected one DataSource for Drizzql, found "
                    + candidates.size() + "; set drizzql.data-source to a bean name");
        }
        return candidates.values().iterator().next();
    }
}
