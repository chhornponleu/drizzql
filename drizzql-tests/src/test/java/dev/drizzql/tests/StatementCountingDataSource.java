package dev.drizzql.tests;

import java.io.PrintWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import javax.sql.DataSource;

final class StatementCountingDataSource implements DataSource {
    private final DataSource delegate;
    private final AtomicInteger executions = new AtomicInteger();

    StatementCountingDataSource(DataSource delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    void reset() {
        executions.set(0);
    }

    int executions() {
        return executions.get();
    }

    @Override
    public Connection getConnection() throws SQLException {
        return wrapConnection(delegate.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return wrapConnection(delegate.getConnection(username, password));
    }

    private Connection wrapConnection(Connection connection) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    try {
                        Object result = method.invoke(connection, args);
                        if (result instanceof PreparedStatement prepared) {
                            return wrapStatement(prepared);
                        }
                        if (result instanceof Statement statement) {
                            return wrapStatement(statement);
                        }
                        return result;
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                });
    }

    private Statement wrapStatement(Statement statement) {
        Class<?>[] interfaces = statement instanceof PreparedStatement
                ? new Class<?>[]{PreparedStatement.class}
                : new Class<?>[]{Statement.class};
        return (Statement) Proxy.newProxyInstance(
                Statement.class.getClassLoader(),
                interfaces,
                (proxy, method, args) -> {
                    if (isExecution(method.getName())) {
                        executions.incrementAndGet();
                    }
                    try {
                        return method.invoke(statement, args);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                });
    }

    private static boolean isExecution(String methodName) {
        return methodName.equals("execute")
                || methodName.equals("executeQuery")
                || methodName.equals("executeUpdate")
                || methodName.equals("executeLargeUpdate")
                || methodName.equals("executeBatch")
                || methodName.equals("executeLargeBatch");
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return delegate.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        delegate.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        delegate.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return delegate.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() {
        try {
            return delegate.getParentLogger();
        } catch (java.sql.SQLFeatureNotSupportedException exception) {
            throw new UnsupportedOperationException(exception);
        }
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        return delegate.unwrap(iface);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return delegate.isWrapperFor(iface);
    }
}
