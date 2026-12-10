package dev.drizzql.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("drizzql")
public class DrizzqlProperties {
    private String dialect;
    private String dataSource;

    public String getDialect() {
        return dialect;
    }

    public void setDialect(String dialect) {
        this.dialect = dialect;
    }

    public String getDataSource() {
        return dataSource;
    }

    public void setDataSource(String dataSource) {
        this.dataSource = dataSource;
    }
}
