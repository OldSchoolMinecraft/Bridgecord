package net.oldschoolminecraft.bcord.data;

import net.oldschoolminecraft.bcord.util.LinkData;
import net.oldschoolminecraft.bcord.util.MySQLConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class RemoteDataSource extends AbstractDataSource
{
    private final MySQLConnectionManager connectionPool;

    public RemoteDataSource(MySQLConnectionManager connectionPool)
    {
        this.connectionPool = connectionPool;
    }

    @Override
    protected LinkData loadDiscordLinkData(String username)
    {
        return loadLinkData("SELECT * FROM link_data WHERE username = ?", username);
    }

    public LinkData loadDiscordLinkDataByID(String discordID)
    {
        return loadLinkData("SELECT * FROM link_data WHERE discordID = ?", discordID);
    }

    private LinkData loadLinkData(String query, String value)
    {
        Connection connection = null;
        try
        {
            connection = connectionPool.getConnection();
            try (PreparedStatement stmt = connection.prepareStatement(query))
            {
                stmt.setString(1, value);
                try (ResultSet rs = stmt.executeQuery())
                {
                    if (rs.next())
                        return new LinkData(rs.getString("discordID"), rs.getString("username"), "N/A", rs.getLong("linkTime"));
                    return null;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace(System.err);
            return null;
        } finally {
            connectionPool.releaseConnection(connection);
        }
    }

    /**
     * Links the username, replacing any existing link it has.
     * @throws IllegalStateException if the link could not be saved
     */
    @Override
    public void linkDiscordAccount(String username, String discordID)
    {
        Connection connection = null;
        try
        {
            connection = connectionPool.getConnection();
            long now = System.currentTimeMillis();

            try (PreparedStatement stmt = connection.prepareStatement("UPDATE link_data SET discordID = ?, linkTime = ? WHERE username = ?"))
            {
                stmt.setString(1, discordID);
                stmt.setLong(2, now);
                stmt.setString(3, username);
                if (stmt.executeUpdate() > 0) return;
            }

            try (PreparedStatement stmt = connection.prepareStatement("INSERT INTO link_data (username, discordID, linkTime) VALUES (?, ?, ?)"))
            {
                stmt.setString(1, username);
                stmt.setString(2, discordID);
                stmt.setLong(3, now);
                stmt.executeUpdate();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("The link could not be saved to the database", e);
        } finally {
            connectionPool.releaseConnection(connection);
        }
    }

    @Override
    public void shutdown()
    {
        connectionPool.shutdown();
    }
}
