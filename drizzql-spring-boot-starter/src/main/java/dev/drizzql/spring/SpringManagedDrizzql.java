package dev.drizzql.spring;

import dev.drizzql.jdbc.DataAccessException;
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.TransactionBody;
import dev.drizzql.jdbc.QueryLogger;
import dev.drizzql.jdbc.CodecRegistry;
import dev.drizzql.sql.Dialect;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

public final class SpringManagedDrizzql extends Drizzql {
    private final SpringConnectionManager connectionManager;
    private final TransactionTemplate transactions;

    public SpringManagedDrizzql(
            SpringConnectionManager connectionManager,
            Dialect dialect,
            PlatformTransactionManager transactionManager) {
        this(connectionManager, dialect, transactionManager, QueryLogger.none());
    }

    public SpringManagedDrizzql(
            SpringConnectionManager connectionManager,
            Dialect dialect,
            PlatformTransactionManager transactionManager,
            QueryLogger queryLogger) {
        super(connectionManager, dialect, CodecRegistry.defaults(), queryLogger);
        this.connectionManager = connectionManager;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public DataSource dataSource() {
        return connectionManager.dataSource();
    }

    @Override
    public <T> T transaction(TransactionBody<T> body) {
        return transactions.execute(status -> invoke(status, body));
    }

    private <T> T invoke(TransactionStatus ignored, TransactionBody<T> body) {
        Connection connection = null;
        try {
            connection = connectionManager.acquire();
            return inExistingTransaction(connection, body);
        } catch (SQLException exception) {
            throw new DataAccessException("Cannot acquire a Spring-managed connection", exception);
        } finally {
            if (connection != null) {
                try {
                    connectionManager.release(connection);
                } catch (SQLException exception) {
                    throw new DataAccessException("Cannot release a Spring-managed connection", exception);
                }
            }
        }
    }
}
