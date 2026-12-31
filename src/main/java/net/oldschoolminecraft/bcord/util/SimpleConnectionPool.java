package net.oldschoolminecraft.bcord.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class SimpleConnectionPool implements ConnectionPool
{
    private final String url;
    private final String user;
    private final String password;
    private final List<Connection> connectionPool;
    private final List<Connection> usedConnections = new ArrayList<>();
    private int MAX_POOL_SIZE = 25; // 25 connections
    private int MAX_TIMEOUT = 10000; // 10 seconds

    public static SimpleConnectionPool create(String url, String user, String password) throws SQLException
    {
        return create(url, user, password, 10);
    }

    public static SimpleConnectionPool create(String url, String user, String password, int INITIAL_POOL_SIZE) throws SQLException
    {
        List<Connection> pool = new ArrayList<>(INITIAL_POOL_SIZE);
        for (int i = 0; i < INITIAL_POOL_SIZE; i++)
            pool.add(createConnection(url, user, password));
        return new SimpleConnectionPool(url, user, password, pool);
    }

    public SimpleConnectionPool setMaxConnections(int max)
    {
        MAX_POOL_SIZE = max;
        return this;
    }

    public SimpleConnectionPool setMaxTimeout(int max)
    {
        MAX_TIMEOUT = max;
        return this;
    }

    public SimpleConnectionPool(String url, String user, String password, List<Connection> pool)
    {
        this.url = url;
        this.user = user;
        this.password = password;
        this.connectionPool = pool;
    }

    @Override
    public synchronized Connection getConnection() throws SQLException
    {
        while (!connectionPool.isEmpty())
        {
            Connection connection = connectionPool.remove(connectionPool.size() - 1);
            if (connection.isValid(MAX_TIMEOUT / 1000)) // isValid takes seconds
            {
                usedConnections.add(connection);
                return connection;
            }
            closeQuietly(connection); // timed out while idle
        }

        if (usedConnections.size() >= MAX_POOL_SIZE)
            throw new SQLException("Maximum pool size reached, no available connections!");

        Connection connection = createConnection(url, user, password);
        usedConnections.add(connection);
        return connection;
    }

    @Override
    public synchronized boolean releaseConnection(Connection connection)
    {
        if (!usedConnections.remove(connection)) return false;
        return connectionPool.add(connection);
    }

    private static Connection createConnection(String url, String user, String password) throws SQLException
    {
        return DriverManager.getConnection(url, user, password);
    }

    private static void closeQuietly(Connection connection)
    {
        try
        {
            connection.close();
        } catch (SQLException ignored) {}
    }

    public synchronized void shutdown()
    {
        usedConnections.forEach(SimpleConnectionPool::closeQuietly);
        usedConnections.clear();
        connectionPool.forEach(SimpleConnectionPool::closeQuietly);
        connectionPool.clear();
    }

    public synchronized int getSize()
    {
        return connectionPool.size() + usedConnections.size();
    }

    public String getUrl()
    {
        return url;
    }

    public String getUser()
    {
        return user;
    }

    public String getPassword()
    {
        return password;
    }
}