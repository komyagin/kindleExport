package io.github.komyagin.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class ConnectionFactory {

    private ConnectionFactory() {}

    /**
     * Connect to the default vocab.db database
     * @return the Connection object
     */
    public static Connection getConnection() throws SQLException {
        return getConnection("vocab.db");
    }

    /**
     * Connect to the given vocab.db database.
     *
     * @param path путь к файлу vocab.db, скопированному с Kindle
     *             (на ридере он лежит как {@code <Kindle>/system/vocab.db})
     * @return the Connection object
     * @throws SQLException если базу не удалось открыть — вместо молчаливого {@code null},
     *                      из-за которого вызывающий код падал с {@link NullPointerException}
     */
    public static Connection getConnection(String path) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + path);
    }
}
