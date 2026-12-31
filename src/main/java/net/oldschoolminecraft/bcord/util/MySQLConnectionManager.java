package net.oldschoolminecraft.bcord.util;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;

public class MySQLConnectionManager
{
	private SimpleConnectionPool scp;

	public MySQLConnectionManager(String url, String user, String password)
	{
		try
		{
			scp = SimpleConnectionPool.create(url, user, password, 10);

//			bds.setLogWriter(new PrintWriter(System.out));
//			bds.setDriverClassName("com.mysql.cj.jdbc.Driver");
//			bds.setUrl(url);
//			bds.setUsername(user);
//			bds.setPassword(password);
		} catch (Exception ex) {
			ex.printStackTrace(System.err);
			// start with an empty pool, so connections are made on demand once the database is reachable
			scp = new SimpleConnectionPool(url, user, password, new ArrayList<>());
		}
	}

	/** Every connection must be handed back with {@link #releaseConnection}, not closed. */
	public Connection getConnection() throws SQLException
	{
		return scp.getConnection();
	}

	public void releaseConnection(Connection connection)
	{
		if (connection != null) scp.releaseConnection(connection);
	}

	public void shutdown()
	{
		scp.shutdown();
	}
}
